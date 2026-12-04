package com.jaeychoi.omnime.domain.assistant.conversation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.jaeychoi.omnime.domain.assistant.AgentChannel;
import com.jaeychoi.omnime.domain.assistant.AgentMessage;

public interface ConversationStore {
    Optional<AgentConversation> latest(UUID userId, AgentChannel channel);

    AgentConversation start(UUID userId, AgentChannel channel, Instant at);

    void append(UUID conversationId, UUID ownerId, String agentKey, List<AgentMessage> messages, Instant at);

    List<AgentMessage> lastMessages(UUID conversationId, UUID ownerId, int limit);

    int deleteInactiveSince(Instant before);
}
