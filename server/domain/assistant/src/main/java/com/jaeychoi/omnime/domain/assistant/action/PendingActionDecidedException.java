package com.jaeychoi.omnime.domain.assistant.action;

import java.util.UUID;

import com.jaeychoi.omnime.support.common.DomainException;

public class PendingActionDecidedException extends DomainException {
    public PendingActionDecidedException(UUID actionId, PendingAction.Status status) {
        super("pending action " + actionId + " is already " + status);
    }
}
