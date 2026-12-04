package com.jaeychoi.omnime.domain.assistant.tool;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.jaeychoi.omnime.domain.assistant.AgentPrincipal;

public record ToolContext(
        AgentPrincipal principal,
        UUID conversationId,
        String agentKey,
        int depth,
        String turnText,
        Optional<String> source,
        RunTrail trail,
        Optional<UUID> requestId,
        Optional<Instant> deadline,
        List<URI> images,
        Optional<TurnDevice> device,
        TurnTaint taint) {
    public ToolContext {
        Objects.requireNonNull(principal, "principal");
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(agentKey, "agentKey");
        turnText = turnText == null ? "" : turnText;
        source = source == null ? Optional.empty() : source;
        trail = trail == null ? new RunTrail() : trail;
        requestId = requestId == null ? Optional.empty() : requestId;
        deadline = deadline == null ? Optional.empty() : deadline;
        images = images == null ? List.of() : List.copyOf(images);
        device = device == null ? Optional.empty() : device;
        taint = taint == null ? new TurnTaint() : taint;
    }

    public boolean tainted() {
        return taint.marked();
    }

    public boolean guessedTarget() {
        return taint.guessed();
    }

    public static ToolContext root(AgentPrincipal principal, UUID conversationId, String agentKey) {
        return new ToolContext(
                principal,
                conversationId,
                agentKey,
                0,
                "",
                Optional.empty(),
                new RunTrail(),
                Optional.empty(),
                Optional.empty(),
                List.of(),
                Optional.empty(),
                new TurnTaint());
    }

    public ToolContext forTurn(String turnText, Optional<String> source, Optional<UUID> requestId) {
        return new ToolContext(
                principal,
                conversationId,
                agentKey,
                depth,
                turnText,
                source,
                trail,
                requestId,
                deadline,
                images,
                device,
                taint);
    }

    public ToolContext withImages(List<URI> images) {
        return new ToolContext(
                principal,
                conversationId,
                agentKey,
                depth,
                turnText,
                source,
                trail,
                requestId,
                deadline,
                images,
                device,
                taint);
    }

    public ToolContext withDevice(Optional<TurnDevice> device) {
        return new ToolContext(
                principal,
                conversationId,
                agentKey,
                depth,
                turnText,
                source,
                trail,
                requestId,
                deadline,
                images,
                device,
                taint);
    }

    public ToolContext until(Instant until) {
        Instant earlier = deadline.filter(current -> current.isBefore(until)).orElse(until);
        return new ToolContext(
                principal,
                conversationId,
                agentKey,
                depth,
                turnText,
                source,
                trail,
                requestId,
                Optional.of(earlier),
                images,
                device,
                taint);
    }

    public ToolContext delegatedTo(String agentKey) {
        return new ToolContext(
                principal,
                conversationId,
                agentKey,
                depth + 1,
                turnText,
                source,
                trail,
                requestId,
                deadline,
                images,
                device,
                taint);
    }
}
