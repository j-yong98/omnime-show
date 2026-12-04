package com.jaeychoi.omnime.domain.assistant;

public enum AgentChannel {
    APP,

    ANALYSIS,

    MESSENGER,

    EXTERNAL_MCP,

    SUPPORT;

    public boolean continuesConversation() {
        return this == APP;
    }
}
