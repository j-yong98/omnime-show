package com.jaeychoi.omnime.domain.interpretation.job;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class SweepInterpretationJobs {
    private final InterpretationJobRepository jobs;
    private final InterpretationJobQueue queue;
    private final InterpretationEventPublisher events;
    private final Duration pendingTimeout;
    private final Duration runningTimeout;
    private final Duration jobDeadline;
    private final int maxAttempts;
    private final int batchSize;
    private final Clock clock;

    private final PromoteWaitingBundle promoteWaiting;

    public int sweep() {
        Instant now = clock.instant();

        List<InterpretationJob> failed = new ArrayList<>(jobs.failExhausted(maxAttempts, now, batchSize));
        failed.addAll(jobs.failExpired(now.minus(jobDeadline), now, batchSize));
        failed.forEach(this::announce);

        List<UUID> abandoned = jobs.findStaleRunning(now.minus(runningTimeout), batchSize);
        abandoned.forEach(id -> jobs.release(id, "worker did not finish within " + runningTimeout));

        int requeued = 0;
        for (UUID id : jobs.findStalePending(now.minus(pendingTimeout), batchSize)) {
            queue.enqueue(id);
            requeued++;
        }

        for (InterpretationJob job : failed) {
            if (job.conversational()) {
                requeued += promoteWaiting.promote(job.userId()).isPresent() ? 1 : 0;
            }
        }
        for (UUID userId : jobs.findUserIdsWithIdleWaiting(batchSize)) {
            requeued += promoteWaiting.promote(userId).isPresent() ? 1 : 0;
        }
        return requeued;
    }

    private void announce(InterpretationJob job) {
        events.publish(new InterpretationEvent(
                InterpretationEventType.INTERPRETATION_COMPLETED, job.userId(), job.id(), null));
    }
}
