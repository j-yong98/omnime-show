package com.jaeychoi.omnime.domain.interpretation.job;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.jaeychoi.omnime.domain.interpretation.ai.InterpretationEntryPoint;
import com.jaeychoi.omnime.domain.interpretation.ai.InterpretationInputKind;
import com.jaeychoi.omnime.domain.interpretation.ai.InterpretationInputRequiredException;
import com.jaeychoi.omnime.domain.interpretation.ai.InterpretationSource;
import com.jaeychoi.omnime.domain.interpretation.ai.UserCorrection;
import com.jaeychoi.omnime.support.common.UuidV7;

public record InterpretationJob(
        UUID id,
        UUID userId,
        String inputSource,

        List<InterpretationMessage> messages,

        RoomOrigin roomOrigin,
        UUID retriedFromJobId,

        int retryDepth,
        InterpretationJobStatus status,
        int attempts,
        String lastError,

        InterpretationFailureReason failureReason,
        UUID interpretationId,
        Instant createdAt,

        Instant chargedAt,

        Instant queuedAt,
        Instant startedAt,
        Instant finishedAt,

        InterpretationPurpose purpose,

        UUID targetScheduleId,

        boolean acceptsStepEdits,

        boolean acceptsRenames) {
    public InterpretationJob {
        if (messages == null || messages.isEmpty()) {
            throw new IllegalArgumentException("Interpretation job needs at least one message");
        }
        messages = List.copyOf(messages);
        purpose = purpose == null ? InterpretationPurpose.INTERPRET : purpose;
    }

    public static InterpretationJob analysis(UUID userId, UUID scheduleId, String notes, Instant now) {
        return pending(
                        userId,
                        InterpretationSource.userSubmitted(
                                InterpretationEntryPoint.DIRECT, InterpretationInputKind.TEXT),
                        List.of(InterpretationMessage.ofText(notes == null || notes.isBlank() ? null : notes, now)),
                        null,
                        null,
                        0,
                        now,
                        now)
                .withPurpose(InterpretationPurpose.ANALYZE, scheduleId)
                .accepting(true, true);
    }

    private InterpretationJob withPurpose(InterpretationPurpose newPurpose, UUID scheduleId) {
        return new InterpretationJob(
                id,
                userId,
                inputSource,
                messages,
                roomOrigin,
                retriedFromJobId,
                retryDepth,
                status,
                attempts,
                lastError,
                failureReason,
                interpretationId,
                createdAt,
                chargedAt,
                queuedAt,
                startedAt,
                finishedAt,
                newPurpose,
                scheduleId,
                acceptsStepEdits,
                acceptsRenames);
    }

    public static InterpretationJob userSubmitted(
            UUID userId,
            InterpretationEntryPoint entryPoint,
            InterpretationMessage message,
            boolean acceptsStepEdits,
            boolean acceptsRenames) {
        if (message.isEmpty()) {
            throw new InterpretationInputRequiredException();
        }
        return pending(
                        userId,
                        InterpretationSource.userSubmitted(entryPoint, inputKindOf(message.objectKeys())),
                        List.of(message),
                        null,
                        null,
                        0,
                        message.sentAt(),
                        message.sentAt())
                .accepting(acceptsStepEdits, acceptsRenames);
    }

    private static InterpretationInputKind inputKindOf(List<String> objectKeys) {
        return objectKeys.isEmpty() ? InterpretationInputKind.TEXT : InterpretationInputKind.IMAGE;
    }

    private InterpretationJob accepting(boolean stepEdits, boolean renames) {
        return new InterpretationJob(
                id,
                userId,
                inputSource,
                messages,
                roomOrigin,
                retriedFromJobId,
                retryDepth,
                status,
                attempts,
                lastError,
                failureReason,
                interpretationId,
                createdAt,
                chargedAt,
                queuedAt,
                startedAt,
                finishedAt,
                purpose,
                targetScheduleId,
                stepEdits,
                renames);
    }

    public static InterpretationJob retryOf(InterpretationJob original, String correction, Instant now) {
        List<InterpretationMessage> messages = new ArrayList<>(
                original.messages().stream().map(InterpretationMessage::resent).toList());
        if (correction != null && !correction.isBlank()) {
            messages.add(InterpretationMessage.ofText(UserCorrection.appendTo(null, correction), now));
        }
        if (messages.stream().allMatch(InterpretationMessage::isEmpty)) {
            throw new InterpretationInputRequiredException();
        }
        return pending(
                        original.userId(),
                        InterpretationSource.direct(inputKindOf(original.objectKeys())),
                        messages,
                        null,
                        original.id(),
                        original.retryDepth() + 1,
                        now,
                        now)

                .accepting(original.acceptsStepEdits(), original.acceptsRenames());
    }

    public static InterpretationJob fromRoom(
            UUID userId, String providerKey, RoomOrigin origin, List<InterpretationMessage> posts, Instant now) {
        if (posts.stream().anyMatch(post -> post.post() == null)) {
            throw new IllegalArgumentException("Every message of a room job must be a room post");
        }
        return pending(userId, InterpretationSource.of(providerKey), posts, origin, null, 0, now, null);
    }

    public InterpretationJob held() {
        return new InterpretationJob(
                id,
                userId,
                inputSource,
                messages,
                roomOrigin,
                retriedFromJobId,
                retryDepth,
                InterpretationJobStatus.HELD,
                attempts,
                lastError,
                failureReason,
                interpretationId,
                createdAt,
                null,
                null,
                startedAt,
                finishedAt,
                purpose,
                targetScheduleId,
                acceptsStepEdits,
                acceptsRenames);
    }

    public boolean conversational() {
        return purpose == InterpretationPurpose.INTERPRET
                && retriedFromJobId == null
                && roomOrigin == null
                && source().inApp();
    }

    public boolean shownInConversation() {
        return inConversation()
                || (retriedFromJobId == null
                        && roomOrigin == null
                        && purpose == InterpretationPurpose.INTERPRET
                        && source().isShare());
    }

    public boolean inConversation() {
        return retriedFromJobId == null
                && roomOrigin == null
                && (purpose == InterpretationPurpose.ANALYZE
                        || (purpose == InterpretationPurpose.INTERPRET && source().inApp()));
    }

    public InterpretationJob waiting() {
        return new InterpretationJob(
                id,
                userId,
                inputSource,
                messages,
                roomOrigin,
                retriedFromJobId,
                retryDepth,
                InterpretationJobStatus.WAITING,
                attempts,
                lastError,
                failureReason,
                interpretationId,
                createdAt,
                chargedAt,
                null,
                startedAt,
                finishedAt,
                purpose,
                targetScheduleId,
                acceptsStepEdits,
                acceptsRenames);
    }

    public boolean gathers(InterpretationEntryPoint entryPoint) {
        return status == InterpretationJobStatus.WAITING
                && (entryPoint == InterpretationEntryPoint.VOICE) == source().isVoice();
    }

    public InterpretationJob gathering(InterpretationMessage message) {
        if (status != InterpretationJobStatus.WAITING) {
            throw new IllegalStateException("Only a waiting bundle gathers messages: " + status);
        }
        List<InterpretationMessage> gathered = new ArrayList<>(messages);
        gathered.add(message);
        List<String> gatheredKeys =
                gathered.stream().flatMap(each -> each.objectKeys().stream()).toList();
        String gatheredSource = source().isVoice()
                ? inputSource
                : InterpretationSource.direct(inputKindOf(gatheredKeys)).value();
        return new InterpretationJob(
                id,
                userId,
                gatheredSource,
                gathered,
                roomOrigin,
                retriedFromJobId,
                retryDepth,
                status,
                attempts,
                lastError,
                failureReason,
                interpretationId,
                createdAt,
                chargedAt,
                queuedAt,
                startedAt,
                finishedAt,
                purpose,
                targetScheduleId,
                acceptsStepEdits,
                acceptsRenames);
    }

    public InterpretationJob resumed(Instant now) {
        return new InterpretationJob(
                id,
                userId,
                inputSource,
                messages,
                roomOrigin,
                retriedFromJobId,
                retryDepth,
                InterpretationJobStatus.PENDING,
                0,
                null,
                null,
                null,
                createdAt,
                now,
                now,
                null,
                null,

                purpose,
                targetScheduleId,

                acceptsStepEdits,
                acceptsRenames);
    }

    private static InterpretationJob pending(
            UUID userId,
            InterpretationSource source,
            List<InterpretationMessage> messages,
            RoomOrigin roomOrigin,
            UUID retriedFromJobId,
            int retryDepth,
            Instant now,
            Instant chargedAt) {
        return new InterpretationJob(
                UuidV7.generate(),
                userId,
                source.value(),
                messages,
                roomOrigin,
                retriedFromJobId,
                retryDepth,
                InterpretationJobStatus.PENDING,
                0,
                null,
                null,
                null,
                now,
                chargedAt,
                now,
                null,
                null,
                InterpretationPurpose.INTERPRET,
                null,
                false,
                false);
    }

    public InterpretationSource source() {
        return InterpretationSource.of(inputSource);
    }

    public List<String> objectKeys() {
        return messages.stream()
                .flatMap(message -> message.objectKeys().stream())
                .toList();
    }
}
