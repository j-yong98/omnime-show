package com.jaeychoi.omnime.domain.assistant;

import com.jaeychoi.omnime.domain.assistant.tool.ToolContext;

public interface AgentProgress {
    void toolStarted(ToolContext context, String label);

    AgentProgress NONE = (context, label) -> {};
}
