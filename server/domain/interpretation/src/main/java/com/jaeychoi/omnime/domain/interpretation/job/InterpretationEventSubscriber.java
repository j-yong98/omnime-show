package com.jaeychoi.omnime.domain.interpretation.job;

import java.util.function.Consumer;

public interface InterpretationEventSubscriber {
    void subscribe(Consumer<InterpretationEvent> listener);
}
