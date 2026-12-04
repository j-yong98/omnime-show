package com.jaeychoi.omnime.domain.assistant.action;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

public record PendingAction(
        UUID id,
        UUID userId,
        UUID conversationId,
        Optional<UUID> requestId,
        String kind,
        JsonNode payload,
        String summary,
        Status status,
        Instant createdAt,
        Optional<Instant> decidedAt,
        Optional<JsonNode> result,
        Optional<Closure> closure,
        Optional<Automatic> automatic) {
    public enum Status {
        PENDING,

        RUNNING,
        DONE,
        DECLINED
    }

    public record Closure(Reason reason, Optional<UUID> byRequestId, Optional<String> message) {
        public enum Reason {
            SUPERSEDED,

            SIBLING_DONE,

            CANNOT_SUCCEED,

            DISMISSED,

            DONE_IN_APP
        }

        public Closure {
            Objects.requireNonNull(reason, "reason");
            byRequestId = byRequestId == null ? Optional.empty() : byRequestId;
            message = message == null ? Optional.empty() : message;
        }
    }

    public record Automatic(Optional<JsonNode> undo, Optional<Instant> undoneAt) {
        public Automatic {
            undo = undo == null ? Optional.empty() : undo;
            undoneAt = undoneAt == null ? Optional.empty() : undoneAt;
        }

        public boolean reversible() {
            return undo.isPresent() && undoneAt.isEmpty();
        }
    }

    public PendingAction(
            UUID id,
            UUID userId,
            UUID conversationId,
            Optional<UUID> requestId,
            String kind,
            JsonNode payload,
            String summary,
            Status status,
            Instant createdAt,
            Optional<Instant> decidedAt,
            Optional<JsonNode> result,
            Optional<Closure> closure) {
        this(
                id,
                userId,
                conversationId,
                requestId,
                kind,
                payload,
                summary,
                status,
                createdAt,
                decidedAt,
                result,
                closure,
                Optional.empty());
    }

    public PendingAction(
            UUID id,
            UUID userId,
            UUID conversationId,
            Optional<UUID> requestId,
            String kind,
            JsonNode payload,
            String summary,
            Status status,
            Instant createdAt,
            Optional<Instant> decidedAt,
            Optional<JsonNode> result) {
        this(
                id,
                userId,
                conversationId,
                requestId,
                kind,
                payload,
                summary,
                status,
                createdAt,
                decidedAt,
                result,
                Optional.empty());
    }

    public PendingAction {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(payload, "payload");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        requestId = requestId == null ? Optional.empty() : requestId;
        summary = summary == null ? "" : summary;
        decidedAt = decidedAt == null ? Optional.empty() : decidedAt;
        result = result == null ? Optional.empty() : result;
        closure = closure == null ? Optional.empty() : closure;
        automatic = automatic == null ? Optional.empty() : automatic;
    }

    public boolean autoApplied() {
        return automatic.isPresent();
    }
}
