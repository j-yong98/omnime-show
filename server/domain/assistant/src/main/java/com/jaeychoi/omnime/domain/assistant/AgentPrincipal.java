package com.jaeychoi.omnime.domain.assistant;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record AgentPrincipal(UUID userId, AgentChannel channel, Optional<UUID> connectionId) {
    public AgentPrincipal {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(channel, "channel");
        connectionId = connectionId == null ? Optional.empty() : connectionId;
        if (channel == AgentChannel.MESSENGER && connectionId.isEmpty()) {
            throw new IllegalArgumentException("a messenger principal needs its connection");
        }
    }

    public static AgentPrincipal of(UUID userId, AgentChannel channel) {
        return new AgentPrincipal(userId, channel, Optional.empty());
    }

    public static AgentPrincipal messenger(UUID userId, UUID connectionId) {
        return new AgentPrincipal(userId, AgentChannel.MESSENGER, Optional.of(connectionId));
    }
}
