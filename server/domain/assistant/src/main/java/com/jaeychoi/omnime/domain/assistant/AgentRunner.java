package com.jaeychoi.omnime.domain.assistant;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.jaeychoi.omnime.domain.assistant.tool.RunTrail;
import com.jaeychoi.omnime.domain.assistant.tool.ToolCall;
import com.jaeychoi.omnime.domain.assistant.tool.ToolContext;
import com.jaeychoi.omnime.domain.assistant.tool.ToolGate;
import com.jaeychoi.omnime.domain.assistant.tool.ToolResult;
import com.jaeychoi.omnime.domain.assistant.tool.ToolSpec;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public final class AgentRunner {
    static final String WRAP_UP = "Wrap-up prompt";

    private final AgentModel model;
    private final ToolGate gate;
    private final AgentPrompts prompts;
    private final AgentProgress progress;
    private final AnswerCheck check;
    private final Clock clock;

    public AgentRunner(AgentModel model, ToolGate gate, AgentPrompts prompts, AgentProgress progress) {
        this(model, gate, prompts, progress, AnswerCheck.NONE, Clock.systemUTC());
    }

    public AgentRunner(
            AgentModel model, ToolGate gate, AgentPrompts prompts, AgentProgress progress, AnswerCheck check) {
        this(model, gate, prompts, progress, check, Clock.systemUTC());
    }

    public AgentRunner(AgentModel model, ToolGate gate, AgentPrompts prompts, AgentProgress progress, Clock clock) {
        this(model, gate, prompts, progress, AnswerCheck.NONE, clock);
    }

    public AgentOutcome run(
            AgentDefinition definition, ToolContext given, List<AgentMessage> history, String userText) {
        ToolContext context =
                given.until(clock.instant().plus(definition.limits().maxDuration()));
        List<ToolSpec> tools = gate.specsFor(definition);
        String systemPrompt = prompts.textOf(definition.promptKey(), context);
        AgentLimits limits = definition.limits();

        List<AgentMessage> messages = new ArrayList<>(history);
        List<AgentMessage> added = new ArrayList<>();
        append(messages, added, AgentMessage.user(userText));
        int toolCalls = 0;
        Instant deadline = context.deadline().orElseThrow();
        int madeBefore = context.trail().all().size();
        boolean checked = false;

        int steps = limits.maxSteps() + 1;
        boolean wrapUpSaid = false;
        for (int step = 0; step < steps; step++) {
            if (!clock.instant().isBefore(deadline)) {
                return new AgentOutcome(Optional.empty(), added, AgentOutcome.Ending.TIME_LIMIT, toolCalls);
            }
            boolean answerOnly = step >= limits.maxSteps() || toolCalls >= limits.maxToolCalls();
            if (answerOnly && !wrapUpSaid && definition.answersInWords()) {
                wrapUpSaid = true;
                messages.add(AgentMessage.user(WRAP_UP));
            }
            AgentModelReply reply = model.next(new AgentModelRequest(
                    definition.key(),
                    systemPrompt,
                    messages,
                    tools,
                    context.principal(),
                    context.images(),
                    answerOnly));
            if (!reply.hasToolCalls()) {
                if (!checked) {
                    checked = true;
                    List<RunTrail.Produced> made = context.trail().all();
                    Optional<String> correction =
                            check.correctionOf(reply.text(), made.subList(madeBefore, made.size()));
                    if (correction.isPresent()) {
                        messages.add(AgentMessage.assistant(reply.text(), List.of()));
                        messages.add(AgentMessage.user(correction.get()));

                        steps = Math.max(steps, step + 2);
                        continue;
                    }
                }
                append(messages, added, AgentMessage.assistant(reply.text(), List.of()));
                Optional<String> answer =
                        definition.answersInWords() && !reply.text().isBlank()
                                ? Optional.of(reply.text())
                                : Optional.empty();
                return new AgentOutcome(answer, added, AgentOutcome.Ending.ANSWERED, toolCalls);
            }
            if (answerOnly) {
                break;
            }

            int room = Math.min(limits.maxToolCallsPerStep(), limits.maxToolCalls() - toolCalls);
            List<ToolCall> taken = reply.toolCalls().stream().limit(room).toList();
            append(messages, added, AgentMessage.assistant(reply.text(), taken));
            for (ToolCall call : taken) {
                gate.progressLabelOf(call.name()).ifPresent(label -> progress.toolStarted(context, label));
                ToolResult result = gate.call(definition, context, call);
                append(messages, added, AgentMessage.toolResult(call.id(), result.content()));
                toolCalls++;
            }
        }
        return new AgentOutcome(
                Optional.empty(),
                added,
                toolCalls >= limits.maxToolCalls() ? AgentOutcome.Ending.TOOL_LIMIT : AgentOutcome.Ending.STEP_LIMIT,
                toolCalls);
    }

    private static void append(List<AgentMessage> messages, List<AgentMessage> added, AgentMessage message) {
        messages.add(message);
        added.add(message);
    }
}
