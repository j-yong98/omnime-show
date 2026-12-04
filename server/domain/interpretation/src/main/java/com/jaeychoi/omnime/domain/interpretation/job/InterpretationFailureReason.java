package com.jaeychoi.omnime.domain.interpretation.job;

public enum InterpretationFailureReason {
    NOT_SCHEDULE_TALK,

    TIME_UNRESOLVED,

    NOTHING_TO_CHANGE,

    NO_TODO_CATEGORY,

    STEPS_FULL,

    TEAM_UNAVAILABLE,

    PROVIDER_FAILED,

    TIMED_OUT
}
