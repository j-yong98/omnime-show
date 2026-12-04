package com.jaeychoi.omnime.domain.assistant.ref;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.jaeychoi.omnime.domain.assistant.AgentPrincipal;

public record RefAlias(EntityKind from, EntityKind to, Lookup lookup) {
    public RefAlias {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(lookup, "lookup");
        if (from.equals(to)) {
            throw new IllegalArgumentException("an alias must join two kinds");
        }
    }

    @FunctionalInterface
    public interface Lookup {
        Optional<UUID> of(AgentPrincipal principal, UUID fromId);
    }
}
