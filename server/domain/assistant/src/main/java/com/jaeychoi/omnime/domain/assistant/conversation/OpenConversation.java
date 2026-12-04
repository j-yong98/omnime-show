package com.jaeychoi.omnime.domain.assistant.conversation;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.jaeychoi.omnime.domain.assistant.AgentChannel;
import com.jaeychoi.omnime.domain.assistant.AgentMessage;
import com.jaeychoi.omnime.domain.assistant.tool.ToolCall;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public final class OpenConversation {
    private static final int READ_LIMIT = 80;

    private final ConversationStore store;
    private final Clock clock;
    private final Duration continuationGap;
    private final int historyChars;
    private final ToolResultCompaction compaction;

    public record Opened(AgentConversation conversation, List<AgentMessage> history) {}

    public Opened open(UUID userId, AgentChannel channel, ZoneId zone) {
        Instant now = clock.instant();
        if (!channel.continuesConversation()) {
            return new Opened(store.start(userId, channel, now), List.of());
        }
        AgentConversation conversation = store.latest(userId, channel)
                .filter(latest -> continues(latest, now, zone))
                .orElseGet(() -> store.start(userId, channel, now));
        return new Opened(
                conversation, clip(compaction.compact(store.lastMessages(conversation.id(), userId, READ_LIMIT))));
    }

    private boolean continues(AgentConversation latest, Instant now, ZoneId zone) {
        boolean sameDay = LocalDate.ofInstant(latest.lastMessageAt(), zone).equals(LocalDate.ofInstant(now, zone));
        boolean close = Duration.between(latest.lastMessageAt(), now).compareTo(continuationGap) < 0;
        return sameDay || close;
    }

    private List<AgentMessage> clip(List<AgentMessage> messages) {
        int used = 0;
        int start = messages.size();
        for (int i = messages.size() - 1; i >= 0; i--) {
            used += sizeOf(messages.get(i));
            if (used > historyChars) {
                break;
            }
            if (messages.get(i).role() == AgentMessage.Role.USER) {
                start = i;
            }
        }
        return List.copyOf(new ArrayList<>(messages.subList(start, messages.size())));
    }

    private static int sizeOf(AgentMessage message) {
        int size = message.text().length();
        for (ToolCall call : message.toolCalls()) {
            size += call.name().length() + call.arguments().toString().length();
        }
        return size;
    }
}
