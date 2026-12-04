package com.jaeychoi.omnime.domain.assistant.tool;

import java.util.Objects;
import java.util.Optional;

public record ToolItem(int position, Optional<ToolInput> input, String problem) {
    public ToolItem {
        Objects.requireNonNull(input, "input");
        problem = problem == null ? "" : problem;
        if (input.isPresent() == !problem.isEmpty()) {
            throw new IllegalArgumentException("an item is either valid or has a problem");
        }
    }

    static ToolItem valid(int position, ToolInput input) {
        return new ToolItem(position, Optional.of(input), "");
    }

    static ToolItem invalid(int position, String problem) {
        return new ToolItem(position, Optional.empty(), problem);
    }
}
