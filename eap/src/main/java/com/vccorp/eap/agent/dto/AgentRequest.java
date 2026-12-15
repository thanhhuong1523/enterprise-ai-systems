package com.vccorp.eap.agent.dto;

public record AgentRequest(
        String taskId,
        String userRequest,
        String input
) {
}
