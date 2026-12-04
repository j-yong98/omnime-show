package com.jaeychoi.omnime.domain.assistant.tool;

public interface AgentTool {
    ToolSpec spec();

    ToolOutput execute(ToolInput input, ToolContext context);

    default boolean proposes() {
        return false;
    }

    default boolean surfacesOthersText() {
        return false;
    }

    default boolean cardWhenTainted() {
        return false;
    }
}
