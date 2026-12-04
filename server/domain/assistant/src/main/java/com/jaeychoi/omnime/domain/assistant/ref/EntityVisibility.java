package com.jaeychoi.omnime.domain.assistant.ref;

import java.util.Map;
import java.util.UUID;

import com.jaeychoi.omnime.domain.assistant.AgentPrincipal;

public interface EntityVisibility {
    boolean visibleTo(AgentPrincipal principal, EntityKind kind, UUID entityId);

    static EntityVisibility byKind(Map<EntityKind, EntityVisibility> checks) {
        Map<EntityKind, EntityVisibility> copy = Map.copyOf(checks);
        return (principal, kind, entityId) -> {
            EntityVisibility check = copy.get(kind);
            return check != null && check.visibleTo(principal, kind, entityId);
        };
    }
}
