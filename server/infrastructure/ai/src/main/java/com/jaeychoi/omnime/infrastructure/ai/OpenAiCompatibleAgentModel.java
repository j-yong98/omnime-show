package com.jaeychoi.omnime.infrastructure.ai;

import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import org.springframework.http.HttpStatusCode;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import com.jaeychoi.omnime.domain.assistant.AgentMessage;
import com.jaeychoi.omnime.domain.assistant.AgentModel;
import com.jaeychoi.omnime.domain.assistant.AgentModelReply;
import com.jaeychoi.omnime.domain.assistant.AgentModelRequest;
import com.jaeychoi.omnime.domain.assistant.AgentUsage;
import com.jaeychoi.omnime.domain.assistant.tool.ToolCall;
import com.jaeychoi.omnime.domain.assistant.tool.ToolSpec;

import lombok.extern.slf4j.Slf4j;

@Slf4j
final class OpenAiCompatibleAgentModel implements AgentModel {
    private final RestClient client;
    private final ProviderSettings provider;
    private final String providerName;
    private final Function<String, List<String>> modelsFor;
    private final Function<String, Integer> maxOutputTokensFor;
    private final Function<String, Optional<String>> reasoningEffortFor;

    private final boolean dataCollectionDenied;

    private final boolean openAiDirect;

    private final ObjectMapper json;

    OpenAiCompatibleAgentModel(
            RestClient.Builder builder,
            ProviderSettings provider,
            String providerName,
            Function<String, List<String>> modelsFor,
            Function<String, Integer> maxOutputTokensFor,
            Function<String, Optional<String>> reasoningEffortFor,
            boolean dataCollectionDenied,
            ObjectMapper json) {
        this(
                builder,
                provider,
                providerName,
                modelsFor,
                maxOutputTokensFor,
                reasoningEffortFor,
                dataCollectionDenied,
                false,
                json);
    }

    static OpenAiCompatibleAgentModel openAiDirect(
            RestClient.Builder builder,
            ProviderSettings provider,
            Function<String, Integer> maxOutputTokensFor,
            ObjectMapper json) {
        return new OpenAiCompatibleAgentModel(
                builder,
                provider,
                "OpenAI",
                agent -> List.of(provider.model()),
                maxOutputTokensFor,
                agent -> Optional.of("none"),
                false,
                true,
                json);
    }

    private OpenAiCompatibleAgentModel(
            RestClient.Builder builder,
            ProviderSettings provider,
            String providerName,
            Function<String, List<String>> modelsFor,
            Function<String, Integer> maxOutputTokensFor,
            Function<String, Optional<String>> reasoningEffortFor,
            boolean dataCollectionDenied,
            boolean openAiDirect,
            ObjectMapper json) {
        this.client = builder.baseUrl(provider.baseUrl()).build();
        this.provider = provider;
        this.providerName = providerName;
        this.modelsFor = modelsFor;
        this.maxOutputTokensFor = maxOutputTokensFor;
        this.reasoningEffortFor = reasoningEffortFor;
        this.dataCollectionDenied = dataCollectionDenied;
        this.openAiDirect = openAiDirect;
        this.json = json;
    }

