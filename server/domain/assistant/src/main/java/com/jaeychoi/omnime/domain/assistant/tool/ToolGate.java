package com.jaeychoi.omnime.domain.assistant.tool;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jaeychoi.omnime.domain.assistant.AgentDefinition;
import com.jaeychoi.omnime.domain.assistant.ref.ConversationRefs;
import com.jaeychoi.omnime.domain.assistant.ref.EntityKind;
import com.jaeychoi.omnime.domain.assistant.ref.EntityVisibility;
import com.jaeychoi.omnime.domain.assistant.ref.RefAlias;

public final class ToolGate {
    static final String CONFIDENCE = "confidence";

    static final String MASKED = "(id)";

    public static final String PROPOSAL_LIMIT_REACHED = "PROPOSAL_LIMIT_REACHED";

    private static final Pattern UUID_LIKE =
            Pattern.compile("UUID-like id pattern");

    private final Map<String, AgentTool> tools;
    private final ConversationRefs refs;
    private final EntityVisibility visibility;
    private final ToolCallLog log;
    private final ObjectMapper json;
    private final int maxProposals;
    private final List<RefAlias> aliases;

    public ToolGate(
            List<AgentTool> tools,
            ConversationRefs refs,
            EntityVisibility visibility,
            ToolCallLog log,
            ObjectMapper json) {
        this(tools, refs, visibility, log, json, Integer.MAX_VALUE);
    }

    public ToolGate(
            List<AgentTool> tools,
            ConversationRefs refs,
            EntityVisibility visibility,
            ToolCallLog log,
            ObjectMapper json,
            int maxProposals) {
        this(tools, refs, visibility, log, json, maxProposals, List.of());
    }

    public ToolGate(
            List<AgentTool> tools,
            ConversationRefs refs,
            EntityVisibility visibility,
            ToolCallLog log,
            ObjectMapper json,
            int maxProposals,
            List<RefAlias> aliases) {
        if (maxProposals < 1) {
            throw new IllegalArgumentException("maxProposals must be positive");
        }
        this.maxProposals = maxProposals;
        this.aliases = List.copyOf(aliases);
        this.tools = tools.stream()
                .collect(Collectors.toUnmodifiableMap(tool -> tool.spec().name(), Function.identity()));
        this.refs = refs;
        this.visibility = visibility;
        this.log = log;
        this.json = json;
    }

    public List<ToolSpec> specsFor(AgentDefinition definition) {
        return definition.toolNames().stream()
                .sorted()
                .map(name -> Optional.ofNullable(tools.get(name))
                        .orElseThrow(() -> new IllegalStateException(
                                "agent " + definition.key() + " lists an unregistered tool: " + name))
                        .spec())
                .toList();
    }

    public Optional<String> progressLabelOf(String toolName) {
        return Optional.ofNullable(tools.get(toolName)).map(tool -> tool.spec().progressLabel());
    }

    public Optional<String> introduce(ToolContext context, EntityKind kind, UUID id) {
        if (!visibility.visibleTo(context.principal(), kind, id)) {
            return Optional.empty();
        }
        return Optional.of(
                refs.register(context.conversationId(), context.principal().userId(), kind, id));
    }

    public ToolResult call(AgentDefinition definition, ToolContext context, ToolCall call) {
        AgentTool tool = tools.get(call.name());
        if (tool == null) {
            return rejected(context, call, ToolCallOutcome.UNKNOWN_TOOL, "");
        }
        if (!definition.allows(call.name())) {
            return rejected(context, call, ToolCallOutcome.NOT_ALLOWED, "");
        }
        boolean proposes = tool.proposes() || (tool.cardWhenTainted() && context.tainted());
        if (proposes && context.trail().all().size() >= maxProposals) {
            return delivered(definition, context, call, ToolOutput.note("not_proposed", PROPOSAL_LIMIT_REACHED));
        }
        try {
            ToolInput input = inputOf(
                    tool,
                    call.arguments(),
                    context,
                    maxProposals - context.trail().all().size());
            ToolOutput output = tool.execute(input, context);
            if (tool.surfacesOthersText() || output.othersText()) {
                context.taint().mark();
            }
            return delivered(definition, context, call, output);
        } catch (ToolRejectedException rejection) {
            return rejected(context, call, rejection.outcome(), rejection.detail());
        }
    }

