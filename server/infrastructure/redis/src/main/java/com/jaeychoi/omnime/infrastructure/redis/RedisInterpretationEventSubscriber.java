package com.jaeychoi.omnime.infrastructure.redis;

import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationEvent;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationEventSubscriber;

import lombok.extern.slf4j.Slf4j;

@Slf4j
final class RedisInterpretationEventSubscriber implements InterpretationEventSubscriber {
    private final RedisMessageListenerContainer listeners;
    private final ObjectMapper objectMapper;
    private final String channel;

    RedisInterpretationEventSubscriber(
            RedisMessageListenerContainer listeners, ObjectMapper objectMapper, String channel) {
        this.listeners = listeners;
        this.objectMapper = objectMapper;
        this.channel = channel;
    }

    @Override
    public void subscribe(Consumer<InterpretationEvent> listener) {
        listeners.addMessageListener(
                (message, pattern) -> deliver(listener, new String(message.getBody(), StandardCharsets.UTF_8)),
                ChannelTopic.of(channel));
    }

    private void deliver(Consumer<InterpretationEvent> listener, String body) {
        InterpretationEvent event;
        try {
            event = objectMapper
                    .readValue(body, InterpretationEventPayload.class)
                    .toDomain();
        } catch (com.fasterxml.jackson.core.JsonProcessingException | IllegalArgumentException unreadable) {
            log.warn("interpretation event could not be read: {}", unreadable.getMessage());
            return;
        }
        listener.accept(event);
    }
}
