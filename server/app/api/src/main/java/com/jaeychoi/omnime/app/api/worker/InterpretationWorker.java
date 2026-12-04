package com.jaeychoi.omnime.app.api.worker;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.stereotype.Component;

import com.jaeychoi.omnime.domain.interpretation.job.InterpretationJobQueue;
import com.jaeychoi.omnime.domain.interpretation.job.RunInterpretationJob;
import com.jaeychoi.omnime.domain.interpretation.job.SweepInterpretationJobs;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@EnableScheduling
public class InterpretationWorker implements SmartLifecycle {
    private static final Duration FAILURE_BACKOFF = Duration.ofSeconds(1);

    private final InterpretationJobQueue queue;
    private final RunInterpretationJob runInterpretationJob;
    private final SweepInterpretationJobs sweepInterpretationJobs;
    private final Duration pollTimeout;
    private final Duration shutdownTimeout;
    private final ExecutorService loop = Executors.newSingleThreadExecutor(
            runnable -> Thread.ofPlatform().name("interpretation-worker").unstarted(runnable));

    private final ExecutorService jobs = Executors.newThreadPerTaskExecutor(
            Thread.ofVirtual().name("interpretation-job-", 0).factory());

    private final Semaphore slots;

    private final int concurrency;

    private volatile boolean running;

    public InterpretationWorker(
            InterpretationJobQueue queue,
            RunInterpretationJob runInterpretationJob,
            SweepInterpretationJobs sweepInterpretationJobs,
            Duration pollTimeout,
            Duration shutdownTimeout,
            int concurrency) {
        if (concurrency < 1) {
            throw new IllegalArgumentException("worker concurrency must be positive");
        }
        this.concurrency = concurrency;
        this.slots = new Semaphore(concurrency);
        this.queue = queue;
        this.runInterpretationJob = runInterpretationJob;
        this.sweepInterpretationJobs = sweepInterpretationJobs;
        this.pollTimeout = pollTimeout;
        this.shutdownTimeout = shutdownTimeout;
    }

    @Override
    public void start() {
        running = true;
        submitLoop();
        log.info("interpretation worker started");
    }

    @Override
    public void stop() {
        running = false;
        loop.shutdown();
        jobs.shutdown();
        try {
            long deadline = System.nanoTime() + shutdownTimeout.toNanos();
            if (!loop.awaitTermination(shutdownTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
                loop.shutdownNow();
            }
            long left = Math.max(0, deadline - System.nanoTime());
            if (!jobs.awaitTermination(left, TimeUnit.NANOSECONDS)) {
                log.warn("interpretation jobs did not finish within {}, interrupting", shutdownTimeout);
                jobs.shutdownNow();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            loop.shutdownNow();
            jobs.shutdownNow();
        }
        log.info("interpretation worker stopped");
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    void recoverLostJobs() {
        try {
            int requeued = sweepInterpretationJobs.sweep();
            if (requeued > 0) {
                log.info("interpretation sweep requeued {} job(s)", requeued);
            }
        } catch (RuntimeException failure) {
            log.warn("interpretation sweep failed: {}", failure.toString());
        }
    }

    private void drainQueue() {
        while (running) {
            boolean holding = false;
            try {
                slots.acquire();
                holding = true;
                Optional<UUID> jobId = queue.poll(pollTimeout);
                if (jobId.isPresent()) {
                    jobs.execute(() -> runAndRelease(jobId.get()));
                    holding = false;
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                running = false;
            } catch (Throwable failure) {
                log.error("interpretation worker loop failed: {}", failure.toString(), failure);
                if (failure instanceof VirtualMachineError fatal) {
                    running = false;
                    throw fatal;
                }
                backOff();
            } finally {
                if (holding) {
                    slots.release();
                }
            }
        }
    }

    private void runAndRelease(UUID jobId) {
        try {
            runInterpretationJob.run(jobId);
        } catch (VirtualMachineError fatal) {
            running = false;
            throw fatal;
        } catch (Throwable failure) {
            log.error("interpretation job {} failed outside the job: {}", jobId, failure.toString(), failure);
        } finally {
            slots.release();
        }
    }

    int busySlots() {
        return concurrency - slots.availablePermits();
    }

    private void submitLoop() {
        loop.submit(() -> {
            try {
                drainQueue();
            } finally {
                if (running) {
                    log.error("interpretation worker loop exited while running, restarting");
                    backOff();
                    submitLoop();
                }
            }
        });
    }

    private void backOff() {
        try {
            TimeUnit.MILLISECONDS.sleep(FAILURE_BACKOFF.toMillis());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            running = false;
        }
    }
}
