package com.jaeychoi.omnime.domain.assistant.action;

import java.time.Instant;
import java.util.UUID;

import com.jaeychoi.omnime.support.common.DomainException;

public class PendingActionUndoExpiredException extends DomainException {
    public PendingActionUndoExpiredException(UUID actionId, Instant undoableUntil) {
        super("pending action " + actionId + " could be undone until " + undoableUntil);
    }
}
