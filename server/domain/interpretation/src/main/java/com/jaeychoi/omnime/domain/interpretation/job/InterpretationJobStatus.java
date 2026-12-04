package com.jaeychoi.omnime.domain.interpretation.job;

public enum InterpretationJobStatus {
    PENDING,

    RUNNING,

    DONE,

    NO_SCHEDULE,

    FAILED,

    HELD,

    WAITING;

    public boolean terminal() {
        return this == DONE || this == NO_SCHEDULE || this == FAILED;
    }

    public boolean awaitingWorker() {
        return this == PENDING || this == RUNNING;
    }
}
