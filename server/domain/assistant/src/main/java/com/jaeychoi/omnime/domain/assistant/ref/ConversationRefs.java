package com.jaeychoi.omnime.domain.assistant.ref;

import java.util.Optional;
import java.util.UUID;

public interface ConversationRefs {
    String register(UUID conversationId, UUID ownerId, EntityKind kind, UUID entityId);

    Optional<UUID> resolve(UUID conversationId, UUID ownerId, EntityKind kind, String ref);
}
