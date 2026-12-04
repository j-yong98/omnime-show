package com.jaeychoi.omnime.domain.assistant.action;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

public interface PendingActionStore {
    void save(PendingAction action);

    Optional<PendingAction> find(UUID userId, UUID actionId);

    List<PendingAction> ofRequests(UUID userId, Collection<UUID> requestIds);

    List<PendingAction> pending(UUID userId, Instant since);

    boolean move(
            UUID userId, UUID actionId, PendingAction.Status from, PendingAction.Status to, Instant since, Instant at);

    boolean close(UUID userId, UUID actionId, PendingAction.Status from, PendingAction.Closure closure, Instant at);

    List<PendingAction> closedBy(UUID userId, Collection<UUID> requestIds);

    boolean markUndone(UUID userId, UUID actionId, Instant at);

    void clearUndone(UUID userId, UUID actionId);

    void finish(UUID userId, UUID actionId, PendingAction.Status status, Optional<JsonNode> result, Instant at);
}
