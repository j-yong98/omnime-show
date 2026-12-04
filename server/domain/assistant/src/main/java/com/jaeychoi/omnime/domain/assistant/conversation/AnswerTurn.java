package com.jaeychoi.omnime.domain.assistant.conversation;

import java.net.URI;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.jaeychoi.omnime.domain.assistant.AgentCatalog;
import com.jaeychoi.omnime.domain.assistant.AgentDefinition;
import com.jaeychoi.omnime.domain.assistant.AgentMessage;
import com.jaeychoi.omnime.domain.assistant.AgentOutcome;
import com.jaeychoi.omnime.domain.assistant.AgentPrincipal;
import com.jaeychoi.omnime.domain.assistant.AgentRunner;
import com.jaeychoi.omnime.domain.assistant.tool.RunTrail;
import com.jaeychoi.omnime.domain.assistant.tool.ToolContext;
import com.jaeychoi.omnime.domain.assistant.tool.ToolGate;
import com.jaeychoi.omnime.domain.assistant.tool.TurnDevice;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public final class AnswerTurn {
    private final OpenConversation conversations;
    private final ConversationStore store;
    private final AgentRunner runner;
    private final AgentCatalog agents;
    private final Clock clock;
    private final TurnRouter router;
    private final ToolGate gate;

    public record Turn(
            UUID conversationId,
            Optional<String> answer,
            List<RunTrail.Produced> produced,
            AgentOutcome.Ending ending,
            String route) {}

    public Turn answer(
            AgentPrincipal principal,
            ZoneId zone,
            String agentKey,
            String text,
            Optional<String> source,
            Optional<UUID> requestId) {
        return answer(principal, zone, agentKey, text, List.of(), List.of(), source, requestId);
    }

    public Turn answer(
            AgentPrincipal principal,
            ZoneId zone,
            String agentKey,
            String said,
            List<Picked> picked,
            List<URI> images,
            Optional<String> source,
            Optional<UUID> requestId) {
        return answer(principal, zone, agentKey, said, picked, images, Optional.empty(), source, requestId);
    }

    public Turn answer(
            AgentPrincipal principal,
            ZoneId zone,
            String agentKey,
            String said,
            List<Picked> picked,
            List<URI> images,
            Optional<TurnDevice> device,
            Optional<String> source,
            Optional<UUID> requestId) {
        OpenConversation.Opened opened = conversations.open(principal.userId(), principal.channel(), zone);
        UUID conversationId = opened.conversation().id();
        String text = marked(ToolContext.root(principal, conversationId, agentKey), said, picked);

        TurnRouter.Route route = images.isEmpty()
                ? router.route(principal, agentKey, opened.history(), text)
                : TurnRouter.Route.to(agentKey, "photos");
        if (route.fixedAnswer().isPresent()) {
            String answer = route.fixedAnswer().get();
            store.append(
                    conversationId,
                    principal.userId(),
                    route.agentKey(),
                    List.of(AgentMessage.user(text), AgentMessage.assistant(answer, List.of())),
                    clock.instant());
            return new Turn(
                    conversationId, Optional.of(answer), List.of(), AgentOutcome.Ending.ANSWERED, route.reason());
        }
        AgentDefinition agent = agents.require(route.agentKey());
        ToolContext context = ToolContext.root(principal, conversationId, agent.key())
                .forTurn(text, source, requestId)
                .withImages(images)
                .withDevice(device);
        AgentOutcome outcome = runner.run(agent, context, opened.history(), text);
        store.append(conversationId, principal.userId(), agent.key(), outcome.added(), clock.instant());
        return new Turn(conversationId, outcome.answer(), context.trail().all(), outcome.ending(), route.reason());
    }

    private String marked(ToolContext context, String said, List<Picked> picked) {
        StringBuilder text = new StringBuilder(said);
        picked.stream()
                .filter(pick -> pick.start() + pick.length() <= said.length())
                .sorted(Comparator.comparingInt(Picked::start).reversed())
                .forEach(pick -> gate.introduce(context, pick.kind(), pick.id())
                        .ifPresent(ref -> text.insert(
                                pick.start() + pick.length(),
                                "[" + ref + pick.note().map(note -> ", " + note).orElse("") + "]")));
        return text.toString();
    }
}
