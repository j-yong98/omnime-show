package com.jaeychoi.omnime.domain.assistant.action;

import java.util.UUID;

import com.jaeychoi.omnime.support.common.DomainException;

public class PendingActionNotFoundException extends DomainException {
    public PendingActionNotFoundException(UUID actionId) {
        super("pending action " + actionId + " not found");
    }
}
