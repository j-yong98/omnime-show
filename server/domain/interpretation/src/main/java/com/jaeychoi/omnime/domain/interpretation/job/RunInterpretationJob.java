package com.jaeychoi.omnime.domain.interpretation.job;

import java.time.Clock;
import java.util.UUID;

import com.jaeychoi.omnime.domain.interpretation.ai.InterpretationAnswer;
import com.jaeychoi.omnime.domain.interpretation.ai.InterpretationSource;
import com.jaeychoi.omnime.domain.interpretation.proposal.ProposalStatus;
import com.jaeychoi.omnime.domain.interpretation.proposal.ScheduleProposal;
import com.jaeychoi.omnime.domain.interpretation.proposal.category.RecommendProposalCategories;
import com.jaeychoi.omnime.domain.interpretation.proposal.exception.NoScheduleFoundException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public class RunInterpretationJob {
    private final InterpretationJobRepository jobs;
    private final InterpretationJobQueue queue;
    private final InterpretationEventPublisher events;
    private final SupersedeRetriedProposals supersedeRetried;
    private final int maxAttempts;
    private final Clock clock;

    private final PromoteWaitingBundle promoteWaiting;

    private final RecommendProposalCategories categoryRecommendations;

    private final AssistantTurns assistantTurns;

    private final JobAnswers jobAnswers;

    public void run(UUID jobId) {
        if (!jobs.claim(jobId, clock.instant())) {
            return;
        }
        InterpretationJob job = jobs.findById(jobId).orElseThrow(() -> new InterpretationJobNotFoundException(jobId));

        try {
            InterpretationAnswer answer = produce(job);
            recommendCategories(job, answer);
            if (answer.proposals().isEmpty() && answer.saidText().isEmpty()) {
                throw new NoScheduleFoundException(InterpretationFailureReason.NOTHING_TO_CHANGE);
            }

            answer.saidText().ifPresent(said -> jobAnswers.save(jobId, said));

            UUID first = answer.firstProposalId().orElse(null);
            if (!jobs.finishDone(jobId, first, clock.instant())) {
                log.warn("interpretation job {} was already finished elsewhere; result kept in the inbox", jobId);
            }

            supersedeRetried.supersede(job);
            publish(job, InterpretationEventType.INTERPRETATION_COMPLETED, first);
            answer.proposals().forEach(proposal -> publish(job, outcomeOf(proposal), proposal.id()));
            promoteNext(job);
        } catch (NoScheduleFoundException noSchedule) {
            jobs.finishNoSchedule(jobId, noSchedule.reason(), clock.instant());
            publish(job, InterpretationEventType.INTERPRETATION_COMPLETED, null);
            promoteNext(job);
        } catch (VirtualMachineError fatal) {
            throw fatal;
        } catch (Throwable failure) {
            retryOrFail(job, failure);
        }
    }

    private void recommendCategories(InterpretationJob job, InterpretationAnswer answer) {
        boolean automatic = job.source() != null
                && !InterpretationSource.userSubmittedValues()
                        .contains(job.source().value());
        try {
            categoryRecommendations.recommendFor(job.userId(), answer.proposals(), automatic);
        } catch (RuntimeException failed) {
            log.warn("category recommendations failed for job {}: {}", job.id(), failed.toString());
        }
    }

    private InterpretationAnswer produce(InterpretationJob job) {
        return assistantTurns
                .answer(job)
                .orElseThrow(() -> new NoScheduleFoundException(InterpretationFailureReason.NOT_SCHEDULE_TALK));
    }

    private void retryOrFail(InterpretationJob job, Throwable failure) {
        String reason = failure.getClass().getSimpleName() + ": " + failure.getMessage();
        if (job.attempts() >= maxAttempts) {
            jobs.finishFailed(job.id(), InterpretationFailureReason.PROVIDER_FAILED, reason, clock.instant());
            publish(job, InterpretationEventType.INTERPRETATION_COMPLETED, null);
            promoteNext(job);
            return;
        }
        if (jobs.release(job.id(), reason)) {
            queue.enqueue(job.id());
        }
    }

    private void promoteNext(InterpretationJob job) {
        if (!job.conversational()) {
            return;
        }
        try {
            promoteWaiting.promote(job.userId());
        } catch (RuntimeException unavailable) {
            log.warn(
                    "waiting bundle promotion after job {} deferred to the sweep: {}",
                    job.id(),
                    unavailable.toString());
        }
    }

    private static InterpretationEventType outcomeOf(ScheduleProposal proposal) {
        return proposal.status() == ProposalStatus.ACCEPTED
                ? InterpretationEventType.SCHEDULE_CONFIRMED
                : InterpretationEventType.PROPOSAL_CREATED;
    }

    private void publish(InterpretationJob job, InterpretationEventType type, UUID interpretationId) {
        events.publish(new InterpretationEvent(type, job.userId(), job.id(), interpretationId));
    }
}
