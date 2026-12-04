package com.jaeychoi.omnime.domain.assistant.tool;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.jaeychoi.omnime.domain.assistant.ref.EntityKind;

public final class RunTrail {
    public record Produced(EntityKind kind, UUID id) {}

    private final List<Produced> produced = new ArrayList<>();

    public synchronized void produced(EntityKind kind, UUID id) {
        produced.add(new Produced(kind, id));
    }

    public synchronized List<Produced> all() {
        return List.copyOf(produced);
    }

    public List<UUID> idsOf(EntityKind kind) {
        return all().stream()
                .filter(item -> item.kind().equals(kind))
                .map(Produced::id)
                .toList();
    }
}
