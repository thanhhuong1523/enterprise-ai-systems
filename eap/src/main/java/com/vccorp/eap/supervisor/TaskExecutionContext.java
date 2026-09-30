package com.vccorp.eap.supervisor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quản lý ngữ cảnh và bộ nhớ RAM của một Task trong suốt chu trình điều phối đa tác tử.
 * Đảm bảo nguyên tắc Zero-Disk-Read trong suốt luồng xử lý thông thường và cắt tỉa thông minh Context Window.
 */
public class TaskExecutionContext {

    private final String taskId;
    private final String userRequest;
    private final Path taskDir;
    private final Map<String, String> artifacts = new ConcurrentHashMap<>();
    private final Map<String, Integer> agentRetries = new ConcurrentHashMap<>();
    private int retryCount = 0;
    private int retrieverNoDataCount = 0;
    private String lastFeedback;

    public TaskExecutionContext(String taskId, String userRequest, Path taskDir) {
        this.taskId = taskId;
        this.userRequest = userRequest;
        this.taskDir = taskDir;
    }

    /**
     * Thăng cấp tài liệu nháp thành tài liệu chính thức:
     * Cập nhật vào RAM context và ghi bền vững xuống ổ đĩa cục bộ.
     */
    public void promoteToOfficial(String fileName, String content) {
        if (content == null) {
            content = "";
        }
        artifacts.put(fileName, content);
        try {
            Files.createDirectories(taskDir);
            Files.writeString(taskDir.resolve(fileName), content);
        } catch (IOException e) {
            throw new UncheckedIOException("Không thể ghi tệp artifact chính thức: " + fileName, e);
        }
    }

    public String getArtifact(String fileName) {
        return artifacts.getOrDefault(fileName, "");
    }

    public boolean hasArtifact(String fileName) {
        return artifacts.containsKey(fileName);
    }

    public void setArtifactInRam(String fileName, String content) {
        if (content != null) {
            artifacts.put(fileName, content);
        }
    }

    public int incrementRetry() {
        return ++this.retryCount;
    }

    public int incrementAgentRetry(String agentKey) {
        return agentRetries.compute(agentKey, (k, v) -> (v == null) ? 1 : v + 1);
    }

    public int getAgentRetryCount(String agentKey) {
        return agentRetries.getOrDefault(agentKey, 0);
    }

    public boolean isAgentRetryExceeded(String agentKey, int maxPerAgent) {
        return getAgentRetryCount(agentKey) >= maxPerAgent;
    }

    public int incrementRetrieverNoDataCount() {
        return ++this.retrieverNoDataCount;
    }

    public int getRetrieverNoDataCount() {
        return this.retrieverNoDataCount;
    }

    public void resetRetrieverNoDataCount() {
        this.retrieverNoDataCount = 0;
    }

    public void clearFeedback() {
        this.lastFeedback = null;
    }

    /**
     * Cắt tỉa thông minh Context Window nhằm bảo vệ Token Window (~2,500 tokens / 8,000 - 10,000 chars):
     * Giữ nguyên Planner & Critic, cắt tỉa Retriever (tối đa 2,500 chars) và Writer (tối đa 4,000 chars).
     */
    public String getArtifactsSummary() {
        StringBuilder sb = new StringBuilder();

        if (artifacts.containsKey("planner.md")) {
            sb.append("--- [ĐỀ CƯƠNG CHÍNH THỨC (planner.md)] ---\n")
              .append(artifacts.get("planner.md"))
              .append("\n\n");
        }

        if (artifacts.containsKey("retriever.md")) {
            String retrieverContent = artifacts.get("retriever.md");
            sb.append("--- [DỮ LIỆU TRA CỨU & TRÍCH DẪN (retriever.md)] ---\n");
            if (retrieverContent.length() > 2500) {
                sb.append(retrieverContent, 0, 2500)
                  .append("\n... [Đã cắt tỉa ")
                  .append(retrieverContent.length() - 2500)
                  .append(" ký tự tiếp theo để tối ưu hóa bộ nhớ]\n\n");
            } else {
                sb.append(retrieverContent).append("\n\n");
            }
        }

        if (artifacts.containsKey("writer.md")) {
            String writerContent = artifacts.get("writer.md");
            sb.append("--- [BẢN THẢO BÁO CÁO CỦA WRITER (writer.md)] ---\n");
            if (writerContent.length() > 4000) {
                sb.append(writerContent, 0, 4000)
                  .append("\n... [Đã cắt tỉa ")
                  .append(writerContent.length() - 4000)
                  .append(" ký tự tiếp theo để tối ưu hóa bộ nhớ]\n\n");
            } else {
                sb.append(writerContent).append("\n\n");
            }
        }

        if (artifacts.containsKey("critic.md")) {
            sb.append("--- [PHÁN QUYẾT PHẢN BIỆN (critic.md)] ---\n")
              .append(artifacts.get("critic.md"))
              .append("\n\n");
        }

        return sb.toString().trim();
    }

    public String getTaskId() {
        return taskId;
    }

    public String getUserRequest() {
        return userRequest;
    }

    public Path getTaskDir() {
        return taskDir;
    }

    public Map<String, String> getArtifacts() {
        return Collections.unmodifiableMap(artifacts);
    }

    public int getRetryCount() {
        return retryCount;
    }

    public String getLastFeedback() {
        return lastFeedback;
    }

    public void setLastFeedback(String lastFeedback) {
        this.lastFeedback = lastFeedback;
    }
}
