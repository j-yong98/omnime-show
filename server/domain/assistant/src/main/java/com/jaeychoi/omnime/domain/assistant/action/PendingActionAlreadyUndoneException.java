package com.jaeychoi.omnime.domain.assistant.action;

import java.util.UUID;

import com.jaeychoi.omnime.support.common.DomainException;

public class PendingActionAlreadyUndoneException extends DomainException {
    public PendingActionAlreadyUndoneException(UUID actionId) {
        super("pending action " + actionId + " was already undone");
    }
}
