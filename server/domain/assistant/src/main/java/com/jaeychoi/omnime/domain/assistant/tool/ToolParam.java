package com.jaeychoi.omnime.domain.assistant.tool;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

import com.jaeychoi.omnime.domain.assistant.ref.EntityKind;

public record ToolParam(
        String name,
        ToolParamType type,
        boolean required,
        String description,
        Optional<EntityKind> refKind,
        boolean narrowsOnly,
        List<ToolParam> fields) {
    private static final Pattern NAME = Pattern.compile("Param name pattern");

    public ToolParam {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(description, "description");
        refKind = refKind == null ? Optional.empty() : refKind;
        fields = fields == null ? List.of() : List.copyOf(fields);
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("invalid tool param name: " + name);
        }
        if ((type == ToolParamType.REF) != refKind.isPresent()) {
            throw new IllegalArgumentException("a ref param needs its kind, and only a ref param has one: " + name);
        }
        if (narrowsOnly && (type != ToolParamType.REF || required)) {
            throw new IllegalArgumentException("only an optional ref can narrow only: " + name);
        }
        if ((type == ToolParamType.OBJECT_LIST) != !fields.isEmpty()) {
            throw new IllegalArgumentException(
                    "an object list needs its fields, and only an object list has them: " + name);
        }
        if (fields.stream()
                .anyMatch(field -> field.type() == ToolParamType.REF || field.type() == ToolParamType.OBJECT_LIST)) {
            throw new IllegalArgumentException("an item holds no ref and no nested list: " + name);
        }
        if (fields.stream().map(ToolParam::name).distinct().count() != fields.size()) {
            throw new IllegalArgumentException("duplicate item field in " + name);
        }
    }

    public ToolParam(
            String name,
            ToolParamType type,
            boolean required,
            String description,
            Optional<EntityKind> refKind,
            boolean narrowsOnly) {
        this(name, type, required, description, refKind, narrowsOnly, List.of());
    }

    public ToolParam(
            String name, ToolParamType type, boolean required, String description, Optional<EntityKind> refKind) {
        this(name, type, required, description, refKind, false);
    }

    public ToolParam narrowing() {
        return new ToolParam(name, type, required, description, refKind, true, fields);
    }

    public static ToolParam text(String name, String description) {
        return new ToolParam(name, ToolParamType.TEXT, true, description, Optional.empty());
    }

    public static ToolParam optionalText(String name, String description) {
        return new ToolParam(name, ToolParamType.TEXT, false, description, Optional.empty());
    }

    public static ToolParam integer(String name, String description) {
        return new ToolParam(name, ToolParamType.INTEGER, true, description, Optional.empty());
    }

    public static ToolParam optionalInteger(String name, String description) {
        return new ToolParam(name, ToolParamType.INTEGER, false, description, Optional.empty());
    }

    public static ToolParam flag(String name, String description) {
        return new ToolParam(name, ToolParamType.BOOLEAN, false, description, Optional.empty());
    }

    public static ToolParam texts(String name, String description) {
        return new ToolParam(name, ToolParamType.TEXT_LIST, false, description, Optional.empty());
    }

    public static ToolParam objects(String name, String description, List<ToolParam> fields) {
        return new ToolParam(name, ToolParamType.OBJECT_LIST, true, description, Optional.empty(), false, fields);
    }

    public static ToolParam ref(String name, EntityKind kind, String description) {
        return new ToolParam(name, ToolParamType.REF, true, description, Optional.of(kind));
    }

    public static ToolParam optionalRef(String name, EntityKind kind, String description) {
        return new ToolParam(name, ToolParamType.REF, false, description, Optional.of(kind));
    }
}
