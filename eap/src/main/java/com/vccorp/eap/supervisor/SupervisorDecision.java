package com.vccorp.eap.supervisor;

public record SupervisorDecision(
        DecisionAction action,
        String nextAgent,
        String reason,
        String thought
) {
    public SupervisorDecision(DecisionAction action, String nextAgent, String reason) {
        this(action, nextAgent, reason, null);
    }
}
