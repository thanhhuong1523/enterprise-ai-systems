package com.vccorp.eap.supervisor;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ghi vết kiểm toán bất biến theo từng tác vụ (Append-Only JSONL Audit Trail).
 * Lưu tại tasks/{taskId}/audit-trail.jsonl
 */
@Component
public class TaskAuditTrailLogger {

    private static final Logger log = LoggerFactory.getLogger(TaskAuditTrailLogger.class);
    private final ObjectMapper objectMapper;

    public TaskAuditTrailLogger(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void logEvent(Path taskDir,
                         String traceId,
                         String taskId,
                         String agent,
                         String eventType,
                         String phase,
                         Long durationMs,
                         Boolean accepted,
                         String nextAction,
                         String thought,
                         String content,
                         Map<String, Object> payload) {
        try {
            Files.createDirectories(taskDir);
            Path auditFile = taskDir.resolve("audit-trail.jsonl");

            Map<String, Object> record = new LinkedHashMap<>();
            record.put("timestamp", ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
            record.put("traceId", traceId != null ? traceId : "");
            record.put("taskId", taskId != null ? taskId : "");
            record.put("agent", agent != null ? agent : "");
            record.put("eventType", eventType != null ? eventType : "");
            record.put("phase", phase != null ? phase : "");
            record.put("durationMs", durationMs != null ? durationMs : 0L);
            record.put("accepted", accepted);
            record.put("nextAction", nextAction);
            record.put("thought", thought);
            record.put("content", content);
            record.put("payload", payload != null ? payload : Map.of());

            String line = objectMapper.writeValueAsString(record) + "\n";
            Files.writeString(auditFile, line,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE,
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            log.error("Lỗi khi ghi vết kiểm toán audit-trail.jsonl cho task {}: {}", taskId, e.getMessage());
        }
    }
}
