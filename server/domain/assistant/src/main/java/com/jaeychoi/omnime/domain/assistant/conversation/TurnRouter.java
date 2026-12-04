package com.jaeychoi.omnime.domain.assistant.conversation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.jaeychoi.omnime.domain.assistant.AgentMessage;
import com.jaeychoi.omnime.domain.assistant.AgentPrincipal;

public interface TurnRouter {
    record Route(String agentKey, Optional<String> fixedAnswer, String reason) {
        public Route {
            Objects.requireNonNull(agentKey, "agentKey");
            fixedAnswer = fixedAnswer == null ? Optional.empty() : fixedAnswer;
            reason = reason == null ? "" : reason;
        }

        public static Route to(String agentKey, String reason) {
            return new Route(agentKey, Optional.empty(), reason);
        }

        public static Route answered(String agentKey, String answer, String reason) {
            return new Route(agentKey, Optional.of(answer), reason);
        }
    }

    Route route(AgentPrincipal principal, String defaultAgentKey, List<AgentMessage> history, String text);

    TurnRouter DEFAULT = (principal, defaultAgentKey, history, text) -> Route.to(defaultAgentKey, "default");
}