    private ToolInput inputOf(AgentTool tool, JsonNode arguments, ToolContext context, int proposalsLeft) {
        if (!arguments.isObject()) {
            throw ToolRejectedException.invalidInput("arguments must be an object");
        }
        ToolSpec spec = tool.spec();
        ObjectNode object = (ObjectNode) arguments;
        Map<String, ToolParam> params =
                spec.params().stream().collect(Collectors.toMap(ToolParam::name, Function.identity()));
        if (tool.proposes() && !params.containsKey(CONFIDENCE) && object.has(CONFIDENCE)) {
            object = object.deepCopy();
            object.remove(CONFIDENCE);
        }
        for (String name : (Iterable<String>) object::fieldNames) {
            if (!params.containsKey(name)) {
                throw ToolRejectedException.invalidInput("unknown field: " + name);
            }
        }
        Map<String, UUID> resolved = new HashMap<>();
        Map<String, List<ToolItem>> items = new HashMap<>();
        for (ToolParam param : spec.params()) {
            JsonNode value = object.get(param.name());
            if (value == null || value.isNull()) {
                if (param.required()) {
                    throw ToolRejectedException.invalidInput("missing field: " + param.name());
                }
                continue;
            }
            checkShape(param, value);
            if (param.type() == ToolParamType.OBJECT_LIST) {
                items.put(param.name(), itemsOf(param, (ArrayNode) value));
                continue;
            }
            if (param.type() != ToolParamType.REF) {
                continue;
            }
            try {
                resolved.put(param.name(), resolveRef(param, value.asText(), context));
            } catch (ToolRejectedException unknown) {
                if (!param.narrowsOnly()) {
                    throw unknown;
                }

                object = object.deepCopy();
                object.remove(param.name());
            }
        }
        return new ToolInput(object, resolved, items, proposalsLeft);
    }

    private static List<ToolItem> itemsOf(ToolParam list, ArrayNode values) {
        Map<String, ToolParam> fields =
                list.fields().stream().collect(Collectors.toMap(ToolParam::name, Function.identity()));
        List<ToolItem> items = new ArrayList<>();
        int position = 0;
        for (JsonNode value : values) {
            position++;
            ObjectNode item = (ObjectNode) value;
            try {
                for (String name : (Iterable<String>) item::fieldNames) {
                    if (!fields.containsKey(name)) {
                        throw ToolRejectedException.invalidInput("unknown field: " + name);
                    }
                }
                for (ToolParam field : list.fields()) {
                    JsonNode fieldValue = item.get(field.name());
                    if (fieldValue == null || fieldValue.isNull()) {
                        if (field.required()) {
                            throw ToolRejectedException.invalidInput("missing field: " + field.name());
                        }
                        continue;
                    }
                    checkShape(field, fieldValue);
                }
                items.add(ToolItem.valid(position, new ToolInput(item, Map.of())));
            } catch (ToolRejectedException wrong) {
                items.add(ToolItem.invalid(position, wrong.detail()));
            }
        }
        return List.copyOf(items);
    }

    private static void checkShape(ToolParam param, JsonNode value) {
        boolean fits =
                switch (param.type()) {
                    case TEXT, REF -> value.isTextual();
                    case INTEGER -> value.isIntegralNumber();
                    case BOOLEAN -> value.isBoolean();
                    case TEXT_LIST -> value.isArray() && allTextual((ArrayNode) value);
                    case OBJECT_LIST -> value.isArray() && allObjects((ArrayNode) value);
                };
        if (!fits) {
            throw ToolRejectedException.invalidInput("wrong type: " + param.name());
        }

        if (param.type() != ToolParamType.OBJECT_LIST && containsUuid(value)) {
            throw ToolRejectedException.invalidInput("ids are not accepted, use a ref: " + param.name());
        }
    }

