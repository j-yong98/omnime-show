package com.jaeychoi.omnime.domain.assistant.ref;

import java.util.Objects;
import java.util.regex.Pattern;

public record EntityKind(String name, String refPrefix) {
    private static final Pattern NAME = Pattern.compile("Entity kind name pattern");
    private static final Pattern PREFIX = Pattern.compile("Ref prefix pattern");

    public EntityKind {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(refPrefix, "refPrefix");
        if (!NAME.matcher(name).matches() || !PREFIX.matcher(refPrefix).matches()) {
            throw new IllegalArgumentException("invalid entity kind: " + name + "/" + refPrefix);
        }
    }
}
