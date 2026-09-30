package com.vccorp.eap.supervisor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class TaskExecutionContextTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("promoteToOfficial lưu đồng thời vào RAM context và ghi bền vững xuống ổ đĩa")
    void testPromoteToOfficialWritesToRamAndDisk() throws IOException {
        TaskExecutionContext context = new TaskExecutionContext("task-001", "Nghiên cứu chính sách bảo hiểm", tempDir);

        context.promoteToOfficial("planner.md", "# Đề cương nghiên cứu");

        assertThat(context.hasArtifact("planner.md")).isTrue();
        assertThat(context.getArtifact("planner.md")).isEqualTo("# Đề cương nghiên cứu");

        Path diskFile = tempDir.resolve("planner.md");
        assertThat(Files.exists(diskFile)).isTrue();
        assertThat(Files.readString(diskFile)).isEqualTo("# Đề cương nghiên cứu");
    }

    @Test
    @DisplayName("setArtifactInRam chỉ lưu trong RAM mà không tự động ghi disk")
    void testSetArtifactInRam() {
        TaskExecutionContext context = new TaskExecutionContext("task-002", "Yêu cầu", tempDir);

        context.setArtifactInRam("retriever.md", "Dữ liệu tra cứu");

        assertThat(context.hasArtifact("retriever.md")).isTrue();
        assertThat(context.getArtifact("retriever.md")).isEqualTo("Dữ liệu tra cứu");
        assertThat(Files.exists(tempDir.resolve("retriever.md"))).isFalse();
    }

    @Test
    @DisplayName("getArtifactsSummary thực hiện cắt tỉa thông minh bảo vệ Context Window (<10,000 chars)")
    void testArtifactsSummarySmartPruning() {
        TaskExecutionContext context = new TaskExecutionContext("task-003", "Yêu cầu thử nghiệm tóm tắt", tempDir);

        context.setArtifactInRam("planner.md", "Đề cương ngắn");

        // Retriever content dài 5000 ký tự (> 2500)
        String longRetriever = "R".repeat(5000);
        context.setArtifactInRam("retriever.md", longRetriever);

        // Writer content dài 8000 ký tự (> 4000)
        String longWriter = "W".repeat(8000);
        context.setArtifactInRam("writer.md", longWriter);

        context.setArtifactInRam("critic.md", "Phản biện ngắn");

        String summary = context.getArtifactsSummary();

        assertThat(summary).contains("Đề cương ngắn");
        assertThat(summary).contains("Đã cắt tỉa 2500 ký tự tiếp theo");
        assertThat(summary).contains("Đã cắt tỉa 4000 ký tự tiếp theo");
        assertThat(summary).contains("Phản biện ngắn");

        // Tổng chiều dài summary phải nhỏ hơn 10,000 ký tự
        assertThat(summary.length()).isLessThan(10000);
    }

    @Test
    @DisplayName("Quản lý bộ đếm retry toàn cục và retry từng tác tử chuẩn xác")
    void testRetryCounters() {
        TaskExecutionContext context = new TaskExecutionContext("task-004", "Yêu cầu", tempDir);

        assertThat(context.getRetryCount()).isEqualTo(0);
        assertThat(context.incrementRetry()).isEqualTo(1);
        assertThat(context.incrementRetry()).isEqualTo(2);
        assertThat(context.getRetryCount()).isEqualTo(2);

        assertThat(context.getAgentRetryCount("writer")).isEqualTo(0);
        context.incrementAgentRetry("writer");
        context.incrementAgentRetry("writer");
        assertThat(context.getAgentRetryCount("writer")).isEqualTo(2);
        assertThat(context.isAgentRetryExceeded("writer", 2)).isTrue();
        assertThat(context.isAgentRetryExceeded("writer", 3)).isFalse();

        context.setLastFeedback("Chỉnh sửa đoạn 2");
        assertThat(context.getLastFeedback()).isEqualTo("Chỉnh sửa đoạn 2");
        context.clearFeedback();
        assertThat(context.getLastFeedback()).isNull();
    }
}