    private UUID resolveRef(ToolParam param, String ref, ToolContext context) {
        var kind = param.refKind().orElseThrow();
        UUID id = refs.resolve(context.conversationId(), context.principal().userId(), kind, ref)
                .or(() -> aliased(kind, ref, context))
                .orElseThrow(ToolRejectedException::notFound);
        if (!visibility.visibleTo(context.principal(), kind, id)) {
            throw ToolRejectedException.notFound();
        }
        return id;
    }

    private Optional<UUID> aliased(EntityKind kind, String ref, ToolContext context) {
        for (RefAlias alias : aliases) {
            if (!alias.to().equals(kind)) {
                continue;
            }
            Optional<UUID> found = refs.resolve(
                            context.conversationId(), context.principal().userId(), alias.from(), ref)
                    .filter(id -> visibility.visibleTo(context.principal(), alias.from(), id))
                    .flatMap(id -> alias.lookup().of(context.principal(), id));
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    private ToolResult delivered(AgentDefinition definition, ToolContext context, ToolCall call, ToolOutput output) {
        ObjectNode body = json.createObjectNode();
        output.notes().forEach((key, value) -> body.set(key, safeValue(call.name(), value)));
        ArrayNode items = body.putArray("items");
        int limit = definition.limits().toolResultChars();
        int returned = 0;
        int dropped = 0;
        boolean truncated = false;
        for (ToolEntity entity : output.entities()) {
            if (!visibility.visibleTo(context.principal(), entity.kind(), entity.id())) {
                dropped++;
                continue;
            }
            ObjectNode item = json.createObjectNode();
            item.put("kind", entity.kind().name());
            item.put(
                    "ref",
                    refs.register(context.conversationId(), context.principal().userId(), entity.kind(), entity.id()));
            entity.fields().forEach((key, value) -> item.set(key, safeValue(call.name(), value)));
            if (write(body).length() + write(item).length() + 1 > limit) {
                truncated = true;
                break;
            }
            items.add(item);
            returned++;
        }
        if (truncated) {
            body.put("truncated", true);
        }
        log.record(new ToolCallLog.Entry(
                context.principal(), context.agentKey(), call.name(), ToolCallOutcome.OK, returned, dropped));
        return new ToolResult(write(body), ToolCallOutcome.OK);
    }

    private JsonNode safeValue(String toolName, Object value) {
        return masked(json.valueToTree(value));
    }

    private JsonNode masked(JsonNode node) {
        if (node.isTextual()) {
            String text = node.asText();
            return UUID_LIKE.matcher(text).find()
                    ? json.getNodeFactory().textNode(UUID_LIKE.matcher(text).replaceAll(MASKED))
                    : node;
        }
        if (node.isArray()) {
            ArrayNode copy = json.createArrayNode();
            node.forEach(child -> copy.add(masked(child)));
            return copy;
        }
        if (node.isObject()) {
            ObjectNode copy = json.createObjectNode();
            node.properties().forEach(field -> copy.set(field.getKey(), masked(field.getValue())));
            return copy;
        }
        return node;
    }

    private ToolResult rejected(ToolContext context, ToolCall call, ToolCallOutcome outcome, String detail) {
        ObjectNode body = json.createObjectNode().put("error", outcome.modelError());
        if (!detail.isBlank()) {
            body.put("detail", detail);
        }
        log.record(new ToolCallLog.Entry(context.principal(), context.agentKey(), call.name(), outcome, 0, 0));
        return new ToolResult(write(body), outcome);
    }

    private static boolean allObjects(ArrayNode array) {
        for (JsonNode item : array) {
            if (!item.isObject()) {
                return false;
            }
        }
        return true;
    }

    private static boolean allTextual(ArrayNode array) {
        for (JsonNode item : array) {
            if (!item.isTextual()) {
                return false;
            }
        }
        return true;
    }

    private static boolean containsUuid(JsonNode node) {
        if (node.isTextual()) {
            return UUID_LIKE.matcher(node.asText()).find();
        }
        for (JsonNode child : node) {
            if (containsUuid(child)) {
                return true;
            }
        }
        return false;
    }

    private String write(JsonNode node) {
        try {
            return json.writeValueAsString(node);
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("could not write a tool result", failure);
        }
    }
}
