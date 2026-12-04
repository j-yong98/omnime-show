package com.jaeychoi.omnime.domain.assistant;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.jaeychoi.omnime.domain.assistant.tool.ToolCall;

public record AgentMessage(Role role, String text, List<ToolCall> toolCalls, Optional<String> toolCallId) {
    public enum Role {
        USER,
        ASSISTANT,
        TOOL
    }

    public AgentMessage {
        Objects.requireNonNull(role, "role");
        text = text == null ? "" : text;
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
        toolCallId = toolCallId == null ? Optional.empty() : toolCallId;
    }

    public static AgentMessage user(String text) {
        return new AgentMessage(Role.USER, text, List.of(), Optional.empty());
    }

    public static AgentMessage assistant(String text, List<ToolCall> toolCalls) {
        return new AgentMessage(Role.ASSISTANT, text, toolCalls, Optional.empty());
    }

    public static AgentMessage toolResult(String toolCallId, String content) {
        return new AgentMessage(Role.TOOL, content, List.of(), Optional.of(toolCallId));
    }
}
