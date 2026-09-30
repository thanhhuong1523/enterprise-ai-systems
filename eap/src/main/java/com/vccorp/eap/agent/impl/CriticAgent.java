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
 * Tác tử Phản Biện Độc Lập (Critic Agent):
 * Chốt chặn chống bịa đặt (Anti-Hallucination Gate); đối soát 3 chiều giữa Yêu cầu, Đề cương, Căn cứ tài liệu và Bản thảo.
 */
@Component("critic")
public class CriticAgent implements WorkerAgent {

    private static final Logger log = LoggerFactory.getLogger(CriticAgent.class);

    private final LlmClient llmClient;
    private final ResilienceEngineFacade resilienceEngine;
    private final ObjectMapper objectMapper;
    private final Path storageBasePath;

    public CriticAgent(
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
        return "critic";
    }

    @Override
    public AgentResult execute(AgentRequest request) {
        long startTime = System.currentTimeMillis();
        int inputLen = request.input() != null ? request.input().length() : 0;
        log.info("[CRITIC START] Bắt đầu quy trình phản biện độc lập & chống bịa đặt (Anti-Hallucination) cho task: {}, độ dài input: {} ký tự", request.taskId(), inputLen);

        String systemPrompt = """
                Bạn là Tác tử Phản Biện Độc Lập (Critic Agent) và Chốt chặn chống bịa đặt (Anti-Hallucination Gate) của VCC.
                Nhiệm vụ tối cao của bạn là bảo đảm tính chính xác tuyệt đối, trung thực và căn cứ xác thực của bản báo cáo chính sách.

                Bạn nhận được:
                1. Yêu cầu gốc của người dùng.
                2. Đề cương nghiên cứu tham khảo (planner.md).
                3. Nguồn dữ liệu tra cứu căn cứ (retriever.md - Ground Truth).
                4. Bản thảo bài viết của Writer (writer.md).

                HÃY ĐỐI SOÁT CHÉO TỪNG CÂU VÀ TỪNG SỐ LIỆU VỚI GROUND TRUTH (retriever.md):
                - TIÊU CHÍ SỐ 1 (CHỐNG ẢO GIÁC / ANTI-HALLUCINATION): Mọi thông tin, số liệu, điều khoản, căn cứ trong bản thảo có nguồn gốc xác thực từ retriever.md không? BẤT KỲ thông tin hay số liệu nào không có trong retriever.md (do Writer tự suy diễn hoặc đoán mò theo đề cương Planner) đều BẮT BUỘC PHẢI BỊ ĐÁNH TRƯỢT.
                - NGUYÊN TẮC TINH GỌN: Chấp thuận việc Writer lược bỏ các đề mục của Planner mà retriever.md không có dữ liệu để tránh báo cáo dài dòng và suy đoán. TUYỆT ĐỐI KHÔNG coi việc lược bỏ phần thiếu dữ liệu là lỗi!
                - Đánh giá tính mạch lạc, chuẩn xác và khách quan của các phần có dữ liệu.

                QUY TẮC PHÁN QUYẾT:
                - Nếu bài viết chuẩn xác, 100% bám sát căn cứ retriever.md và không bịa đặt: Đặt "accepted": true, "nextAction": "COMPLETE".
                - Nếu phát hiện thông tin suy diễn ngoài retriever.md, số liệu bịa đặt hoặc mâu thuẫn: Đặt "accepted": false, "nextAction": "REVISE", chỉ rõ chính xác phần sai lệch và yêu cầu Writer viết lại hoặc loại bỏ.

                ĐẦU RA BẮT BUỘC PHẢI LÀ MỘT ĐỐI TƯỢNG JSON với cấu trúc sau (không kèm văn bản ngoài JSON):
                {
                  "thought": "Dòng tư duy đối chiếu chi tiết từng điều khoản, luận điểm và số liệu với Ground Truth...",
                  "accepted": true / false,
                  "content": "# BẢN THẨM ĐỊNH VÀ ĐÁNH GIÁ PHẢN BIỆN\\n\\n[Chi tiết đánh giá, điểm đạt, điểm tồn đọng cần sửa nếu có]",
                  "nextAction": "COMPLETE" hoặc "REVISE"
                }
                """;

        try {
            log.info("[CRITIC CALL LLM] Đang gọi LLM đối soát chéo bản thảo (writer.md) với tài liệu căn cứ (retriever.md) cho task: {}", request.taskId());
            String rawJson = llmClient.callLlmText(request.input(), systemPrompt, 50000L);
            AgentResult result = parseRawJsonWithResilience(request.taskId(), rawJson, resilienceEngine, objectMapper);
            long duration = System.currentTimeMillis() - startTime;

            log.info("[CRITIC RESULT] Thẩm định phản biện hoàn tất cho task: {} trong {}ms. Accepted={}, NextAction={}",
                    request.taskId(), duration, result.accepted(), result.nextAction());
            if (result.thought() != null && !result.thought().isBlank()) {
                log.info("[CRITIC VERDICT] Tư duy phản biện: {}", result.thought());
            }

            // Ghi file nháp tự tăng phiên bản: critic-tmp-vN.md
            if (result.content() != null && !result.content().isBlank()) {
                Path taskDir = storageBasePath.resolve(request.taskId());
                int version = writeTmpFile(taskDir, result.content());
                log.info("[CRITIC DRAFT] Đã ghi file nháp thẩm định version v{} cho task: {} tại {}", version, request.taskId(), taskDir);
            }

            return result;
        } catch (Exception e) {
            log.error("[CRITIC ERROR] Lỗi khi CriticAgent thực thi cho task {}: {}", request.taskId(), e.getMessage(), e);
            return AgentResult.failure(request.taskId(), getAgentType(), "Lỗi CriticAgent: " + e.getMessage());
        }
    }
}
