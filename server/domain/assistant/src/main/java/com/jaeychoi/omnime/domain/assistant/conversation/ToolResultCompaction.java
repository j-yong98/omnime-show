package com.jaeychoi.omnime.domain.assistant.conversation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jaeychoi.omnime.domain.assistant.AgentMessage;
import com.jaeychoi.omnime.domain.assistant.tool.ToolOutput;

public final class ToolResultCompaction {
    private static final int MIN_CHARS = 80;

    private static final int NOTE_CHARS = 80;

    private static final int LABEL_CHARS = 30;

    private static final int ITEM_CHARS = 80;

    private static final List<String> LABELS = List.of(
            "title", "name", "text", "start", "date", "type", "status", "applied", "waiting_because", "waiting_for");

    private static final String SHORTENED = "(shortened) ";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final int maxChars;

    public ToolResultCompaction(int maxChars) {
        if (maxChars < MIN_CHARS) {
            throw new IllegalArgumentException("tool result chars must be at least " + MIN_CHARS);
        }
        this.maxChars = maxChars;
    }

    public List<AgentMessage> compact(List<AgentMessage> messages) {
        Map<String, String> toolNames = new HashMap<>();
        List<AgentMessage> compacted = new ArrayList<>(messages.size());
        for (AgentMessage message : messages) {
            message.toolCalls().forEach(call -> toolNames.put(call.id(), call.name()));
            if (message.role() != AgentMessage.Role.TOOL) {
                compacted.add(message);
                continue;
            }
            String toolCallId = message.toolCallId().orElse("");
            String name = toolNames.getOrDefault(toolCallId, "tool");
            compacted.add(new AgentMessage(
                    AgentMessage.Role.TOOL, compact(name, message.text()), List.of(), message.toolCallId()));
        }
        return List.copyOf(compacted);
    }

    static final String REMOVED = "Removed-text marker";

    String compact(String toolName, String original) {
        String content = withoutOthersText(original);
        if (content.length() <= maxChars) {
            return content;
        }
        JsonNode body = parsed(content).orElse(null);
        if (body == null || !body.isObject()) {
            return clip(SHORTENED + toolName + ": " + content, maxChars);
        }
        StringBuilder head = new StringBuilder(SHORTENED).append(toolName);
        body.properties().forEach(field -> {
            if (!field.getKey().equals("items") && !field.getKey().equals("truncated")) {
                head.append(' ').append(field.getKey()).append('=').append(clip(scalar(field.getValue()), NOTE_CHARS));
            }
        });
        JsonNode items = body.path("items");
        boolean truncated = body.path("truncated").asBoolean(false);
        if (!items.isArray() || items.isEmpty()) {
            return clip(head + (truncated ? " (… more)" : ""), maxChars);
        }
        StringBuilder text = new StringBuilder(head).append(':');
        int total = items.size();
        int shown = 0;
        for (JsonNode item : items) {
            String part = (shown == 0 ? " " : "; ") + clip(itemOf(item), ITEM_CHARS);

            boolean more = shown + 1 < total || truncated;
            int marker = more ? moreOf(total, truncated).length() : 0;
            if (text.length() + part.length() + marker > maxChars) {
                break;
            }
            text.append(part);
            shown++;
        }
        int left = total - shown;
        if (left > 0 || truncated) {
            text.append(moreOf(left, truncated));
        }
        return clip(text.toString(), maxChars);
    }

    private static String itemOf(JsonNode item) {
        StringBuilder text = new StringBuilder(item.path("ref").asText("?"));
        for (String label : LABELS) {
            JsonNode value = item.get(label);
            if (value == null || value.isNull()) {
                continue;
            }
            if (value.isBoolean()) {
                if (value.asBoolean()) {
                    text.append(' ').append(label);
                }
                continue;
            }
            String shown = clip(scalar(value), LABEL_CHARS);
            if (!shown.isBlank()) {
                text.append(' ').append(label.equals("title") || label.equals("name") ? '"' + shown + '"' : shown);
            }
        }
        return text.toString();
    }

    private static String moreOf(int left, boolean truncated) {
        if (left <= 0) {
            return " (… more)";
        }
        return " (… " + left + (truncated ? "+" : "") + " more)";
    }

    private static String scalar(JsonNode value) {
        if (value.isValueNode()) {
            return value.asText();
        }
        return value.toString();
    }

    private static String clip(String text, int limit) {
        String single = text.replace('\n', ' ');
        if (single.length() <= limit) {
            return single;
        }
        return single.substring(0, limit - 1) + "…";
    }

    private static String withoutOthersText(String content) {
        if (!content.contains(ToolOutput.USER_TEXT)) {
            return content;
        }
        JsonNode body = parsed(content).orElse(null);
        if (body == null || !scrub(body)) {
            return content;
        }
        try {
            return JSON.writeValueAsString(body);
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("could not rewrite a tool result", failure);
        }
    }

    private static boolean scrub(JsonNode node) {
        boolean changed = false;
        if (node instanceof ObjectNode object) {
            if (object.has(ToolOutput.USER_TEXT)) {
                object.put(ToolOutput.USER_TEXT, REMOVED);
                changed = true;
            }
            for (JsonNode child : object) {
                changed |= scrub(child);
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                changed |= scrub(child);
            }
        }
        return changed;
    }

    private static Optional<JsonNode> parsed(String content) {
        try {
            return Optional.ofNullable(JSON.readTree(content));
        } catch (JsonProcessingException notJson) {
            return Optional.empty();
        }
    }
}
