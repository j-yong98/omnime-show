package com.jaeychoi.omnime.domain.assistant.tool;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import com.jaeychoi.omnime.domain.assistant.ref.EntityKind;

public record ToolEntity(EntityKind kind, UUID id, Map<String, Object> fields) {
    public ToolEntity {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(id, "id");
        fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }
}
