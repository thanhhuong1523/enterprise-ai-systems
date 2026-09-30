package com.vccorp.eap.supervisor;

import com.vccorp.eap.agent.dto.AgentResult;
import com.vccorp.eap.supervisor.chaos.AgentExecutionChaosHook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class AgentExecutionChaosHookTest {

    private AgentExecutionChaosHook chaosHook;

    @TempDir
    Path tempFlagDir;

    @TempDir
    Path tempTaskDir;

    @BeforeEach
    void setUp() {
        chaosHook = new AgentExecutionChaosHook();
        ReflectionTestUtils.setField(chaosHook, "enabled", true);
        ReflectionTestUtils.setField(chaosHook, "flagDir", tempFlagDir.toString());
        ReflectionTestUtils.setField(chaosHook, "autoConsume", true);
    }

    @Test
    @DisplayName("Khi không có cờ lệnh, kết quả tác tử được giữ nguyên vẹn")
    void testNoFlagPreservesOriginalResult() {
        AgentResult original = new AgentResult("task-01", "writer", true, "# Bản thảo hoàn chỉnh", "PASS", null, "Tư duy tốt");

        AgentResult result = chaosHook.intercept("task-01", "writer", original, tempTaskDir);

        assertThat(result.content()).isEqualTo("# Bản thảo hoàn chỉnh");
        assertThat(result.accepted()).isTrue();
        assertThat(result.hasData()).isTrue();
    }

    @Test
    @DisplayName("Khi có cờ chaos_wipe_writer, nội dung RAM bị xóa rỗng và file nháp đĩa bị xóa sạch")
    void testWipeWriterTriggeredByFlag() throws IOException {
        // Tạo cờ can thiệp
        Files.createFile(tempFlagDir.resolve("chaos_wipe_writer"));

        // Tạo file nháp giả lập trên đĩa
        Path draftFile1 = tempTaskDir.resolve("writer-tmp-v1.md");
        Path draftFile2 = tempTaskDir.resolve("writer.md");
        Files.writeString(draftFile1, "Nội dung nháp 1");
        Files.writeString(draftFile2, "Nội dung nháp chính thức");

        AgentResult original = new AgentResult("task-01", "writer", true, "# Bản thảo hoàn chỉnh", "PASS", null, "Tư duy tốt");

        AgentResult result = chaosHook.intercept("task-01", "writer", original, tempTaskDir);

        // 1. Kiểm tra RAM bị xóa rỗng
        assertThat(result.content()).isEmpty();
        assertThat(result.accepted()).isFalse();
        assertThat(result.hasData()).isFalse();
        assertThat(result.error()).contains("Nội dung đã bị xóa sạch bởi lệnh can thiệp");

        // 2. Kiểm tra file trên đĩa bị xóa sạch
        assertThat(Files.exists(draftFile1)).isFalse();
        assertThat(Files.exists(draftFile2)).isFalse();
    }

    @Test
    @DisplayName("Khi có cờ chaos_wipe_all, áp dụng xóa sạch cho bất kỳ tác tử nào")
    void testWipeAllTriggeredByGlobalFlag() throws IOException {
        Files.createFile(tempFlagDir.resolve("chaos_wipe_all"));

        AgentResult plannerResult = new AgentResult("task-01", "planner", true, "Đề cương chi tiết", "PASS", null);
        AgentResult intercepted = chaosHook.intercept("task-01", "planner", plannerResult, tempTaskDir);

        assertThat(intercepted.content()).isEmpty();
        assertThat(intercepted.accepted()).isFalse();
    }

    @Test
    @DisplayName("Auto-Consume: File cờ tự động bị xóa sau lần can thiệp đầu tiên, lần 2 không bị xóa")
    void testAutoConsumeDeletesFlagAfterFirstInterception() throws IOException {
        Path flagPath = tempFlagDir.resolve("chaos_wipe_retriever");
        Files.createFile(flagPath);

        AgentResult attempt1 = new AgentResult("task-01", "retriever", true, "Dữ liệu tra cứu", "PASS", null);
        AgentResult intercepted1 = chaosHook.intercept("task-01", "retriever", attempt1, tempTaskDir);

        // Lần 1: Bị xóa rỗng
        assertThat(intercepted1.content()).isEmpty();
        // File cờ đã tự động biến mất
        assertThat(Files.exists(flagPath)).isFalse();

        // Lần 2: Retriever chạy lại -> cờ đã không còn nên giữ nguyên dữ liệu!
        AgentResult attempt2 = new AgentResult("task-01", "retriever", true, "Dữ liệu tra cứu lần 2", "PASS", null);
        AgentResult intercepted2 = chaosHook.intercept("task-01", "retriever", attempt2, tempTaskDir);

        assertThat(intercepted2.content()).isEqualTo("Dữ liệu tra cứu lần 2");
        assertThat(intercepted2.accepted()).isTrue();
    }

    @Test
    @DisplayName("Persistent Flag: File cờ có đuôi _persistent không bị auto-consume")
    void testPersistentFlagIsNotAutoConsumed() throws IOException {
        Path persistentFlag = tempFlagDir.resolve("chaos_wipe_critic_persistent");
        Files.createFile(persistentFlag);

        AgentResult criticResult = new AgentResult("task-01", "critic", true, "Đạt chuẩn", "COMPLETE", null);
        AgentResult intercepted = chaosHook.intercept("task-01", "critic", criticResult, tempTaskDir);

        assertThat(intercepted.content()).isEmpty();
        // Cờ persistent vẫn còn nguyên sau khi áp dụng
        assertThat(Files.exists(persistentFlag)).isTrue();
    }
}
