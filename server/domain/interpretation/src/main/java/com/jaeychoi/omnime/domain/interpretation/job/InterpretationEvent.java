package com.jaeychoi.omnime.domain.interpretation.job;

import java.util.UUID;

public record InterpretationEvent(
        InterpretationEventType type, UUID userId, UUID jobId, UUID interpretationId, String label) {
    public InterpretationEvent(InterpretationEventType type, UUID userId, UUID jobId, UUID interpretationId) {
        this(type, userId, jobId, interpretationId, null);
    }

    public static InterpretationEvent progress(UUID userId, UUID jobId, String label) {
        return new InterpretationEvent(InterpretationEventType.AGENT_PROGRESS, userId, jobId, null, label);
    }
}
