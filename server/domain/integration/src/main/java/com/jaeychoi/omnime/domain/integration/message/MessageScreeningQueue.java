package com.jaeychoi.omnime.domain.integration.message;

import java.time.Duration;
import java.util.Optional;

public interface MessageScreeningQueue extends MessageScreeningGateway {
    Optional<ScreeningCandidate> poll(Duration timeout);
}
