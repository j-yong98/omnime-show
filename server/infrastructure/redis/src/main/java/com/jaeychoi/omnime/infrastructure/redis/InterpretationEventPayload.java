package com.jaeychoi.omnime.infrastructure.redis;

import java.util.UUID;

import com.jaeychoi.omnime.domain.interpretation.job.InterpretationEvent;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationEventType;

record InterpretationEventPayload(String type, String userId, String jobId, String interpretationId, String label) {
    static InterpretationEventPayload from(InterpretationEvent event) {
        return new InterpretationEventPayload(
                event.type().wireName(),
                event.userId().toString(),
                event.jobId() == null ? null : event.jobId().toString(),
                event.interpretationId() == null
                        ? null
                        : event.interpretationId().toString(),
                event.label());
    }

    InterpretationEvent toDomain() {
        return new InterpretationEvent(
                InterpretationEventType.ofWireName(type),
                UUID.fromString(userId),
                toUuid(jobId),
                toUuid(interpretationId),
                label);
    }

    private static UUID toUuid(String value) {
        return value == null ? null : UUID.fromString(value);
    }
}
