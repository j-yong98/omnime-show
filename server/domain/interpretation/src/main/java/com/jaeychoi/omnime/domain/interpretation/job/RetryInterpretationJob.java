package com.jaeychoi.omnime.domain.interpretation.job;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import com.jaeychoi.omnime.domain.interpretation.ai.UserCorrection;
import com.jaeychoi.omnime.support.common.AfterCommit;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class RetryInterpretationJob {
    private final InterpretationJobRepository jobs;
    private final InterpretationJobQueue queue;
    private final AfterCommit afterCommit;

    private final InterpretationQuota quota;

    private final Clock clock;

    public InterpretationJob retry(UUID userId, UUID jobId, String additionalText) {
        InterpretationJob original =
                jobs.findByIdAndUserId(jobId, userId).orElseThrow(() -> new InterpretationJobNotFoundException(jobId));
        if (!original.status().terminal()

                || original.retriedFromJobId() != null

                || !jobs.findAlreadyRetried(userId, List.of(jobId)).isEmpty()) {
            throw new InterpretationJobNotRetryableException(jobId, original.status());
        }

        InterpretationJob retry = quota.saveIfRemaining(
                        userId, InterpretationJob.retryOf(original, additionalText, clock.instant()))
                .orElseThrow(quota::exhausted);

        afterCommit.run(() -> queue.enqueue(retry.id()));
        return retry;
    }
}
