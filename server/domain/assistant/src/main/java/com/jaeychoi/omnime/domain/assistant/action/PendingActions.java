package com.jaeychoi.omnime.domain.assistant.action;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;
import com.jaeychoi.omnime.domain.assistant.tool.ToolContext;
import com.jaeychoi.omnime.support.common.UuidV7;

public final class PendingActions {
    private final PendingActionStore store;
    private final Map<String, ActionHandler> handlers;
    private final Clock clock;
    private final Duration ttl;
    private final ActionFailures failures;
    private final Duration undoWindow;

    public PendingActions(PendingActionStore store, List<ActionHandler> handlers, Clock clock, Duration ttl) {
        this(store, handlers, clock, ttl, ActionFailures.NONE);
    }

    public PendingActions(
            PendingActionStore store,
            List<ActionHandler> handlers,
            Clock clock,
            Duration ttl,
            ActionFailures failures) {
        this(store, handlers, clock, ttl, failures, ttl);
    }

    public PendingActions(
            PendingActionStore store,
            List<ActionHandler> handlers,
            Clock clock,
            Duration ttl,
            ActionFailures failures,
            Duration undoWindow) {
        this.failures = failures;
        this.undoWindow = undoWindow;
        this.store = store;
        this.handlers =
                handlers.stream().collect(Collectors.toUnmodifiableMap(ActionHandler::kind, Function.identity()));
        this.clock = clock;
        this.ttl = ttl;
    }

    public PendingAction offer(ToolContext context, String kind, JsonNode payload, String summary) {
        if (!handlers.containsKey(kind)) {
            throw new IllegalStateException("no handler for pending action kind: " + kind);
        }
        Instant now = clock.instant();
        PendingAction action = new PendingAction(
                UuidV7.generate(now),
                context.principal().userId(),
                context.conversationId(),
                context.requestId(),
                kind,
                payload,
                summary,
                PendingAction.Status.PENDING,
                now,
                Optional.empty(),
                Optional.empty());
        store.save(action);
        closeOthers(
                action,
                new PendingAction.Closure(
                        PendingAction.Closure.Reason.SUPERSEDED, context.requestId(), Optional.empty()));
        return action;
    }

    public PendingAction apply(ToolContext context, String kind, JsonNode payload, String summary, String doneSummary) {
        ActionHandler handler = handlers.get(kind);
        if (handler == null) {
            throw new IllegalStateException("no handler for pending action kind: " + kind);
        }
        UUID userId = context.principal().userId();
        Optional<JsonNode> undo;
        Optional<JsonNode> result;
        try {
            undo = handler.undoOf(userId, payload);
            result = handler.executeNow(userId, payload);
        } catch (RuntimeException refused) {
            return offer(context, kind, payload, summary);
        }
        Instant now = clock.instant();
        PendingAction action = new PendingAction(
                UuidV7.generate(now),
                userId,
                context.conversationId(),
                context.requestId(),
                kind,
                payload,
                doneSummary,
                PendingAction.Status.DONE,
                now,
                Optional.of(now),
                result,
                Optional.empty(),
                Optional.of(new PendingAction.Automatic(undo, Optional.empty())));
        store.save(action);
        closeOthers(
                action,
                new PendingAction.Closure(
                        PendingAction.Closure.Reason.SIBLING_DONE, Optional.empty(), Optional.empty()));
        return action;
    }

    public PendingAction undo(UUID userId, UUID actionId) {
        PendingAction action =
                store.find(userId, actionId).orElseThrow(() -> new PendingActionNotFoundException(actionId));
        PendingAction.Automatic automatic =
                action.automatic().orElseThrow(() -> new PendingActionNotUndoableException(actionId));
        if (automatic.undoneAt().isPresent()) {
            throw new PendingActionAlreadyUndoneException(actionId);
        }
        Instant until = undoableUntil(action).orElseThrow(() -> new PendingActionNotUndoableException(actionId));
        Instant now = clock.instant();
        if (!now.isBefore(until)) {
            throw new PendingActionUndoExpiredException(actionId, until);
        }
        if (!store.markUndone(userId, actionId, now)) {
            throw new PendingActionAlreadyUndoneException(actionId);
        }
        try {
            handlers.get(action.kind())
                    .undo(userId, action.payload(), automatic.undo().orElseThrow(), action.result());
        } catch (RuntimeException refused) {
            store.clearUndone(userId, actionId);
            throw refused;
        }
        return new PendingAction(
                action.id(),
                action.userId(),
                action.conversationId(),
                action.requestId(),
                action.kind(),
                action.payload(),
                action.summary(),
                action.status(),
                action.createdAt(),
                action.decidedAt(),
                action.result(),
                action.closure(),
                Optional.of(new PendingAction.Automatic(automatic.undo(), Optional.of(now))));
    }

    public Optional<Instant> undoableUntil(PendingAction action) {
        return action.automatic()
                .filter(PendingAction.Automatic::reversible)
                .filter(automatic -> action.status() == PendingAction.Status.DONE)
                .flatMap(automatic -> action.decidedAt())
                .map(done -> done.plus(undoWindow));
    }

