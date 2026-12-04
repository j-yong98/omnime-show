package com.jaeychoi.omnime.infrastructure.redis;

import java.time.Duration;
import java.util.Optional;

import org.springframework.data.redis.core.StringRedisTemplate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jaeychoi.omnime.domain.integration.message.MessageScreeningQueue;
import com.jaeychoi.omnime.domain.integration.message.ScreeningCandidate;

import lombok.extern.slf4j.Slf4j;

@Slf4j
final class RedisMessageScreeningQueue implements MessageScreeningQueue {
    private static final String KEY = "omnime:interpretation:screening";

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    RedisMessageScreeningQueue(StringRedisTemplate redis, ObjectMapper objectMapper) {
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    @Override
    public void submit(ScreeningCandidate candidate) {
        try {
            redis.opsForList()
                    .leftPush(KEY, objectMapper.writeValueAsString(ScreeningCandidatePayload.from(candidate)));
        } catch (JsonProcessingException notSerializable) {
            throw new IllegalStateException("screening candidate could not be serialized", notSerializable);
        }
    }

    @Override
    public Optional<ScreeningCandidate> poll(Duration timeout) {
        String payload = redis.opsForList().rightPop(KEY, timeout);
        if (payload == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper
                    .readValue(payload, ScreeningCandidatePayload.class)
                    .toDomain());
        } catch (JsonProcessingException | IllegalArgumentException malformed) {
            log.warn("screening queue held a value this worker could not read");
            return Optional.empty();
        }
    }
}
