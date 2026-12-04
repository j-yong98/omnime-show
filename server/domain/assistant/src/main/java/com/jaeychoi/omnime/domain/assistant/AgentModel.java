package com.jaeychoi.omnime.domain.assistant;

public interface AgentModel {
    AgentModelReply next(AgentModelRequest request);
}
