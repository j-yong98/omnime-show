package com.jaeychoi.omnime.domain.assistant.action;

import java.util.Optional;

@FunctionalInterface
public interface ActionFailures {
    ActionFailures NONE = refused -> Optional.empty();

    Optional<String> lastingMessageOf(RuntimeException refused);
}
