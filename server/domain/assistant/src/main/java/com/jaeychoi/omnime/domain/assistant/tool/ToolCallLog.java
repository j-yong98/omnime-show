package com.jaeychoi.omnime.domain.assistant.tool;

import com.jaeychoi.omnime.domain.assistant.AgentPrincipal;

public interface ToolCallLog {
    void record(Entry entry);

    record Entry(
            AgentPrincipal principal,
            String agentKey,
            String toolName,
            ToolCallOutcome outcome,
            int returned,
            int dropped) {}

    ToolCallLog NONE = entry -> {};
}
