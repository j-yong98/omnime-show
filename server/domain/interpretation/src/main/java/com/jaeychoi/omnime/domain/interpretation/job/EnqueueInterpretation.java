package com.jaeychoi.omnime.domain.interpretation.job;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.jaeychoi.omnime.domain.interpretation.ai.InterpretationEntryPoint;
import com.jaeychoi.omnime.domain.interpretation.ai.WrittenNote;
import com.jaeychoi.omnime.support.common.AfterCommit;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class EnqueueInterpretation {
    private final InterpretationJobRepository jobs;
    private final InterpretationJobQueue queue;
    private final AfterCommit afterCommit;

    private final InterpretationQuota quota;

    private final InterpretationTextLimit textLimit;

    private final Clock clock;

    public InterpretationJob enqueueUserSubmitted(
            UUID userId,
            InterpretationEntryPoint entryPoint,
            UUID clientMessageId,
            String text,
            List<String> objectKeys,
            List<WrittenNote> memos,
            boolean acceptsStepEdits,
            boolean acceptsRenames) {
        return enqueueUserSubmitted(
                userId,
                entryPoint,
                clientMessageId,
                text,
                objectKeys,
                memos,
                List.of(),
                acceptsStepEdits,
                acceptsRenames);
    }

    public InterpretationJob enqueueUserSubmitted(
            UUID userId,
            InterpretationEntryPoint entryPoint,
            UUID clientMessageId,
            String text,
            List<String> objectKeys,
            List<WrittenNote> memos,
            List<MessageMention> mentions,
            boolean acceptsStepEdits,
            boolean acceptsRenames) {
        return enqueueUserSubmitted(
                userId,
                entryPoint,
                clientMessageId,
                text,
                objectKeys,
                memos,
                mentions,
                Optional.empty(),
                acceptsStepEdits,
                acceptsRenames);
    }

    public InterpretationJob enqueueUserSubmitted(
            UUID userId,
            InterpretationEntryPoint entryPoint,
            UUID clientMessageId,
            String text,
            List<String> objectKeys,
            List<WrittenNote> memos,
            List<MessageMention> mentions,
            Optional<DeviceContext> device,
            boolean acceptsStepEdits,
            boolean acceptsRenames) {
        InterpretationMessage message = new InterpretationMessage(
                clientMessageId, text, objectKeys, memos, clock.instant(), null, mentions, device);
        InterpretationJob submitted =
                InterpretationJob.userSubmitted(userId, entryPoint, message, acceptsStepEdits, acceptsRenames);
        if (!submitted.conversational()) {
            return startNow(userId, submitted);
        }
        return jobs.withQuotaLock(userId, () -> {
            List<InterpretationJob> waiting = jobs.findWaiting(userId);
            if (waiting.isEmpty() && !jobs.hasConversationInFlight(userId)) {
                return startNow(userId, submitted);
            }
            if (!waiting.isEmpty()) {
                InterpretationJob newest = waiting.getLast();
                if (fitsInto(newest, entryPoint, message)) {
                    return jobs.save(newest.gathering(message));
                }
            }
            return quota.saveIfRemaining(userId, submitted.waiting()).orElseGet(() -> jobs.save(submitted.held()));
        });
    }

    private InterpretationJob startNow(UUID userId, InterpretationJob submitted) {
        Optional<InterpretationJob> charged = quota.saveIfRemaining(userId, submitted);
        if (charged.isEmpty()) {
            return jobs.save(submitted.held());
        }
        InterpretationJob job = charged.get();
        afterCommit.run(() -> queue.enqueue(job.id()));
        return job;
    }

    private boolean fitsInto(
            InterpretationJob bundle, InterpretationEntryPoint entryPoint, InterpretationMessage message) {
        if (!bundle.gathers(entryPoint)
                || message.hasMentions()
                || bundle.messages().stream().anyMatch(InterpretationMessage::hasMentions)) {
            return false;
        }
        List<InterpretationMessage> gathered = new ArrayList<>(bundle.messages());
        gathered.add(message);
        return textLimit.admits(bundle.userId(), entryPoint, gathered);
    }

    public Optional<InterpretationJob> findSubmitted(UUID userId, UUID clientMessageId) {
        return clientMessageId == null ? Optional.empty() : jobs.findByClientMessageId(userId, clientMessageId);
    }

    public Optional<InterpretationJob> beginSubmission(UUID userId, UUID clientMessageId) {
        jobs.lockQuota(userId);
        return findSubmitted(userId, clientMessageId);
    }

    public InterpretationJob enqueueAnalysis(UUID userId, UUID scheduleId, String notes) {
        InterpretationJob submitted = InterpretationJob.analysis(userId, scheduleId, notes, clock.instant());
        Optional<InterpretationJob> charged = quota.saveIfRemaining(userId, submitted);
        if (charged.isEmpty()) {
            return jobs.save(submitted.held());
        }
        InterpretationJob job = charged.get();
        afterCommit.run(() -> queue.enqueue(job.id()));
        return job;
    }

    public Optional<InterpretationJob> enqueueRoomPosts(
            UUID userId, String providerKey, RoomOrigin origin, List<InterpretationMessage> posts) {
        Optional<InterpretationJob> job = quota.saveReceivedIfWithinBudget(
                userId, InterpretationJob.fromRoom(userId, providerKey, origin, posts, clock.instant()));
        job.ifPresent(saved -> afterCommit.run(() -> queue.enqueue(saved.id())));
        return job;
    }
}
