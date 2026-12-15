package com.vccorp.eap.recovery;

import com.vccorp.eap.model.TaskEntity;
import com.vccorp.eap.repository.TaskRepository;
import com.vccorp.eap.supervisor.SupervisorOrchestrator;
import com.vccorp.eap.supervisor.TaskExecutionContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;

/**
 * Bộ Quản Trị Khôi Phục Sau Sự Cố (Crash Recovery Manager):
 * Đảm bảo cam kết SLA tỷ lệ tự động phục hồi sau sập nguồn đạt 100%.
 * Lắng nghe sự kiện ApplicationReadyEvent, quét các tác vụ dở dang trong DB, tái nạp ngữ cảnh từ đĩa và tái tục chu trình.
 */
@Service
public class CrashRecoveryManager {

    private static final Logger log = LoggerFactory.getLogger(CrashRecoveryManager.class);

    private final TaskRepository taskRepository;
    private final SupervisorOrchestrator supervisorOrchestrator;
    private final AsyncTaskExecutor mcpTaskExecutor;
    private final Path storageBasePath;

    public CrashRecoveryManager(
            TaskRepository taskRepository,
            SupervisorOrchestrator supervisorOrchestrator,
            @Qualifier("mcpTaskExecutor") AsyncTaskExecutor mcpTaskExecutor,
            @Value("${eap.multiagent.storage-base-dir:./eap-storage/tasks}") String storageBasePath) {
        this.taskRepository = taskRepository;
        this.supervisorOrchestrator = supervisorOrchestrator;
        this.mcpTaskExecutor = mcpTaskExecutor;
        this.storageBasePath = Paths.get(storageBasePath);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady(ApplicationReadyEvent event) {
        mcpTaskExecutor.execute(this::recoverInterruptedTasks);
    }

    public void recoverInterruptedTasks() {
        log.info("CrashRecoveryManager đang kiểm tra các tác vụ dở dang cần phục hồi sau sự cố...");

        List<TaskEntity> interruptedTasks;
        try {
            interruptedTasks = taskRepository.findByStatusIn(List.of("RUNNING", "RETRYING"));
        } catch (Exception e) {
            log.error("Không thể truy vấn danh sách task dở dang từ DB: {}", e.getMessage());
            return;
        }

        if (interruptedTasks == null || interruptedTasks.isEmpty()) {
            log.info("Không có tác vụ nào bị gián đoạn. Hệ thống sẵn sàng.");
            return;
        }

        log.info("Tìm thấy {} tác vụ bị gián đoạn cần tự động khôi phục.", interruptedTasks.size());

        for (TaskEntity task : interruptedTasks) {
            String taskId = task.getTaskId();
            try {
                log.info("Bắt đầu tái tục tác vụ dở dang: taskId={}, currentAgent={}, retryCount={}",
                        taskId, task.getCurrentAgent(), task.getRetryCount());

                Path taskDir = storageBasePath.resolve(taskId);
                TaskExecutionContext context = new TaskExecutionContext(taskId, task.getUserRequest(), taskDir);

                // Nạp toàn bộ các tệp chính thức (*.md) đã có trên đĩa vào RAM Context
                if (Files.exists(taskDir)) {
                    try (Stream<Path> stream = Files.list(taskDir)) {
                        for (Path file : (Iterable<Path>) stream::iterator) {
                            String fileName = file.getFileName().toString();
                            if (fileName.endsWith(".md") && !fileName.contains("-tmp-")) {
                                String content = Files.readString(file);
                                context.setArtifactInRam(fileName, content);
                                log.debug("Đã nạp artifact chính thức {} vào RAM context cho task {}", fileName, taskId);
                            }
                        }
                    } catch (IOException e) {
                        log.warn("Không thể nạp toàn bộ artifact từ thư mục {}: {}", taskDir, e.getMessage());
                    }
                }

                // Cập nhật trạng thái phục hồi trong DB
                task.setRetryCount(task.getRetryCount() + 1);
                task.setLastError("Auto-recovered after crash");
                taskRepository.save(task);

                // Gọi Supervisor để tiếp tục thực thi chu trình từ đúng điểm ngắt
                supervisorOrchestrator.resumeWorkflow(taskId, task.getCurrentAgent(), context);
                log.info("Tác vụ {} đã được khôi phục và tiếp tục thực thi thành công.", taskId);
            } catch (Exception e) {
                log.error("Lỗi khi tự động phục hồi tác vụ {}: {}", taskId, e.getMessage(), e);
            }
        }
    }
}
