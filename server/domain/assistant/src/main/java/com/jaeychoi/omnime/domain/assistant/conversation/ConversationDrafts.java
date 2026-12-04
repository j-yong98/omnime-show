package com.jaeychoi.omnime.domain.assistant.conversation;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

public interface ConversationDrafts {
    Optional<JsonNode> find(UUID conversationId, String kind);

    void save(UUID conversationId, String kind, JsonNode draft, Duration ttl);

    void delete(UUID conversationId, String kind);
}
