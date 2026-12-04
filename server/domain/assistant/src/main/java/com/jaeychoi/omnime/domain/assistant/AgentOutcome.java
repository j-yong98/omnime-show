package com.jaeychoi.omnime.domain.assistant;

import java.util.List;
import java.util.Optional;

public record AgentOutcome(Optional<String> answer, List<AgentMessage> added, Ending ending, int toolCalls) {
    public enum Ending {
        ANSWERED,

        STEP_LIMIT,

        TOOL_LIMIT,

        TIME_LIMIT
    }

    public AgentOutcome {
        answer = answer == null ? Optional.empty() : answer;
        added = List.copyOf(added);
    }
}
