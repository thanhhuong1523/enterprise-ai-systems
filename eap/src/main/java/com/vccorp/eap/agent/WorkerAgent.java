package com.vccorp.eap.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vccorp.eap.agent.dto.AgentRequest;
import com.vccorp.eap.agent.dto.AgentResult;
import com.vccorp.eap.mcp.resilience.ResilienceEngineFacade;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Giao diện chuẩn cho các tác tử thừa hành chuyên môn hóa (Planner, Retriever, Writer, Critic).
 * Định nghĩa phương thức tự tăng phiên bản file nháp writeTmpFile và phục hồi JSON qua ResilienceEngineFacade.
 */
public interface WorkerAgent {

    String getAgentType();

    AgentResult execute(AgentRequest request);

    /**
     * Quét các file nháp hiện có theo mẫu {agent}-tmp-v{n}.md, xác định version lớn nhất,
     * tự động tăng lên version tiếp theo và ghi file nháp mới xuống đĩa.
     */
    default int writeTmpFile(Path taskDir, String content) {
        try {
            Files.createDirectories(taskDir);
            Pattern pattern = Pattern.compile("^" + Pattern.quote(getAgentType()) + "-tmp-v(\\d+)\\.md$");
            int maxVersion = 0;
            try (Stream<Path> stream = Files.list(taskDir)) {
                for (Path file : (Iterable<Path>) stream::iterator) {
                    String fileName = file.getFileName().toString();
                    Matcher matcher = pattern.matcher(fileName);
                    if (matcher.matches()) {
                        try {
                            int v = Integer.parseInt(matcher.group(1));
                            if (v > maxVersion) {
                                maxVersion = v;
                            }
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
            int nextVersion = maxVersion + 1;
            String newFileName = String.format("%s-tmp-v%d.md", getAgentType(), nextVersion);
            Files.writeString(taskDir.resolve(newFileName), content != null ? content : "");
            return nextVersion;
        } catch (IOException e) {
            throw new UncheckedIOException("Không thể ghi file nháp cho tác tử " + getAgentType(), e);
        }
    }

    /**
     * Phân tích chuỗi JSON trả về từ LLM qua bộ vá lỗi 4 cấp in-RAM (ResilienceEngineFacade).
     */
    default AgentResult parseRawJsonWithResilience(String taskId, String rawJson, ResilienceEngineFacade resilienceEngine, ObjectMapper mapper) {
        try {
            Map<String, Object> map = resilienceEngine.parseAndRecover(rawJson);
            boolean accepted = map.get("accepted") == null || Boolean.TRUE.equals(map.get("accepted")) || "true".equalsIgnoreCase(String.valueOf(map.get("accepted")));
            String content = map.get("content") != null ? map.get("content").toString() : "";
            String nextAction = map.get("nextAction") != null ? map.get("nextAction").toString() : "PASS";
            String error = map.get("error") != null ? map.get("error").toString() : null;
            String thought = map.get("thought") != null ? map.get("thought").toString() : null;
            boolean hasData = map.get("hasData") == null || Boolean.TRUE.equals(map.get("hasData")) || "true".equalsIgnoreCase(String.valueOf(map.get("hasData")));
            return new AgentResult(taskId, getAgentType(), accepted, content, nextAction, error, thought, hasData);
        } catch (Exception e) {
            return AgentResult.failure(taskId, getAgentType(), "Lỗi phân tích cú pháp JSON phản hồi từ LLM: " + e.getMessage());
        }
    }
}
