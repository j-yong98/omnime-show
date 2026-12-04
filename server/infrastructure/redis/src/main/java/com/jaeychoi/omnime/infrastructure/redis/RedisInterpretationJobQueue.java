package com.jaeychoi.omnime.infrastructure.redis;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;

import com.jaeychoi.omnime.domain.interpretation.job.InterpretationJobQueue;

import lombok.extern.slf4j.Slf4j;

@Slf4j
final class RedisInterpretationJobQueue implements InterpretationJobQueue {
    private static final String KEY = "omnime:interpretation:jobs";

    private final StringRedisTemplate redis;

    RedisInterpretationJobQueue(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void enqueue(UUID jobId) {
        redis.opsForList().leftPush(KEY, jobId.toString());
    }

    @Override
    public Optional<UUID> poll(Duration timeout) {
        String jobId = redis.opsForList().rightPop(KEY, timeout);
        if (jobId == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(jobId));
        } catch (IllegalArgumentException malformed) {
            log.warn("interpretation queue held a value that is not a job id");
            return Optional.empty();
        }
    }
}
