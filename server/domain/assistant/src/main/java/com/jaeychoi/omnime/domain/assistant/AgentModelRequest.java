package com.jaeychoi.omnime.domain.assistant;

import java.net.URI;
import java.util.List;
import java.util.Objects;

import com.jaeychoi.omnime.domain.assistant.tool.ToolSpec;

public record AgentModelRequest(
        String agentKey,
        String systemPrompt,
        List<AgentMessage> messages,
        List<ToolSpec> tools,
        AgentPrincipal principal,
        List<URI> images,
        boolean answerOnly) {
    public AgentModelRequest {
        Objects.requireNonNull(agentKey, "agentKey");
        Objects.requireNonNull(systemPrompt, "systemPrompt");
        Objects.requireNonNull(principal, "principal");
        messages = List.copyOf(messages);
        tools = List.copyOf(tools);
        images = images == null ? List.of() : List.copyOf(images);
    }

    public AgentModelRequest(
            String agentKey,
            String systemPrompt,
            List<AgentMessage> messages,
            List<ToolSpec> tools,
            AgentPrincipal principal) {
        this(agentKey, systemPrompt, messages, tools, principal, List.of(), false);
    }

    public AgentModelRequest(
            String agentKey,
            String systemPrompt,
            List<AgentMessage> messages,
            List<ToolSpec> tools,
            AgentPrincipal principal,
            List<URI> images) {
        this(agentKey, systemPrompt, messages, tools, principal, images, false);
    }
}
