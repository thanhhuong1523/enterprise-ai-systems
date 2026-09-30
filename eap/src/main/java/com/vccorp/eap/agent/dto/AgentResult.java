package com.vccorp.eap.agent.dto;

public record AgentResult(
        String taskId,
        String agent,
        boolean accepted,
        String content,
        String nextAction,
        String error,
        String thought,
        boolean hasData
) {
    public AgentResult(String taskId, String agent, boolean accepted, String content, String nextAction, String error, String thought) {
        this(taskId, agent, accepted, content, nextAction, error, thought, true);
    }

    public AgentResult(String taskId, String agent, boolean accepted, String content, String nextAction, String error) {
        this(taskId, agent, accepted, content, nextAction, error, null, true);
    }

    public static AgentResult success(String taskId, String agent, String content, String thought) {
        return new AgentResult(taskId, agent, true, content, "PASS", null, thought, true);
    }

    public static AgentResult success(String taskId, String agent, String content, String nextAction, String thought) {
        return new AgentResult(taskId, agent, true, content, nextAction != null ? nextAction : "PASS", null, thought, true);
    }

    public static AgentResult failure(String taskId, String agent, String error) {
        return new AgentResult(taskId, agent, false, null, "RETRY_CURRENT", error, null, false);
    }

    public static AgentResult noDataFound(String taskId, String agent, String thought) {
        return new AgentResult(taskId, agent, false, "NO_DATA_FOUND: Không tìm thấy tài liệu hoặc thông tin phù hợp trong kho lưu trữ.", "RETRY_CURRENT", null, thought, false);
    }
}
