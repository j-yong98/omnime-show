package com.jaeychoi.omnime.app.api.worker;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import com.jaeychoi.omnime.domain.integration.message.MessageScreeningQueue;
import com.jaeychoi.omnime.domain.integration.message.ScreeningCandidate;
import com.jaeychoi.omnime.domain.integration.message.StoreScreenedMessage;
import com.jaeychoi.omnime.domain.integration.message.bundle.GatherRoomMessages;
import com.jaeychoi.omnime.domain.interpretation.ai.RelevanceVerdict;
import com.jaeychoi.omnime.domain.interpretation.ai.ScreenMessageRelevance;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class MessageScreeningWorker implements SmartLifecycle {
    private static final Duration FAILURE_BACKOFF = Duration.ofSeconds(1);

    private final MessageScreeningQueue queue;
    private final StoreScreenedMessage screened;
    private final ScreenMessageRelevance relevance;
    private final GatherRoomMessages gatherRoomMessages;
    private final RoomBundleWorker roomBundles;
    private final RoomPostHandOff handOff;
    private final Duration pollTimeout;
    private final Duration shutdownTimeout;
    private final ExecutorService loop = Executors.newSingleThreadExecutor(
            runnable -> Thread.ofPlatform().name("message-screening-worker").unstarted(runnable));

    private volatile boolean running;

    public MessageScreeningWorker(
            MessageScreeningQueue queue,
            StoreScreenedMessage screened,
            ScreenMessageRelevance relevance,
            GatherRoomMessages gatherRoomMessages,
            RoomBundleWorker roomBundles,
            RoomPostHandOff handOff,
            Duration pollTimeout,
            Duration shutdownTimeout) {
        this.queue = queue;
        this.screened = screened;
        this.relevance = relevance;
        this.gatherRoomMessages = gatherRoomMessages;
        this.roomBundles = roomBundles;
        this.handOff = handOff;
        this.pollTimeout = pollTimeout;
        this.shutdownTimeout = shutdownTimeout;
    }

    @Override
    public void start() {
        running = true;
        submitLoop();
        log.info("message screening worker started");
    }

    @Override
    public void stop() {
        running = false;
        loop.shutdown();
        try {
            if (!loop.awaitTermination(shutdownTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
                log.warn("message screening worker did not finish within {}, interrupting", shutdownTimeout);
                loop.shutdownNow();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            loop.shutdownNow();
        }
        log.info("message screening worker stopped");
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    void screen(ScreeningCandidate candidate) {
        RelevanceVerdict verdict = relevance.screen(candidate.text());
        if (!verdict.worthInterpreting()) {
            log.info(
                    "screening rejected a message fetched by connection {} for {} recipients: score {} ({} chars)",
                    candidate.fetchedByConnectionId(),
                    candidate.recipientConnectionIds().size(),
                    verdict.score(),
                    candidate.text() == null ? 0 : candidate.text().length());
            if (candidate.bundled()) {
                gatherRoomMessages.remember(candidate);
            }
            return;
        }

        Float score = Float.isNaN(verdict.score()) ? null : verdict.score();
        passedGate(candidate, score);
    }

    private void passedGate(ScreeningCandidate candidate, Float score) {
        if (candidate.bundled()) {
            gatherRoomMessages.gather(candidate, score).ifPresent(roomBundles::flush);
            return;
        }
        screened.store(candidate, score).forEach(handOff::handOff);
    }

    private void drainQueue() {
        while (running) {
            try {
                queue.poll(pollTimeout).ifPresent(this::screen);
            } catch (Throwable failure) {
                log.error("message screening worker loop failed: {}", failure.toString(), failure);
                if (failure instanceof VirtualMachineError fatal) {
                    running = false;
                    throw fatal;
                }
                backOff();
            }
        }
    }

    private void submitLoop() {
        loop.submit(() -> {
            try {
                drainQueue();
            } finally {
                if (running) {
                    log.error("message screening worker loop exited while running, restarting");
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
