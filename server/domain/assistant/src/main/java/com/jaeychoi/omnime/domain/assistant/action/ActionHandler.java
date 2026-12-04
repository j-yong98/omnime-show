package com.jaeychoi.omnime.domain.assistant.action;

import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

public interface ActionHandler {
    String kind();

    Optional<JsonNode> execute(UUID userId, JsonNode payload, JsonNode input);

    default Optional<JsonNode> executeNow(UUID userId, JsonNode payload) {
        return execute(userId, payload, JsonNodeFactory.instance.objectNode());
    }

    default Optional<String> targetOf(JsonNode payload) {
        StringBuilder key = new StringBuilder();
        for (String field : TARGET_FIELDS) {
            if (payload.hasNonNull(field)) {
                key.append(field)
                        .append('=')
                        .append(payload.get(field).asText())
                        .append(';');
            }
        }
        return key.isEmpty() ? Optional.empty() : Optional.of(key.toString());
    }

    default Optional<JsonNode> undoOf(UUID userId, JsonNode payload) {
        return Optional.empty();
    }

    default void undo(UUID userId, JsonNode payload, JsonNode undo, Optional<JsonNode> result) {
        throw new IllegalStateException("pending action kind " + kind() + " cannot be undone");
    }

    java.util.List<String> TARGET_FIELDS =
            java.util.List.of("team", "poll", "schedule", "date", "request", "member", "memo", "proposal");
}
