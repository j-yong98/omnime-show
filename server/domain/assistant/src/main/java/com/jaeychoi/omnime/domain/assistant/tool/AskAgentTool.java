package com.jaeychoi.omnime.domain.assistant.tool;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jaeychoi.omnime.domain.assistant.AgentDefinition;
import com.jaeychoi.omnime.domain.assistant.AgentMessage;
import com.jaeychoi.omnime.domain.assistant.AgentOutcome;
import com.jaeychoi.omnime.domain.assistant.AgentRunner;
import com.jaeychoi.omnime.domain.assistant.ref.ConversationRefs;

public final class AskAgentTool implements AgentTool {
    private final AgentDefinition delegate;
    private final ToolSpec spec;
    private final Supplier<AgentRunner> runner;
    private final ConversationRefs refs;

    private static final ObjectMapper JSON = new ObjectMapper();

    public AskAgentTool(
            AgentDefinition delegate,
            String description,
            String progressLabel,
            Supplier<AgentRunner> runner,
            ConversationRefs refs) {
        this.delegate = delegate;
        this.refs = refs;
        this.spec = new ToolSpec(
                "ask_" + delegate.key(),
                description,
                List.of(ToolParam.text("task", "Delegated-task param prompt")),
                progressLabel);
        this.runner = runner;
    }

    @Override
    public ToolSpec spec() {
        return spec;
    }

    @Override
    public ToolOutput execute(ToolInput input, ToolContext context) {
        if (context.depth() > 0) {
            throw ToolRejectedException.invalidInput("a delegated agent cannot delegate again");
        }
        int madeBefore = context.trail().all().size();
        AgentOutcome outcome =
                runner.get().run(delegate, context.delegatedTo(delegate.key()), List.of(), input.requireText("task"));
        Map<String, Object> notes = new LinkedHashMap<>();
        String summary = outcome.answer().orElse("");

        notes.put("summary", context.tainted() ? ToolOutput.userText(summary) : summary);
        notes.put("finished", outcome.ending() == AgentOutcome.Ending.ANSWERED);
        List<RunTrail.Produced> all = context.trail().all();
        List<ToolEntity> made = madeIn(context, new LinkedHashSet<>(all.subList(madeBefore, all.size())), outcome);
        ToolOutput output = new ToolOutput(made, notes);
        return context.tainted() ? output.withOthersText() : output;
    }

    private List<ToolEntity> madeIn(ToolContext context, LinkedHashSet<RunTrail.Produced> made, AgentOutcome outcome) {
        List<ToolEntity> entities = new ArrayList<>();
        for (RunTrail.Produced item : made) {
            String ref =
                    refs.register(context.conversationId(), context.principal().userId(), item.kind(), item.id());
            Map<String, Object> fields = new LinkedHashMap<>();
            itemWithRef(outcome.added(), ref)
                    .ifPresent(found -> found.properties().forEach(field -> {
                        JsonNode value = field.getValue();
                        if (field.getKey().equals("ref") || !value.isValueNode() || value.isNull()) {
                            return;
                        }
                        fields.put(
                                field.getKey(),
                                value.isBoolean()
                                        ? value.asBoolean()
                                        : value.isNumber() ? value.numberValue() : value.asText());
                    }));
            entities.add(new ToolEntity(item.kind(), item.id(), fields));
        }
        return entities;
    }

    private static Optional<JsonNode> itemWithRef(List<AgentMessage> messages, String ref) {
        for (AgentMessage message : messages.reversed()) {
            if (message.role() != AgentMessage.Role.TOOL) {
                continue;
            }
            JsonNode body;
            try {
                body = JSON.readTree(message.text());
            } catch (JsonProcessingException notJson) {
                continue;
            }
            for (JsonNode item : body.path("items")) {
                if (ref.equals(item.path("ref").asText())) {
                    return Optional.of(item);
                }
            }
        }
        return Optional.empty();
    }
}
