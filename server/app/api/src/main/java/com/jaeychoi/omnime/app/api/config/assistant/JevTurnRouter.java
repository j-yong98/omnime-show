package com.jaeychoi.omnime.app.api.config.assistant;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.jaeychoi.omnime.domain.assistant.AgentChannel;
import com.jaeychoi.omnime.domain.assistant.AgentDefinition;
import com.jaeychoi.omnime.domain.assistant.AgentMessage;
import com.jaeychoi.omnime.domain.assistant.AgentPrincipal;
import com.jaeychoi.omnime.domain.assistant.conversation.TurnRouter;
import com.jaeychoi.omnime.domain.interpretation.ai.decision.Decision;
import com.jaeychoi.omnime.domain.interpretation.ai.decision.DecisionGateway;
import com.jaeychoi.omnime.domain.interpretation.ai.decision.DecisionQuestion;
import com.jaeychoi.omnime.domain.interpretation.ai.decision.DecisionRequest;
import com.jaeychoi.omnime.domain.interpretation.ai.prompt.PromptSource;
import com.jaeychoi.omnime.domain.interpretation.ai.usage.AiCaller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public final class JevTurnRouter implements TurnRouter {
    static final double CONFIDENT = 0.8;

    static final double MIXED = 0.5;

    private static final Pattern CORRECTION = Pattern.compile("Correction phrases pattern");

    private static final int CARD_TURNS_BACK = 3;

    private static final List<AgentDefinition> CARD_AGENTS =
            List.of(AssistantAgents.SCHEDULE, AssistantAgents.TEAM);

    static final String OFF_TOPIC = "Off-topic fixed reply";

    private final DecisionGateway decisions;
    private final PromptSource prompts;

    @Override
    public Route route(AgentPrincipal principal, String defaultAgentKey, List<AgentMessage> history, String text) {
        if (principal.channel() != AgentChannel.APP
                || !AssistantAgents.GUIDE.key().equals(defaultAgentKey)) {
            return Route.to(defaultAgentKey, "not-routed");
        }
        if (CORRECTION.matcher(text).find()) {
            Optional<String> maker = cardMaker(history);
            if (maker.isPresent()) {
                return Route.to(maker.get(), "card-correction");
            }
        }
        Decision decision;
        try {
            decision = decisions.decide(new DecisionRequest(
                    stateOf(history, text),
                    Map.of(
                            "action",
                            DecisionQuestion.Choice.parse(prompts.current().text("agent-route")),
                            "mixed",
                            new DecisionQuestion.YesNo(
                                    prompts.current().text("agent-mixed").strip())),
                    java.util.Optional.of(
                            new AiCaller(principal.userId(), prompts.current().version("agent-route"), false))));
        } catch (RuntimeException failed) {
            log.warn("agent front door skipped, the guide takes the turn: {}", failed.toString());
            return Route.to(defaultAgentKey, "front-door-failed");
        }
        Decision.Answer action = decision.answer("action").orElse(null);
        double mixed = decision.answer("mixed")
                .map(answer -> answer.yes() == null ? 1.0 : answer.yes())
                .orElse(1.0);
        if (action == null || action.confidence() < CONFIDENT || mixed >= MIXED) {
            return Route.to(defaultAgentKey, "guide");
        }
        return switch (action.choice()) {
            case "CREATE", "MODIFY" -> Route.to(AssistantAgents.SCHEDULE.key(), "schedule-direct");
            case "GROUP" -> Route.to(AssistantAgents.TEAM.key(), "team-direct");
            case "SETTINGS" -> Route.to(AssistantAgents.SCHEDULE.key(), "settings-direct");
            case "VIEW" -> Route.to(AssistantAgents.GUIDE_READ_ONLY.key(), "guide-read-only");
            case "NONE" -> Route.answered(defaultAgentKey, OFF_TOPIC, "fixed");
            default -> Route.to(defaultAgentKey, "guide");
        };
    }

    static Optional<String> cardMaker(List<AgentMessage> history) {
        Map<String, String> calls = new HashMap<>();
        history.forEach(message -> message.toolCalls().forEach(call -> calls.put(call.id(), call.name())));
        int users = 0;
        for (int i = history.size() - 1; i >= 0 && users < CARD_TURNS_BACK; i--) {
            AgentMessage message = history.get(i);
            if (message.role() == AgentMessage.Role.USER) {
                users++;
                continue;
            }
            if (message.role() != AgentMessage.Role.TOOL
                    || !(message.text().contains("waiting_for")
                            || message.text().contains("waiting_because"))) {
                continue;
            }
            Optional<String> maker = message.toolCallId().map(calls::get).flatMap(JevTurnRouter::agentOfTool);
            if (maker.isPresent()) {
                return maker;
            }
        }
        return Optional.empty();
    }

    private static Optional<String> agentOfTool(String toolName) {
        if (toolName.startsWith("ask_")) {
            String key = toolName.substring("ask_".length());
            return CARD_AGENTS.stream()
                    .map(AgentDefinition::key)
                    .filter(key::equals)
                    .findFirst();
        }
        List<String> having = CARD_AGENTS.stream()
                .filter(agent -> agent.allows(toolName))
                .map(AgentDefinition::key)
                .toList();
        return having.size() == 1 ? Optional.of(having.getFirst()) : Optional.empty();
    }

    private static String stateOf(List<AgentMessage> history, String text) {
        String earlier = history.stream()
                .filter(message -> message.role() == AgentMessage.Role.USER)
                .map(AgentMessage::text)
                .collect(Collectors.joining(" / "));
        return (earlier.isBlank() ? "" : "EARLIER: " + earlier + "\n") + "INPUT: " + text;
    }
}
