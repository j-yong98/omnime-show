package com.jaeychoi.omnime.domain.interpretation.job;

public enum InterpretationEventType {
    INTERPRETATION_COMPLETED("interpretation.completed"),

    PROPOSAL_CREATED("proposal.created"),

    SCHEDULE_CONFIRMED("schedule.confirmed"),

    AGENT_PROGRESS("agent.progress");

    private final String wireName;

    InterpretationEventType(String wireName) {
        this.wireName = wireName;
    }

    public String wireName() {
        return wireName;
    }

    public static InterpretationEventType ofWireName(String wireName) {
        for (InterpretationEventType type : values()) {
            if (type.wireName.equals(wireName)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown interpretation event type: " + wireName);
    }
}
