package com.vccorp.eap.supervisor;

import java.util.function.Function;

/**
 * Định nghĩa cấu trúc từng bước trong chuỗi nghiệp vụ đa tác tử và phân giải ngữ cảnh đầu vào tương ứng.
 */
public enum WorkflowStep {

    PLANNER("planner", "planner.md", ctx -> {
        StringBuilder sb = new StringBuilder();
        sb.append("Yêu cầu nghiên cứu ban đầu từ người dùng:\n").append(ctx.getUserRequest());
        if (ctx.getLastFeedback() != null && !ctx.getLastFeedback().isBlank()) {
            sb.append("\n\n[CHỈ ĐẠO SỬA ĐỔI TỪ GIÁM SÁT VIÊN / SUPERVISOR]:\n").append(ctx.getLastFeedback());
        }
        if (ctx.hasArtifact("retriever.md")) {
            sb.append("\n\n--- DỮ LIỆU THỰC TẾ TRONG KHO TRI THỨC ĐÃ TRA CỨU ĐƯỢC (HÃY BÁM VÀO ĐÂY ĐỂ ĐIỀU CHỈNH ĐỀ CƯƠNG CHO PHÙ HỢP) ---\n")
              .append(ctx.getArtifact("retriever.md"));
        }
        return sb.toString();
    }),

    RETRIEVER("retriever", "retriever.md", ctx -> {
        StringBuilder sb = new StringBuilder();
        sb.append("Đề cương nghiên cứu đã được phê duyệt:\n").append(ctx.getArtifact("planner.md"));
        if (ctx.getLastFeedback() != null && !ctx.getLastFeedback().isBlank()) {
            sb.append("\n\n[CHỈ ĐẠO TRA CỨU BỔ SUNG TỪ GIÁM SÁT VIÊN]:\n").append(ctx.getLastFeedback());
        }
        return sb.toString();
    }),

    WRITER("writer", "writer.md", ctx -> {
        StringBuilder sb = new StringBuilder();
        sb.append("Đề cương nghiên cứu:\n").append(ctx.getArtifact("planner.md"));
        sb.append("\n\n--- DỮ LIỆU TRA CỨU & TRÍCH DẪN NỘI BỘ ---\n").append(ctx.getArtifact("retriever.md"));
        if (ctx.hasArtifact("critic.md")) {
            sb.append("\n\n--- Ý KIẾN PHẢN BIỆN TRƯỚC ĐÓ CẦN HIỆU CHỈNH ---\n").append(ctx.getArtifact("critic.md"));
        }
        if (ctx.getLastFeedback() != null && !ctx.getLastFeedback().isBlank()) {
            sb.append("\n\n[CHỈ ĐẠO SOẠN THẢO TỪ GIÁM SÁT VIÊN]:\n").append(ctx.getLastFeedback());
        }
        return sb.toString();
    }),

    CRITIC("critic", "critic.md", ctx -> {
        StringBuilder sb = new StringBuilder();
        sb.append("Yêu cầu gốc của người dùng:\n").append(ctx.getUserRequest());
        sb.append("\n\n--- 1. ĐỀ CƯƠNG BẮT BUỘC (planner.md) ---\n").append(ctx.getArtifact("planner.md"));
        sb.append("\n\n--- 2. NGUỒN DỮ LIỆU ĐỐI CHỨNG GROUND TRUTH (retriever.md) ---\n").append(ctx.getArtifact("retriever.md"));
        sb.append("\n\n--- 3. BẢN THẢO BÁO CÁO CỦA WRITER CẦN THẨM ĐỊNH (writer.md) ---\n").append(ctx.getArtifact("writer.md"));
        return sb.toString();
    });

    private final String agentKey;
    private final String artifactName;
    private final Function<TaskExecutionContext, String> inputResolver;

    WorkflowStep(String agentKey, String artifactName, Function<TaskExecutionContext, String> inputResolver) {
        this.agentKey = agentKey;
        this.artifactName = artifactName;
        this.inputResolver = inputResolver;
    }

    public String getAgentKey() {
        return agentKey;
    }

    public String getArtifactName() {
        return artifactName;
    }

    public String resolveInput(TaskExecutionContext ctx) {
        return inputResolver.apply(ctx);
    }

    /**
     * Chuyển đổi an toàn từ agentKey sang WorkflowStep, phòng ngừa rủi ro LLM hallucination tự sinh tên bước lạ.
     */
    public static WorkflowStep fromAgentKey(String key) {
        if (key == null) {
            throw new IllegalArgumentException("Khóa tác tử không được null.");
        }
        for (WorkflowStep step : values()) {
            if (step.agentKey.equalsIgnoreCase(key.trim())) {
                return step;
            }
        }
        throw new IllegalArgumentException("Khóa tác tử không hợp lệ (ngăn chặn LLM hallucination): " + key);
    }
}
