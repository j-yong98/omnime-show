package com.jaeychoi.omnime.domain.assistant.tool;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ToolOutput(List<ToolEntity> entities, Map<String, Object> notes, boolean othersText) {
    public static final String USER_TEXT = "user_text";

    public ToolOutput {
        entities = List.copyOf(entities);
        notes = Collections.unmodifiableMap(new LinkedHashMap<>(notes));
    }

    public ToolOutput(List<ToolEntity> entities, Map<String, Object> notes) {
        this(entities, notes, false);
    }

    public ToolOutput withOthersText() {
        return new ToolOutput(entities, notes, true);
    }

    public ToolOutput withOthersText(ToolContext context, Collection<String> others) {
        return TurnTaint.newTo(context.turnText(), others) ? withOthersText() : this;
    }

    public static Map<String, Object> userText(String text) {
        return Map.of(USER_TEXT, text);
    }

    public static ToolOutput of(List<ToolEntity> entities) {
        return new ToolOutput(entities, Map.of());
    }

    public static ToolOutput note(String key, Object value) {
        return new ToolOutput(List.of(), Map.of(key, value));
    }
}
