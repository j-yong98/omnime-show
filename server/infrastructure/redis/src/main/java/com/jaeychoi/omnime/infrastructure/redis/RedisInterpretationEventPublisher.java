package com.jaeychoi.omnime.infrastructure.redis;

import org.springframework.data.redis.core.StringRedisTemplate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationEvent;
import com.jaeychoi.omnime.domain.interpretation.job.InterpretationEventPublisher;

import lombok.extern.slf4j.Slf4j;

@Slf4j
final class RedisInterpretationEventPublisher implements InterpretationEventPublisher {
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final String channel;

    RedisInterpretationEventPublisher(StringRedisTemplate redis, ObjectMapper objectMapper, String channel) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.channel = channel;
    }

    @Override
    public void publish(InterpretationEvent event) {
        try {
            redis.convertAndSend(channel, objectMapper.writeValueAsString(InterpretationEventPayload.from(event)));
        } catch (JsonProcessingException | org.springframework.dao.DataAccessException notDelivered) {
            log.warn("interpretation event {} was not published: {}", event.type(), notDelivered.getMessage());
        }
    }
}
