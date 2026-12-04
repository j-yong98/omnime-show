package com.jaeychoi.omnime.domain.assistant.action;

import java.util.UUID;

import com.jaeychoi.omnime.support.common.DomainException;

public class PendingActionNotUndoableException extends DomainException {
    public PendingActionNotUndoableException(UUID actionId) {
        super("pending action " + actionId + " cannot be undone");
    }
}