    @Override
    public AgentModelReply next(AgentModelRequest request) {
        if (!StringUtils.hasText(provider.apiKey())) {
            throw new IllegalStateException(providerName + " API key is not configured");
        }
        List<String> models = modelsFor.apply(request.agentKey());
        try {
            JsonNode response = client.post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + provider.apiKey())
                    .body(payload(request, models))
                    .retrieve()
                    .body(JsonNode.class);
            return replyOf(response, models);
        } catch (ResourceAccessException failure) {
            throw new RetryableAiException(providerName + " connection failed", failure);
        } catch (RestClientResponseException failure) {
            if (isRetryable(failure.getStatusCode())) {
                throw new RetryableAiException(
                        providerName + " temporarily unavailable: "
                                + failure.getStatusCode().value(),
                        null);
            }
            throw new IllegalStateException(providerName + " rejected the request: "
                    + failure.getStatusCode().value());
        }
    }

    Map<String, Object> payload(AgentModelRequest request, List<String> models) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (models.size() > 1) {
            body.put("models", models);
        } else {
            body.put("model", models.getFirst());
        }

        Optional<String> effort = reasoningEffortFor.apply(request.agentKey());
        if (effort.isPresent() && openAiDirect) {
            body.put("reasoning_effort", effort.get());
        } else if (effort.isPresent()) {
            body.put("reasoning", Map.of("effort", effort.get()));
        } else {
            body.put("temperature", 0);
        }
        body.put(openAiDirect ? "max_completion_tokens" : "max_tokens", maxOutputTokensFor.apply(request.agentKey()));
        if (dataCollectionDenied) {
            body.put("provider", Map.of("data_collection", "deny"));
        }
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(systemOf(request.systemPrompt(), models));
        int lastUser = -1;
        for (int i = 0; i < request.messages().size(); i++) {
            if (request.messages().get(i).role() == AgentMessage.Role.USER) {
                lastUser = i;
            }
        }
        for (int i = 0; i < request.messages().size(); i++) {
            messages.add(messageOf(request.messages().get(i), i == lastUser ? request.images() : List.of()));
        }
        body.put("messages", messages);
        if (!request.tools().isEmpty()) {
            body.put("tools", request.tools().stream().map(this::toolOf).toList());
            if (request.answerOnly()) {
                body.put("tool_choice", "none");
            }
        }
        return body;
    }

    private static Map<String, Object> systemOf(String prompt, List<String> models) {
        if (models.stream().noneMatch(model -> model.startsWith("anthropic/"))) {
            return Map.of("role", "system", "content", prompt);
        }
        return Map.of(
                "role",
                "system",
                "content",
                List.of(Map.of("type", "text", "text", prompt, "cache_control", Map.of("type", "ephemeral"))));
    }

    private Map<String, Object> messageOf(AgentMessage message, List<URI> images) {
        Map<String, Object> line = new LinkedHashMap<>();
        switch (message.role()) {
            case USER -> {
                line.put("role", "user");
                if (images.isEmpty()) {
                    line.put("content", message.text());
                } else {
                    List<Map<String, Object>> content = new ArrayList<>();
                    if (!message.text().isBlank()) {
                        content.add(Map.of("type", "text", "text", message.text()));
                    }
                    images.forEach(uri -> content.add(Map.of(
                            "type",
                            "image_url",
                            "image_url",
                            Map.of("url", uri.toString(), "detail", provider.imageDetailOrDefault()))));
                    line.put("content", content);
                }
            }
            case ASSISTANT -> {
                line.put("role", "assistant");
                line.put(
                        "content",
                        message.text().isEmpty() && !message.toolCalls().isEmpty() ? null : message.text());
                if (!message.toolCalls().isEmpty()) {
                    line.put(
                            "tool_calls",
                            message.toolCalls().stream().map(this::callOf).toList());
                }
            }
            case TOOL -> {
                line.put("role", "tool");
                line.put("tool_call_id", message.toolCallId().orElseThrow());
                line.put("content", message.text());
            }
        }
        return line;
    }

    private Map<String, Object> callOf(ToolCall call) {
        return Map.of(
                "id", call.id(),
                "type", "function",
                "function", Map.of("name", call.name(), "arguments", argumentsText(call.arguments())));
    }

    private Map<String, Object> toolOf(ToolSpec spec) {
        return Map.of(
                "type",
                "function",
                "function",
                Map.of("name", spec.name(), "description", spec.description(), "parameters", spec.inputSchema(json)));
    }

    AgentModelReply replyOf(JsonNode response, List<String> models) {
        if (response == null
                || !response.path("choices").isArray()
                || response.path("choices").isEmpty()) {
            throw new IllegalStateException(providerName + " returned no choices");
        }
        JsonNode message = response.path("choices").get(0).path("message");
        List<ToolCall> calls = new ArrayList<>();
        for (JsonNode call : message.path("tool_calls")) {
            calls.add(new ToolCall(
                    call.path("id").asText(),
                    call.path("function").path("name").asText(),
                    argumentsOf(call.path("function").path("arguments").asText(""))));
        }
        String model = response.hasNonNull("model") ? response.get("model").asText() : models.getFirst();
        return new AgentModelReply(message.path("content").asText(""), calls, model, usageOf(response.path("usage")));
    }

    private JsonNode argumentsOf(String text) {
        if (text.isBlank()) {
            return json.createObjectNode();
        }
        try {
            return json.readTree(text);
        } catch (JsonProcessingException unreadable) {
            return TextNode.valueOf(text);
        }
    }

    private String argumentsText(JsonNode arguments) {
        try {
            return arguments.isTextual() ? arguments.asText() : json.writeValueAsString(arguments);
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("tool arguments could not be written", failure);
        }
    }

    private static AgentUsage usageOf(JsonNode usage) {
        if (!usage.isObject()) {
            return AgentUsage.unreported();
        }
        JsonNode cost = usage.path("cost");
        return new AgentUsage(
                usage.path("prompt_tokens").asInt(0),
                usage.path("completion_tokens").asInt(0),
                usage.path("prompt_tokens_details").path("cached_tokens").asInt(0),
                cost.isNumber(),
                cost.isNumber() ? new BigDecimal(cost.asText()) : BigDecimal.ZERO);
    }

    private static boolean isRetryable(HttpStatusCode status) {
        int value = status.value();
        return value == 408 || value == 409 || value == 429 || value >= 500;
    }
}
