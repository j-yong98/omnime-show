package com.jaeychoi.omnime.domain.assistant.conversation;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.jaeychoi.omnime.domain.assistant.ref.EntityKind;

public record Picked(EntityKind kind, UUID id, int start, int length, Optional<String> note) {
    public Picked {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(id, "id");
        note = note == null ? Optional.empty() : note;
        if (start < 0 || length <= 0) {
            throw new IllegalArgumentException("a pick must cover part of the text");
        }
    }
}
