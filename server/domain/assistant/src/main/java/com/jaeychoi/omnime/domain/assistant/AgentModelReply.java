package com.jaeychoi.omnime.domain.assistant;

import java.util.List;

import com.jaeychoi.omnime.domain.assistant.tool.ToolCall;

public record AgentModelReply(String text, List<ToolCall> toolCalls, String model, AgentUsage usage) {
    public AgentModelReply {
        text = text == null ? "" : text;
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
        model = model == null ? "" : model;
        usage = usage == null ? AgentUsage.unreported() : usage;
    }

    public static AgentModelReply answer(String text) {
        return new AgentModelReply(text, List.of(), "", AgentUsage.unreported());
    }

    public static AgentModelReply calls(ToolCall... calls) {
        return new AgentModelReply("", List.of(calls), "", AgentUsage.unreported());
    }

    public boolean hasToolCalls() {
        return !toolCalls.isEmpty();
    }
}
