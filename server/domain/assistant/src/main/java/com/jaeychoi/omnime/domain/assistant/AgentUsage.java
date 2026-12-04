package com.jaeychoi.omnime.domain.assistant;

import java.math.BigDecimal;

public record AgentUsage(int promptTokens, int completionTokens, int cachedTokens, boolean costKnown, BigDecimal cost) {
    public AgentUsage {
        cost = cost == null ? BigDecimal.ZERO : cost;
    }

    public static AgentUsage unreported() {
        return new AgentUsage(0, 0, 0, false, BigDecimal.ZERO);
    }
}
