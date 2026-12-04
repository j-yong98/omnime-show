package com.jaeychoi.omnime.domain.assistant.conversation;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.jaeychoi.omnime.domain.assistant.AgentChannel;

public record AgentConversation(UUID id, UUID userId, AgentChannel channel, Instant startedAt, Instant lastMessageAt) {
    public AgentConversation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(lastMessageAt, "lastMessageAt");
    }
}
