package com.vccorp.eap.recovery;

import com.vccorp.eap.model.TaskEntity;
import com.vccorp.eap.repository.TaskRepository;
import com.vccorp.eap.supervisor.SupervisorOrchestrator;
import com.vccorp.eap.supervisor.TaskExecutionContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.SimpleAsyncTaskExecutor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CrashRecoveryManagerTest {

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private SupervisorOrchestrator supervisorOrchestrator;

    @TempDir
    Path tempDir;

    private CrashRecoveryManager recoveryManager;

    @BeforeEach
    void setUp() {
        recoveryManager = new CrashRecoveryManager(
                taskRepository,
                supervisorOrchestrator,
                new SimpleAsyncTaskExecutor(),
                tempDir.toString()
        );
    }

    @Test
    @DisplayName("recoverInterruptedTasks nạp các tệp official *.md vào RAM context và gọi resumeWorkflow")
    void testRecoverInterruptedTasksLoadsArtifactsAndResumes() throws IOException {
        String taskId = "task-crash-01";
        TaskEntity taskEntity = new TaskEntity(taskId, "Yêu cầu khôi phục");
        taskEntity.setStatus("RUNNING");
        taskEntity.setCurrentAgent("writer");
        taskEntity.setRetryCount(1);

        when(taskRepository.findByStatusIn(List.of("RUNNING", "RETRYING")))
                .thenReturn(List.of(taskEntity));

        // Chuẩn bị đĩa: taskDir có planner.md, retriever.md và một file nháp -tmp-v1.md
        Path taskDir = tempDir.resolve(taskId);
        Files.createDirectories(taskDir);
        Files.writeString(taskDir.resolve("planner.md"), "# Đề cương đã lưu trước crash");
        Files.writeString(taskDir.resolve("retriever.md"), "Dữ liệu tra cứu trước crash");
        Files.writeString(taskDir.resolve("writer-tmp-v1.md"), "Bản nháp dang dở không nên nạp chính thức");

        recoveryManager.recoverInterruptedTasks();

        // Xác minh cập nhật DB retry count
        assertThat(taskEntity.getRetryCount()).isEqualTo(2);
        assertThat(taskEntity.getLastError()).isEqualTo("Auto-recovered after crash");
        verify(taskRepository).save(taskEntity);

        // Xác minh gọi SupervisorOrchestrator.resumeWorkflow
        ArgumentCaptor<TaskExecutionContext> contextCaptor = ArgumentCaptor.forClass(TaskExecutionContext.class);
        verify(supervisorOrchestrator).resumeWorkflow(eq(taskId), eq("writer"), contextCaptor.capture());

        TaskExecutionContext capturedContext = contextCaptor.getValue();
        assertThat(capturedContext.hasArtifact("planner.md")).isTrue();
        assertThat(capturedContext.getArtifact("planner.md")).isEqualTo("# Đề cương đã lưu trước crash");
        assertThat(capturedContext.hasArtifact("retriever.md")).isTrue();
        assertThat(capturedContext.getArtifact("retriever.md")).isEqualTo("Dữ liệu tra cứu trước crash");
        // File nháp tmp không được nạp thành official artifact
        assertThat(capturedContext.hasArtifact("writer-tmp-v1.md")).isFalse();
    }

    @Test
    @DisplayName("recoverInterruptedTasks xử lý an toàn khi không có tác vụ nào bị gián đoạn")
    void testRecoverWhenNoInterruptedTasks() {
        when(taskRepository.findByStatusIn(List.of("RUNNING", "RETRYING")))
                .thenReturn(List.of());

        recoveryManager.recoverInterruptedTasks();

        verify(supervisorOrchestrator, never()).resumeWorkflow(any(), any(), any());
        verify(taskRepository, never()).save(any());
    }
}
