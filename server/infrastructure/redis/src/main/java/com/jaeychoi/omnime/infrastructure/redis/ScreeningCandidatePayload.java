package com.jaeychoi.omnime.infrastructure.redis;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.jaeychoi.omnime.domain.integration.message.RoomSpeaker;
import com.jaeychoi.omnime.domain.integration.message.ScreeningCandidate;

record ScreeningCandidatePayload(
        String fetchedByConnectionId,
        List<String> recipientConnectionIds,
        String externalRoomId,
        String externalMessageId,
        String text,
        String occurredAt,
        String receivedAt,
        String roomProviderKey,
        String externalAuthorId) {
    static ScreeningCandidatePayload from(ScreeningCandidate candidate) {
        return new ScreeningCandidatePayload(
                candidate.fetchedByConnectionId().toString(),
                candidate.recipientConnectionIds().stream().map(UUID::toString).toList(),
                candidate.externalRoomId(),
                candidate.externalMessageId(),
                candidate.text(),
                candidate.occurredAt().toString(),
                candidate.receivedAt().toString(),
                candidate.bundled() ? candidate.roomSpeaker().providerKey() : null,
                candidate.bundled() ? candidate.roomSpeaker().externalAuthorId() : null);
    }

    ScreeningCandidate toDomain() {
        if (fetchedByConnectionId == null
                || recipientConnectionIds == null
                || occurredAt == null
                || receivedAt == null) {
            throw new IllegalArgumentException("screening candidate payload is missing required fields");
        }
        return new ScreeningCandidate(
                UUID.fromString(fetchedByConnectionId),
                recipientConnectionIds.stream().map(UUID::fromString).toList(),
                externalRoomId,
                externalMessageId,
                text,
                Instant.parse(occurredAt),
                Instant.parse(receivedAt),
                roomProviderKey == null ? null : new RoomSpeaker(roomProviderKey, externalAuthorId));
    }
}
