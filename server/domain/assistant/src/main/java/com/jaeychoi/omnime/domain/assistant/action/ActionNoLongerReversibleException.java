package com.jaeychoi.omnime.domain.assistant.action;

import com.jaeychoi.omnime.support.common.DomainException;

public class ActionNoLongerReversibleException extends DomainException {
    public ActionNoLongerReversibleException(String why) {
        super("the action can no longer be undone: " + why);
    }
}
