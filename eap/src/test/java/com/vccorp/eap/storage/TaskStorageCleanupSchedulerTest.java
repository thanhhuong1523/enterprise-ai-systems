package com.vccorp.eap.storage;

import com.vccorp.eap.model.TaskEntity;
import com.vccorp.eap.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskStorageCleanupSchedulerTest {

    @Mock
    private TaskRepository taskRepository;

    @TempDir
    Path tempDir;

    private TaskStorageCleanupScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new TaskStorageCleanupScheduler(taskRepository, tempDir.toString(), 30);
    }

    @Test
    @DisplayName("Dọn dẹp tệp nháp cũ (tmp-vN.md) nhưng bảo toàn nguyên vẹn các tệp chính thức và audit trail")
    void testCleanupPrunesOnlyTmpFiles() throws IOException {
        String taskId = "task-cleanup-01";
        TaskEntity oldTask = new TaskEntity(taskId, "Yêu cầu cũ");
        oldTask.setStatus("COMPLETED");

        when(taskRepository.findByStatusInAndUpdatedAtBefore(any(), any()))
                .thenReturn(List.of(oldTask));

        Path taskDir = tempDir.resolve(taskId);
        Files.createDirectories(taskDir);

        // Tạo các file nháp tmp
        Path tmp1 = taskDir.resolve("writer-tmp-v1.md");
        Path tmp2 = taskDir.resolve("writer-tmp-v2.md");
        Path tmp3 = taskDir.resolve("planner-tmp-v1.md");
        Files.writeString(tmp1, "Draft 1");
        Files.writeString(tmp2, "Draft 2");
        Files.writeString(tmp3, "Draft 3");

        // Tạo các file chính thức cần bảo tồn vĩnh viễn
        Path officialPlanner = taskDir.resolve("planner.md");
        Path officialWriter = taskDir.resolve("writer.md");
        Path auditTrail = taskDir.resolve("audit-trail.jsonl");
        Path warningDoc = taskDir.resolve("WARNING.md");
        Files.writeString(officialPlanner, "Đề cương chính thức");
        Files.writeString(officialWriter, "Báo cáo chính thức");
        Files.writeString(auditTrail, "{\"event\":\"AUDIT\"}");
        Files.writeString(warningDoc, "Cảnh báo");

        // Chạy job dọn dẹp
        scheduler.cleanupOldTaskDrafts();

        // Kiểm tra các tệp nháp đã bị xóa
        assertThat(Files.exists(tmp1)).isFalse();
        assertThat(Files.exists(tmp2)).isFalse();
        assertThat(Files.exists(tmp3)).isFalse();

        // Kiểm tra các tệp chính thức và audit trail vẫn tồn tại nguyên vẹn
        assertThat(Files.exists(officialPlanner)).isTrue();
        assertThat(Files.exists(officialWriter)).isTrue();
        assertThat(Files.exists(auditTrail)).isTrue();
        assertThat(Files.exists(warningDoc)).isTrue();
    }
}
