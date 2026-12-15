package com.vccorp.eap.agent.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vccorp.eap.agent.WorkerAgent;
import com.vccorp.eap.agent.dto.AgentRequest;
import com.vccorp.eap.agent.dto.AgentResult;
import com.vccorp.eap.mcp.resilience.ResilienceEngineFacade;
import com.vccorp.eap.service.helper.LlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Tác tử Lập Kế Hoạch (Planner Agent):
 * Chuyên trách việc phân rã đề bài thành đề cương nghiên cứu logic, mạch lạc và toàn diện.
 */
@Component("planner")
public class PlannerAgent implements WorkerAgent {

    private static final Logger log = LoggerFactory.getLogger(PlannerAgent.class);

    private final LlmClient llmClient;
    private final ResilienceEngineFacade resilienceEngine;
    private final ObjectMapper objectMapper;
    private final Path storageBasePath;

    public PlannerAgent(
            LlmClient llmClient,
            ResilienceEngineFacade resilienceEngine,
            ObjectMapper objectMapper,
            @Value("${eap.multiagent.storage-base-dir:./eap-storage/tasks}") String storageBasePath) {
        this.llmClient = llmClient;
        this.resilienceEngine = resilienceEngine;
        this.objectMapper = objectMapper;
        this.storageBasePath = Paths.get(storageBasePath);
    }

    @Override
    public String getAgentType() {
        return "planner";
    }

    @Override
    public AgentResult execute(AgentRequest request) {
        long startTime = System.currentTimeMillis();
        int inputLen = request.input() != null ? request.input().length() : 0;
        log.info("[PLANNER START] Bắt đầu lập đề cương cho task: {}, độ dài input: {} ký tự", request.taskId(), inputLen);

        String systemPrompt = """
                Bạn là Tác tử Lập Kế Hoạch (Planner Agent) trong mạng lưới đa tác tử của VCC.
                Nhiệm vụ DUY NHẤT của bạn là tiếp nhận yêu cầu từ người dùng và xây dựng một BẢN ĐỀ CƯƠNG KHUNG SƯỜN & KẾ HOẠCH TỪ KHÓA TRA CỨU tinh gọn, khoa học.

                VAI TRÒ VÀ NGUYÊN TẮC CỐT LÕI:
                1. Planner CHỈ LÀ "Kiến trúc sư khung sườn & Chỉ huy từ khóa tra cứu". Bạn chỉ phân rã chủ đề thành cấu trúc mục lục và chỉ định từ khóa tra cứu cho Retriever.
                2. NGUYÊN TẮC BẢO VỆ CHỐNG LẤN SÂN & CHỐNG ẢO GIÁC (NEGATIVE CONSTRAINTS):
                   - TUYỆT ĐỐI KHÔNG đi quá sâu vào nội dung của câu hỏi.
                   - TUYỆT ĐỐI KHÔNG giải thích nghiệp vụ, không phân tích nguyên nhân, bối cảnh hay kiến thức chuyên môn.
                   - TUYỆT ĐỐI KHÔNG đưa ra câu trả lời, giả thiết, dự đoán kết luận hoặc số liệu cụ thể.
                   - Đề cương chỉ là bản đồ khung (skeleton blueprint), không được làm bài luận hay mồi nhử suy diễn cho các bước sau.

                QUY CHUẨN CẤU TRÚC ĐỀ CƯƠNG TINH GỌN (Bắt buộc cho từng đề mục I, II, III...):
                Mỗi mục chỉ gồm:
                - Tên đề mục: Ngắn gọn, rõ ràng theo cấu trúc phân cấp (I, II, III...).
                - Mục tiêu thông tin: 1 đến 2 câu súc tích xác định phạm vi cần tìm hiểu (KHÔNG giải thích nội dung).
                - Chỉ dẫn từ khóa tra cứu cho Retriever:
                  + Từ khóa tìm kiếm: Danh sách từ khóa trọng tâm, tên văn bản, thực thể hoặc thuật ngữ cần tra cứu.
                  + Loại tài liệu cần tìm: Quy chế, quy định, thông tư, quyết định hoặc báo cáo liên quan.

                ĐẦU RA BẮT BUỘC PHẢI LÀ MỘT ĐỐI TƯỢNG JSON với cấu trúc sau (không kèm văn bản ngoài JSON):
                {
                  "thought": "Dòng tư duy phân tích cấu trúc đề cương và xác định từ khóa tra cứu...",
                  "accepted": true,
                  "content": "# ĐỀ CƯƠNG KHUNG SƯỜN & KẾ HOẠCH TRA CỨU\\n\\n[Toàn văn đề cương bằng Markdown tuân thủ nghiêm ngặt cấu trúc tinh gọn, không giải thích nội dung]",
                  "nextAction": "PASS"
                }
                """;

        try {
            log.info("[PLANNER CALL LLM] Đang gọi LLM thiết kế đề cương nghiên cứu linh hoạt cho task: {}", request.taskId());
            String rawJson = llmClient.callLlmText(request.input(), systemPrompt, 50000L);
            AgentResult result = parseRawJsonWithResilience(request.taskId(), rawJson, resilienceEngine, objectMapper);
            long duration = System.currentTimeMillis() - startTime;
            log.info("[PLANNER RESULT] Hoàn tất lập đề cương cho task: {} trong {}ms. Accepted={}, NextAction={}",
                    request.taskId(), duration, result.accepted(), result.nextAction());

            // Ghi file nháp tự tăng phiên bản: planner-tmp-vN.md
            if (result.content() != null && !result.content().isBlank()) {
                Path taskDir = storageBasePath.resolve(request.taskId());
                int version = writeTmpFile(taskDir, result.content());
                log.info("[PLANNER DRAFT] Đã ghi file nháp version v{} cho task: {} tại {}", version, request.taskId(), taskDir);
            }

            return result;
        } catch (Exception e) {
            log.error("[PLANNER ERROR] Lỗi khi PlannerAgent thực thi cho task {}: {}", request.taskId(), e.getMessage(), e);
            return AgentResult.failure(request.taskId(), getAgentType(), "Lỗi PlannerAgent: " + e.getMessage());
        }
    }
}
