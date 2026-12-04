package com.jaeychoi.omnime.domain.assistant.tool;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public final class ToolInput {
    private final ObjectNode arguments;
    private final Map<String, UUID> refs;
    private final Map<String, List<ToolItem>> items;
    private final int proposalsLeft;

    ToolInput(ObjectNode arguments, Map<String, UUID> refs) {
        this(arguments, refs, Map.of(), 0);
    }

    ToolInput(ObjectNode arguments, Map<String, UUID> refs, Map<String, List<ToolItem>> items, int proposalsLeft) {
        this.arguments = arguments;
        this.refs = Map.copyOf(refs);
        this.items = Map.copyOf(items);
        this.proposalsLeft = proposalsLeft;
    }

    public List<ToolItem> items(String name) {
        return items.getOrDefault(name, List.of());
    }

    public int proposalsLeft() {
        return proposalsLeft;
    }

    public Optional<String> text(String name) {
        JsonNode node = arguments.get(name);
        return node == null || node.isNull() ? Optional.empty() : Optional.of(node.asText());
    }

    public String requireText(String name) {
        return text(name).orElseThrow(() -> new IllegalStateException("missing validated param: " + name));
    }

    public Optional<Long> integer(String name) {
        JsonNode node = arguments.get(name);
        return node == null || node.isNull() ? Optional.empty() : Optional.of(node.asLong());
    }

    public Optional<Boolean> bool(String name) {
        JsonNode node = arguments.get(name);
        return node == null || node.isNull() ? Optional.empty() : Optional.of(node.asBoolean());
    }

    public List<String> texts(String name) {
        JsonNode node = arguments.get(name);
        List<String> values = new ArrayList<>();
        if (node != null && node.isArray()) {
            node.forEach(item -> values.add(item.asText()));
        }
        return List.copyOf(values);
    }

    public Optional<UUID> optionalRef(String name) {
        return Optional.ofNullable(refs.get(name));
    }

    public UUID ref(String name) {
        UUID id = refs.get(name);
        if (id == null) {
            throw new IllegalStateException("not a resolved ref param: " + name);
        }
        return id;
    }
}
