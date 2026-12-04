package com.jaeychoi.omnime.domain.assistant.tool;

import java.util.Objects;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.NullNode;

public record ToolCall(String id, String name, JsonNode arguments) {
    public ToolCall {
        Objects.requireNonNull(id, "id");
        name = name == null ? "" : name;
        arguments = arguments == null ? NullNode.getInstance() : arguments;
    }
}
