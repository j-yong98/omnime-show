package com.jaeychoi.omnime.app.api.controller;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.jaeychoi.omnime.domain.interpretation.job.InterpretationEvent;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationEventSubscriber;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class UserEventStreams {
    private static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(15);

    private final Map<UUID, Set<SseEmitter>> streams = new ConcurrentHashMap<>();
    private final ScheduledExecutorService heartbeats = Executors.newSingleThreadScheduledExecutor(
            runnable -> Thread.ofPlatform().name("sse-heartbeat").daemon(true).unstarted(runnable));

    private final InterpretationEventSubscriber subscriber;
    private final Duration streamTimeout;

    UserEventStreams(
            InterpretationEventSubscriber subscriber, Duration ttl) {
        this.subscriber = subscriber;
        this.streamTimeout = ttl;
    }

    @PostConstruct
    void start() {
        subscriber.subscribe(this::deliver);
        heartbeats.scheduleAtFixedRate(
                this::beat, HEARTBEAT_INTERVAL.toMillis(), HEARTBEAT_INTERVAL.toMillis(), TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    void stop() {
        heartbeats.shutdownNow();
        streams.values().forEach(perUser -> perUser.forEach(SseEmitter::complete));
        streams.clear();
    }

    public SseEmitter open(UUID userId) {
        SseEmitter emitter = new SseEmitter(streamTimeout.toMillis());
        streams.computeIfAbsent(userId, key -> ConcurrentHashMap.newKeySet()).add(emitter);
        emitter.onCompletion(() -> remove(userId, emitter));
        emitter.onTimeout(() -> remove(userId, emitter));
        emitter.onError(error -> remove(userId, emitter));

        send(userId, emitter, SseEmitter.event().comment("stream open"));
        return emitter;
    }

    private void deliver(InterpretationEvent event) {
        Set<SseEmitter> perUser = streams.get(event.userId());
        if (perUser == null) {
            return;
        }
        SseEmitter.SseEventBuilder message =
                SseEmitter.event().name(event.type().wireName()).data(payload(event));
        perUser.forEach(emitter -> send(event.userId(), emitter, message));
    }

    private static Map<String, String> payload(InterpretationEvent event) {
        Map<String, String> data = new java.util.LinkedHashMap<>();
        data.put("type", event.type().wireName());
        if (event.jobId() != null) {
            data.put("jobId", event.jobId().toString());
        }
        if (event.interpretationId() != null) {
            data.put("interpretationId", event.interpretationId().toString());
        }
        if (event.label() != null) {
            data.put("label", event.label());
        }
        return data;
    }

    private void beat() {
        streams.forEach((userId, perUser) -> perUser.forEach(
                emitter -> send(userId, emitter, SseEmitter.event().comment("heartbeat"))));
    }

    private void send(UUID userId, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException closed) {
            remove(userId, emitter);
            emitter.completeWithError(closed);
        }
    }

    private void remove(UUID userId, SseEmitter emitter) {
        streams.computeIfPresent(userId, (key, perUser) -> {
            perUser.remove(emitter);
            return perUser.isEmpty() ? null : perUser;
        });
    }
}
