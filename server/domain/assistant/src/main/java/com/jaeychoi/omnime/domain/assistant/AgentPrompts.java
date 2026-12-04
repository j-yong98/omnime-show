package com.jaeychoi.omnime.domain.assistant;

import com.jaeychoi.omnime.domain.assistant.tool.ToolContext;

public interface AgentPrompts {
    String textOf(String promptKey, ToolContext context);
}
