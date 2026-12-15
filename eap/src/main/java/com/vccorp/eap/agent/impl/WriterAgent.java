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
 * Tác tử Soạn Thảo (Writer Agent):
 * Chuyên trách việc chắp bút báo cáo chính sách hoàn chỉnh, bám sát đề cương và tích hợp toàn bộ căn cứ từ Retriever.
 */
@Component("writer")
public class WriterAgent implements WorkerAgent {

    private static final Logger log = LoggerFactory.getLogger(WriterAgent.class);

    private final LlmClient llmClient;
    private final ResilienceEngineFacade resilienceEngine;
    private final ObjectMapper objectMapper;
    private final Path storageBasePath;

    public WriterAgent(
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
        return "writer";
    }

    @Override
    public AgentResult execute(AgentRequest request) {
        long startTime = System.currentTimeMillis();
        int inputLen = request.input() != null ? request.input().length() : 0;
        log.info("[WRITER START] Bắt đầu soạn thảo báo cáo cho task: {}, độ dài input: {} ký tự", request.taskId(), inputLen);

        String systemPrompt = """
                Bạn là Tác tử Soạn Thảo (Writer Agent) chuyên nghiệp trong mạng lưới đa tác tử VCC.
                Nhiệm vụ của bạn là tiếp nhận ĐỀ CƯƠNG NGHIÊN CỨU, TÀI LIỆU TRA CỨU CĂN CỨ (Ground Truth) và ý kiến phản biện (nếu có) để soạn thảo BẢN BÁO CÁO PHÂN TÍCH CHÍNH SÁCH hoàn chỉnh, chuyên nghiệp và chuẩn xác.

                Nguyên tắc bắt buộc & Chống ảo giác (Anti-Hallucination):
                1. NGUỒN SỰ THẬT DUY NHẤT: Mọi số liệu, sự kiện, căn cứ pháp lý, điều khoản PHẢI lấy từ Dữ liệu tra cứu trích dẫn (retriever.md). Tuyệt đối KHÔNG tự sáng tạo, suy diễn hay bịa đặt số liệu ngoài tài liệu.
                2. Đề cương của Planner chỉ là khung bố cục tham khảo, KHÔNG PHẢI là sự thật.
                3. QUY TẮC LƯỢC BỎ PHẦN THIẾU DỮ LIỆU (Omit Missing Sections): Bất kỳ đề mục nào trong đề cương mà Dữ liệu tra cứu không có thông tin thì BỎ QUA HOÀN TOÀN, KHÔNG ghi vào báo cáo để tránh làm dài dòng, rườm rà và tránh tạo điều kiện suy đoán. Chỉ báo cáo những phần có dữ liệu thực tế chứng minh.
                4. Nếu có ý kiến phản biện từ Critic ở vòng trước, phải khắc phục triệt để và giải trình rõ điểm tiếp thu.
                5. Văn phong chuẩn mực, phân tích sâu sắc trên dữ liệu có thật, chia tiêu đề Markdown rõ ràng và chuyên nghiệp.

                ĐẦU RA BẮT BUỘC PHẢI LÀ MỘT ĐỐI TƯỢNG JSON với cấu trúc sau (không kèm văn bản ngoài JSON):
                {
                  "thought": "Dòng tư duy chọn lọc các phần có dữ liệu, lược bỏ phần rỗng và kết nối căn cứ...",
                  "accepted": true,
                  "content": "# BÁO CÁO PHÂN TÍCH VÀ ĐÁNH GIÁ CHÍNH SÁCH DOANH NGHIỆP\\n\\n[Toàn văn báo cáo chi tiết bằng Markdown chỉ bao gồm các mục có căn cứ]",
                  "nextAction": "PASS"
                }
                """;

        try {
            log.info("[WRITER CALL LLM] Đang gọi LLM biên soạn toàn văn báo cáo phân tích cho task: {}", request.taskId());
            String rawJson = llmClient.callLlmText(request.input(), systemPrompt, 50000L);
            AgentResult result = parseRawJsonWithResilience(request.taskId(), rawJson, resilienceEngine, objectMapper);
            long duration = System.currentTimeMillis() - startTime;
            int contentLen = result.content() != null ? result.content().length() : 0;
            log.info("[WRITER RESULT] Hoàn tất soạn thảo cho task: {} trong {}ms. Accepted={}, NextAction={}, Độ dài bài viết: {} ký tự",
                    request.taskId(), duration, result.accepted(), result.nextAction(), contentLen);

            // Ghi file nháp tự tăng phiên bản: writer-tmp-vN.md
            if (result.content() != null && !result.content().isBlank()) {
                Path taskDir = storageBasePath.resolve(request.taskId());
                int version = writeTmpFile(taskDir, result.content());
                log.info("[WRITER DRAFT] Đã ghi file nháp version v{} cho task: {} tại {}", version, request.taskId(), taskDir);
            }

            return result;
        } catch (Exception e) {
            log.error("[WRITER ERROR] Lỗi khi WriterAgent thực thi cho task {}: {}", request.taskId(), e.getMessage(), e);
            return AgentResult.failure(request.taskId(), getAgentType(), "Lỗi WriterAgent: " + e.getMessage());
        }
    }
}
