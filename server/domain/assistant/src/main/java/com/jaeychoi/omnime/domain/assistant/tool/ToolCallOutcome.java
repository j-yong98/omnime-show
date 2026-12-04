package com.jaeychoi.omnime.domain.assistant.tool;

public enum ToolCallOutcome {
    OK(""),

    UNKNOWN_TOOL("UNKNOWN_TOOL"),

    NOT_ALLOWED("UNKNOWN_TOOL"),
    INVALID_INPUT("INVALID_INPUT"),

    NOT_FOUND("NOT_FOUND");

    private final String modelError;

    ToolCallOutcome(String modelError) {
        this.modelError = modelError;
    }

    public String modelError() {
        return modelError;
    }
}
