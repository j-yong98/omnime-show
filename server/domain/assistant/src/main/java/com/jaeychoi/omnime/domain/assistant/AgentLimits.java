package com.jaeychoi.omnime.domain.assistant;

import java.time.Duration;

public record AgentLimits(
        int maxSteps, int maxToolCallsPerStep, int maxToolCalls, int toolResultChars, Duration maxDuration) {
    public static final Duration DEFAULT_DURATION = Duration.ofSeconds(50);

    public AgentLimits {
        if (maxSteps < 1 || maxToolCallsPerStep < 1 || maxToolCalls < 1 || toolResultChars < 64) {
            throw new IllegalArgumentException("agent limits must be positive");
        }
        maxDuration = maxDuration == null ? DEFAULT_DURATION : maxDuration;
    }

    public AgentLimits(int maxSteps, int maxToolCallsPerStep, int maxToolCalls, int toolResultChars) {
        this(maxSteps, maxToolCallsPerStep, maxToolCalls, toolResultChars, DEFAULT_DURATION);
    }
}
