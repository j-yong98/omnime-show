package com.jaeychoi.omnime.domain.assistant.tool;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public record ToolSpec(String name, String description, List<ToolParam> params, String progressLabel) {
    private static final Pattern NAME = Pattern.compile("Tool name pattern");

    public ToolSpec {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(progressLabel, "progressLabel");
        params = List.copyOf(params);
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("invalid tool name: " + name);
        }
        if (params.stream().map(ToolParam::name).distinct().count() != params.size()) {
            throw new IllegalArgumentException("duplicate tool param in " + name);
        }
    }

    public ObjectNode inputSchema(ObjectMapper json) {
        return objectSchema(json, params);
    }

    private static ObjectNode objectSchema(ObjectMapper json, List<ToolParam> params) {
        ObjectNode schema = json.createObjectNode().put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        ArrayNode required = schema.putArray("required");
        for (ToolParam param : params) {
            ObjectNode property = properties.putObject(param.name());
            switch (param.type()) {
                case TEXT, REF -> property.put("type", "string");
                case INTEGER -> property.put("type", "integer");
                case BOOLEAN -> property.put("type", "boolean");
                case TEXT_LIST -> property.put("type", "array")
                        .putObject("items")
                        .put("type", "string");
                case OBJECT_LIST -> property.put("type", "array").set("items", objectSchema(json, param.fields()));
            }
            String description = param.refKind()
                    .map(kind -> param.description() + " (a " + kind.name() + " ref such as " + kind.refPrefix() + "1)")
                    .orElse(param.description());
            property.put("description", description);
            if (param.required()) {
                required.add(param.name());
            }
        }
        schema.put("additionalProperties", false);
        return schema;
    }
}
