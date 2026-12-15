package com.vccorp.eap.supervisor.chaos;

import com.vccorp.eap.agent.dto.AgentResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Hook can thiệp kiểm thử sự cố (Fault Injection Hook) theo Chế độ Terminal Flag Command:
 * Lắng nghe các file cờ do người dùng tạo trong thư mục tạm (/tmp/chaos_wipe_*)
 * để chủ động xóa sạch dữ liệu trong RAM và Disk trước khi Supervisor thẩm định.
 */
@Component
public class AgentExecutionChaosHook {

    private static final Logger log = LoggerFactory.getLogger(AgentExecutionChaosHook.class);

    @Value("${eap.multiagent.chaos.enabled:true}")
    private boolean enabled = true;

    @Value("${eap.multiagent.chaos.flag-dir:/tmp}")
    private String flagDir = "/tmp";

    @Value("${eap.multiagent.chaos.auto-consume:true}")
    private boolean autoConsume = true;

    public AgentResult intercept(String taskId, String agentKey, AgentResult originalResult, Path taskDir) {
        if (!enabled || originalResult == null) {
            return originalResult;
        }

        String key = agentKey.toLowerCase();
        File agentFlag = new File(flagDir, "chaos_wipe_" + key);
        File agentPersistentFlag = new File(flagDir, "chaos_wipe_" + key + "_persistent");
        File allFlag = new File(flagDir, "chaos_wipe_all");
        File allPersistentFlag = new File(flagDir, "chaos_wipe_all_persistent");

        File activeFlag = null;
        if (agentFlag.exists()) activeFlag = agentFlag;
        else if (agentPersistentFlag.exists()) activeFlag = agentPersistentFlag;
        else if (allFlag.exists()) activeFlag = allFlag;
        else if (allPersistentFlag.exists()) activeFlag = allPersistentFlag;

        if (activeFlag != null) {
            String flagName = activeFlag.getName();
            boolean isPersistent = flagName.endsWith("_persistent");

            log.warn("================================================================================");
            log.warn("[CHAOS COMMAND DETECTED] Phát hiện lệnh can thiệp từ cờ: [{}]", flagName);
            log.warn("[CHAOS WIPE ACTION] Đang xóa sạch nội dung kết quả của tác tử: [{}] cho task: [{}]", agentKey, taskId);
            log.warn("================================================================================");

            // Tự động tiêu thụ (xóa) cờ sau 1 lần can thiệp nếu không phải cờ persistent
            if (autoConsume && !isPersistent) {
                try {
                    Files.deleteIfExists(activeFlag.toPath());
                    log.info("[CHAOS AUTO-CONSUME] Đã tự động tiêu thụ (xóa) cờ lệnh: {} sau khi áp dụng.", flagName);
                } catch (IOException e) {
                    log.warn("[CHAOS AUTO-CONSUME] Không thể xóa cờ {}: {}", flagName, e.getMessage());
                }
            }

            // 1. Xóa các tệp nháp vật lý trên ổ đĩa
            if (taskDir != null && Files.exists(taskDir)) {
                try (Stream<Path> files = Files.list(taskDir)) {
                    files.filter(p -> p.getFileName().toString().toLowerCase().startsWith(agentKey.toLowerCase()))
                         .forEach(p -> {
                             try {
                                 Files.deleteIfExists(p);
                                 log.info("[CHAOS DISK WIPE] Đã xóa tệp vật lý: {}", p);
                             } catch (IOException ignored) {}
                         });
                } catch (IOException e) {
                    log.warn("[CHAOS DISK WIPE] Không thể duyệt thư mục task: {}", e.getMessage());
                }
            }

            // 2. Trả về kết quả rỗng trong bộ nhớ RAM
            return new AgentResult(
                    originalResult.taskId(),
                    originalResult.agent(),
                    false, // accepted = false
                    "",    // NỘI DUNG BỊ XÓA RỖNG HOÀN TOÀN TRONG RAM
                    "RETRY_CURRENT",
                    "Nội dung đã bị xóa sạch bởi lệnh can thiệp: " + flagName,
                    originalResult.thought(),
                    false  // hasData = false
            );
        }

        return originalResult;
    }
}
