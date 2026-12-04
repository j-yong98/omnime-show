package com.jaeychoi.omnime.domain.assistant.tool;

import com.jaeychoi.omnime.support.common.DomainException;

public final class ToolRejectedException extends DomainException {
    private final ToolCallOutcome outcome;
    private final String detail;

    private ToolRejectedException(ToolCallOutcome outcome, String detail) {
        super("tool call rejected: " + outcome);
        this.outcome = outcome;
        this.detail = detail;
    }

    public static ToolRejectedException notFound() {
        return new ToolRejectedException(ToolCallOutcome.NOT_FOUND, "");
    }

    public static ToolRejectedException invalidInput(String detail) {
        return new ToolRejectedException(ToolCallOutcome.INVALID_INPUT, detail);
    }

    public ToolCallOutcome outcome() {
        return outcome;
    }

    public String detail() {
        return detail;
    }
}
