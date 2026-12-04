package com.jaeychoi.omnime.domain.assistant;

import java.util.Objects;
import java.util.Set;

public record AgentDefinition(
        String key, String promptKey, Set<String> toolNames, AgentLimits limits, boolean answersInWords) {
    public AgentDefinition {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(promptKey, "promptKey");
        Objects.requireNonNull(limits, "limits");
        toolNames = Set.copyOf(toolNames);
    }

    public boolean allows(String toolName) {
        return toolNames.contains(toolName);
    }
}
