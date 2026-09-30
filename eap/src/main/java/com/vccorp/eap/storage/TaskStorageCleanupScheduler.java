package com.vccorp.eap.storage;

import com.vccorp.eap.model.TaskEntity;
import com.vccorp.eap.repository.TaskRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Tác vụ định kỳ chạy ngầm dọn dẹp các tệp nháp trung gian cũ (tmp-vN.md)
 * của các tác vụ đã hoàn tất quá 30 ngày, bảo vệ ổ cứng không bị tràn dung lượng.
 * BẢO TỒN VĨNH VIỄN các tệp chính thức (*.md) và vết kiểm toán audit-trail.jsonl.
 */
@Component
public class TaskStorageCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(TaskStorageCleanupScheduler.class);
    private static final Pattern TMP_FILE_PATTERN = Pattern.compile("^[a-z]+-tmp-v\\d+\\.md$");

    private final TaskRepository taskRepository;
    private final Path storageBasePath;
    private final int retentionDays;

    public TaskStorageCleanupScheduler(
            TaskRepository taskRepository,
            @Value("${eap.multiagent.storage-base-dir:./eap-storage/tasks}") String storageBasePath,
            @Value("${eap.multiagent.cleanup-retention-days:30}") int retentionDays) {
        this.taskRepository = taskRepository;
        this.storageBasePath = Paths.get(storageBasePath);
        this.retentionDays = retentionDays;
    }

    @Scheduled(cron = "${eap.multiagent.cleanup-cron:0 0 2 * * ?}")
    public void cleanupOldTaskDrafts() {
        log.info("Bắt đầu tác vụ định kỳ dọn dẹp các tệp nháp đa tác tử cũ (> {} ngày)...", retentionDays);

        Instant cutoff = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
        List<TaskEntity> oldTasks;

        try {
            oldTasks = taskRepository.findByStatusInAndUpdatedAtBefore(
                    List.of("COMPLETED", "COMPLETED_WITH_WARNING"), cutoff);
        } catch (Exception e) {
            log.error("Lỗi khi truy vấn các task cũ để dọn dẹp: {}", e.getMessage());
            return;
        }

        if (oldTasks == null || oldTasks.isEmpty()) {
            log.info("Không có tác vụ cũ nào cần dọn dẹp tệp nháp.");
            return;
        }

        int deletedCount = 0;
        long freedBytes = 0;

        for (TaskEntity task : oldTasks) {
            Path taskDir = storageBasePath.resolve(task.getTaskId());
            if (!Files.exists(taskDir)) {
                continue;
            }

            try (Stream<Path> stream = Files.list(taskDir)) {
                for (Path file : (Iterable<Path>) stream::iterator) {
                    String fileName = file.getFileName().toString();
                    if (TMP_FILE_PATTERN.matcher(fileName).matches()) {
                        long size = Files.size(file);
                        if (Files.deleteIfExists(file)) {
                            deletedCount++;
                            freedBytes += size;
                        }
                    }
                }
            } catch (IOException e) {
                log.warn("Lỗi khi quét dọn tệp nháp trong {}: {}", taskDir, e.getMessage());
            }
        }

        log.info("Hoàn tất dọn dẹp đĩa cứng: đã xóa {} tệp nháp, giải phóng {} KB.",
                deletedCount, freedBytes / 1024);
    }
}
