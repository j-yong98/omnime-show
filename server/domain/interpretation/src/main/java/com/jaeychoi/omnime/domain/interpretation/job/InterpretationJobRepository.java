package com.jaeychoi.omnime.domain.interpretation.job;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import com.jaeychoi.omnime.domain.interpretation.ai.usage.AiCostBudget;

public interface InterpretationJobRepository {
    InterpretationJob save(InterpretationJob job);

    Optional<InterpretationJob> saveIfAbsent(InterpretationJob job);

    Optional<InterpretationJob> saveIfWithinQuota(InterpretationJob job, int limit, Instant startsAt, Instant resetsAt);

    void lockQuota(UUID userId);

    <T> T withQuotaLock(UUID userId, Supplier<T> work);

    List<InterpretationJob> findWaiting(UUID userId);

    boolean hasConversationInFlight(UUID userId);

    boolean promote(UUID id, Instant queuedAt);

    List<UUID> findUserIdsWithIdleWaiting(int limit);

    Optional<InterpretationJob> findByClientMessageId(UUID userId, UUID clientMessageId);

    Optional<InterpretationJob> saveReceivedIfWithinBudget(
            InterpretationJob job, Instant startsAt, Instant resetsAt, AiCostBudget budget);

    long countChargedWithin(UUID userId, Instant startsAt, Instant resetsAt);

    List<InterpretationJob> findHeldPage(UUID userId, UUID afterId, int limit);

    long countHeld(UUID userId);

    List<UUID> findUserIdsWithHeldJobs(int limit);

    void deleteById(UUID id);

    Optional<InterpretationJob> findById(UUID id);

    Optional<InterpretationJob> findByIdAndUserId(UUID id, UUID userId);

    boolean claim(UUID id, Instant startedAt);

    boolean release(UUID id, String lastError);

    boolean finishDone(UUID id, UUID interpretationId, Instant finishedAt);

    boolean finishNoSchedule(UUID id, InterpretationFailureReason reason, Instant finishedAt);

    boolean finishFailed(UUID id, InterpretationFailureReason reason, String lastError, Instant finishedAt);

    List<InterpretationJob> findHistoryPage(
            UUID userId,
            Collection<String> directSources,
            InterpretationJobStatus statusForOthers,
            UUID afterId,
            int limit);

    List<InterpretationJob> findConversationPage(UUID userId, Instant since, UUID afterId, int limit);

    List<InterpretationJob> findTeamRoomPage(
            Collection<UUID> teamIds, Collection<UUID> hiddenOwners, Instant since, UUID afterId, int limit);

    Optional<InterpretationJob> findByUserIdAndInterpretationIdIn(UUID userId, Collection<UUID> interpretationIds);

    Set<UUID> findAlreadyRetried(UUID userId, Collection<UUID> jobIds);

    List<UUID> findStalePending(Instant queuedBefore, int limit);

    List<UUID> findStaleRunning(Instant startedBefore, int limit);

    List<InterpretationJob> failExhausted(int maxAttempts, Instant finishedAt, int limit);

    List<InterpretationJob> failExpired(Instant queuedBefore, Instant finishedAt, int limit);
}
