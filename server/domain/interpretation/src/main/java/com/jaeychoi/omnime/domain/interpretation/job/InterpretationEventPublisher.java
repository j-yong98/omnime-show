package com.jaeychoi.omnime.domain.interpretation.job;

public interface InterpretationEventPublisher {
    void publish(InterpretationEvent event);
}
