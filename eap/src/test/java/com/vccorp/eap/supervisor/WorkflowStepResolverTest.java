package com.vccorp.eap.supervisor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowStepResolverTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("fromAgentKey nhận diện chính xác các khóa hợp lệ bất kể chữ hoa thường")
    void testFromAgentKeyValid() {
        assertThat(WorkflowStep.fromAgentKey("planner")).isEqualTo(WorkflowStep.PLANNER);
        assertThat(WorkflowStep.fromAgentKey("PLANNER")).isEqualTo(WorkflowStep.PLANNER);
        assertThat(WorkflowStep.fromAgentKey("retriever")).isEqualTo(WorkflowStep.RETRIEVER);
        assertThat(WorkflowStep.fromAgentKey("writer")).isEqualTo(WorkflowStep.WRITER);
        assertThat(WorkflowStep.fromAgentKey("critic")).isEqualTo(WorkflowStep.CRITIC);
    }

    @Test
    @DisplayName("fromAgentKey ném ngoại lệ khi gặp khóa lạ hoặc null để chống hallucination")
    void testFromAgentKeyAntiHallucination() {
        assertThatThrownBy(() -> WorkflowStep.fromAgentKey("hallucinated_agent"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ngăn chặn LLM hallucination");

        assertThatThrownBy(() -> WorkflowStep.fromAgentKey(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Khóa tác tử không được null");
    }

    @Test
    @DisplayName("resolveInput tổng hợp chính xác ngữ cảnh cho từng bước từ RAM context")
    void testResolveInputContextAggregation() {
        TaskExecutionContext context = new TaskExecutionContext("task-step-01", "Quy chế bảo mật", tempDir);
        context.promoteToOfficial("planner.md", "# Đề cương bảo mật");
        context.promoteToOfficial("retriever.md", "Điều 5: Mật khẩu cấp 2");
        context.promoteToOfficial("writer.md", "Dự thảo chính sách...");
        context.promoteToOfficial("critic.md", "Cần bổ sung hình thức xử phạt");
        context.setLastFeedback("Cần chi tiết hóa");

        // 1. Planner input
        String plannerInput = WorkflowStep.PLANNER.resolveInput(context);
        assertThat(plannerInput).contains("Quy chế bảo mật").contains("Cần chi tiết hóa");

        // 2. Retriever input
        String retrieverInput = WorkflowStep.RETRIEVER.resolveInput(context);
        assertThat(retrieverInput).contains("# Đề cương bảo mật").contains("Cần chi tiết hóa");

        // 3. Writer input
        String writerInput = WorkflowStep.WRITER.resolveInput(context);
        assertThat(writerInput).contains("# Đề cương bảo mật")
                .contains("Điều 5: Mật khẩu cấp 2")
                .contains("Cần bổ sung hình thức xử phạt")
                .contains("Cần chi tiết hóa");

        // 4. Critic input
        String criticInput = WorkflowStep.CRITIC.resolveInput(context);
        assertThat(criticInput).contains("Quy chế bảo mật")
                .contains("# Đề cương bảo mật")
                .contains("Điều 5: Mật khẩu cấp 2")
                .contains("Dự thảo chính sách...");
    }
}
