package com.jaeychoi.omnime.domain.interpretation.job;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

public interface InterpretationJobQueue {
    void enqueue(UUID jobId);

    Optional<UUID> poll(Duration timeout);
}