    private void closeOthers(PendingAction kept, PendingAction.Closure closure) {
        Optional<String> target = handlers.get(kept.kind()).targetOf(kept.payload());
        if (target.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        for (PendingAction other : store.pending(kept.userId(), cutoff())) {
            if (!other.id().equals(kept.id())
                    && other.kind().equals(kept.kind())
                    && handlers.get(other.kind()).targetOf(other.payload()).equals(target)) {
                store.close(kept.userId(), other.id(), PendingAction.Status.PENDING, closure, now);
            }
        }
    }

    public Map<UUID, List<PendingAction>> closedBy(UUID userId, Collection<UUID> requestIds) {
        if (requestIds.isEmpty()) {
            return Map.of();
        }
        return store.closedBy(userId, requestIds).stream()
                .filter(action -> action.closure()
                        .flatMap(PendingAction.Closure::byRequestId)
                        .isPresent())
                .collect(Collectors.groupingBy(action -> action.closure()
                        .flatMap(PendingAction.Closure::byRequestId)
                        .get()));
    }

    public List<PendingAction> pending(UUID userId) {
        return store.pending(userId, cutoff());
    }

    public Map<UUID, List<PendingAction>> ofRequests(UUID userId, Collection<UUID> requestIds) {
        if (requestIds.isEmpty()) {
            return Map.of();
        }
        return store.ofRequests(userId, requestIds).stream()
                .filter(action -> action.requestId().isPresent())
                .collect(Collectors.groupingBy(action -> action.requestId().get()));
    }

    public Instant expiresAt(PendingAction action) {
        return action.createdAt().plus(ttl);
    }

    public PendingAction confirm(UUID userId, UUID actionId, JsonNode input) {
        PendingAction action = waiting(userId, actionId);
        Instant now = clock.instant();
        if (!store.move(userId, actionId, PendingAction.Status.PENDING, PendingAction.Status.RUNNING, cutoff(), now)) {
            throw decided(userId, actionId);
        }
        ActionHandler handler = handlers.get(action.kind());
        Optional<JsonNode> result;
        try {
            result = handler.execute(userId, action.payload(), input);
        } catch (RuntimeException refused) {
            Optional<String> lasting = failures.lastingMessageOf(refused);
            if (lasting.isPresent()) {
                store.close(
                        userId,
                        actionId,
                        PendingAction.Status.RUNNING,
                        new PendingAction.Closure(
                                PendingAction.Closure.Reason.CANNOT_SUCCEED, Optional.empty(), lasting),
                        clock.instant());
            } else {
                store.finish(userId, actionId, PendingAction.Status.PENDING, Optional.empty(), clock.instant());
            }
            throw refused;
        }
        Instant done = clock.instant();
        store.finish(userId, actionId, PendingAction.Status.DONE, result, done);
        closeOthers(
                action,
                new PendingAction.Closure(
                        PendingAction.Closure.Reason.SIBLING_DONE, Optional.empty(), Optional.empty()));
        return new PendingAction(
                action.id(),
                action.userId(),
                action.conversationId(),
                action.requestId(),
                action.kind(),
                action.payload(),
                action.summary(),
                PendingAction.Status.DONE,
                action.createdAt(),
                Optional.of(done),
                result);
    }

    public void decline(UUID userId, UUID actionId) {
        waiting(userId, actionId);
        if (!store.move(
                userId,
                actionId,
                PendingAction.Status.PENDING,
                PendingAction.Status.DECLINED,
                cutoff(),
                clock.instant())) {
            throw decided(userId, actionId);
        }
    }

    public boolean dismiss(UUID userId, UUID actionId, UUID requestId) {
        return store.close(
                userId,
                actionId,
                PendingAction.Status.PENDING,
                new PendingAction.Closure(
                        PendingAction.Closure.Reason.DISMISSED, Optional.of(requestId), Optional.empty()),
                clock.instant());
    }

    public PendingAction doneInApp(UUID userId, UUID actionId) {
        waiting(userId, actionId);
        if (!store.close(
                userId,
                actionId,
                PendingAction.Status.PENDING,
                new PendingAction.Closure(PendingAction.Closure.Reason.DONE_IN_APP, Optional.empty(), Optional.empty()),
                clock.instant())) {
            throw decided(userId, actionId);
        }
        return store.find(userId, actionId).orElseThrow(() -> new PendingActionNotFoundException(actionId));
    }

    public boolean supersede(ToolContext context, UUID actionId) {
        UUID userId = context.principal().userId();
        boolean live = store.find(userId, actionId)
                .filter(found -> !found.createdAt().isBefore(cutoff()))
                .isPresent();
        return live
                && store.close(
                        userId,
                        actionId,
                        PendingAction.Status.PENDING,
                        new PendingAction.Closure(
                                PendingAction.Closure.Reason.SUPERSEDED, context.requestId(), Optional.empty()),
                        clock.instant());
    }

    public Optional<PendingAction> find(UUID userId, UUID actionId) {
        return store.find(userId, actionId);
    }

    private PendingAction waiting(UUID userId, UUID actionId) {
        PendingAction action = store.find(userId, actionId)
                .filter(found -> !found.createdAt().isBefore(cutoff()))
                .orElseThrow(() -> new PendingActionNotFoundException(actionId));
        if (action.status() != PendingAction.Status.PENDING) {
            throw new PendingActionDecidedException(actionId, action.status());
        }
        return action;
    }

    private RuntimeException decided(UUID userId, UUID actionId) {
        PendingAction.Status now =
                store.find(userId, actionId).map(PendingAction::status).orElse(PendingAction.Status.DECLINED);
        return new PendingActionDecidedException(actionId, now);
    }

    private Instant cutoff() {
        return clock.instant().minus(ttl);
    }
}
