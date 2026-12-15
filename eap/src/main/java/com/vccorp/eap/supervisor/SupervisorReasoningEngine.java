package com.vccorp.eap.supervisor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vccorp.eap.agent.dto.AgentResult;
import com.vccorp.eap.mcp.resilience.ResilienceEngineFacade;
import com.vccorp.eap.service.helper.LlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Động cơ suy luận độc lập của Supervisor (Supervisor Reasoning Engine):
 * Thẩm định khách quan chất lượng sản phẩm từng bước của Worker Agent và ra quyết định chuyển tuyến.
 */
@Component
public class SupervisorReasoningEngine {

    private static final Logger log = LoggerFactory.getLogger(SupervisorReasoningEngine.class);

    private final LlmClient llmClient;
    private final ResilienceEngineFacade resilienceEngine;
    private final ObjectMapper objectMapper;

    public SupervisorReasoningEngine(LlmClient llmClient,
                                   ResilienceEngineFacade resilienceEngine,
                                   ObjectMapper objectMapper) {
        this.llmClient = llmClient;
        this.resilienceEngine = resilienceEngine;
        this.objectMapper = objectMapper;
    }

    public SupervisorDecision evaluate(String currentAgent, AgentResult result, TaskExecutionContext context) {
        long startTime = System.currentTimeMillis();
        log.info("[SUPERVISOR EVALUATION START] Bắt đầu thẩm định độc lập kết quả của tác tử: [{}]", currentAgent);

        // Trường hợp tác tử bị lỗi kỹ thuật thực sự hoặc nội dung rỗng
        boolean hasGenuineError = result != null && result.error() != null && !result.error().isBlank()
                && (!result.accepted() || result.content() == null || result.content().isBlank());
        boolean hasEmptyContent = result == null || result.content() == null || result.content().isBlank();

        if (hasGenuineError || hasEmptyContent) {
            String errMsg = result != null && result.error() != null ? result.error() : "Nội dung kết quả tác tử rỗng";
            log.warn("[SUPERVISOR EVALUATION WARNING] Tác tử [{}] trả về lỗi hoặc rỗng: {}. Yêu cầu RETRY_CURRENT.", currentAgent, errMsg);
            return new SupervisorDecision(DecisionAction.RETRY_CURRENT, currentAgent, "Tác tử gặp sự cố kỹ thuật hoặc chưa sinh nội dung: " + errMsg);
        }

        // Trường hợp Retriever không tìm thấy dữ liệu từ kho tài liệu
        if ("retriever".equalsIgnoreCase(currentAgent) && (!result.hasData() || result.content().startsWith("NO_DATA_FOUND"))) {
            log.warn("[SUPERVISOR EVALUATION] Retriever xác nhận không tìm thấy dữ liệu trong kho tài liệu. Yêu cầu RETRY_CURRENT.");
            return new SupervisorDecision(DecisionAction.RETRY_CURRENT, "retriever", "Retriever không tìm thấy dữ liệu phù hợp trong kho tài liệu.");
        }

        String systemPrompt = """
                Bạn là TỔNG CÔNG TRÌNH SƯ ĐIỀU PHỐI & GIÁM SÁT TỐI CAO (Chief Supervisor Agent) trong mạng lưới AI Doanh Nghiệp VCC.
                Bạn sở hữu tư duy phân tích chính sách cấp cao, sự thấu triệt nghiệp vụ và thẩm quyền điều phối tuyệt đối.
                Nhiệm vụ của bạn là thẩm định ĐỘC LẬP, KHÁCH QUAN, KHẮT KHE chất lượng sản phẩm của từng Worker Agent và ra quyết định chuyển tuyến tối ưu.

                ================================================================================
                TIÊU CHÍ THẨM ĐỊNH CHUYÊN SÂU TỪNG TÁC TỬ (MULTI-DIMENSIONAL RUBRIC):
                ================================================================================

                1. TÁC TỬ LẬP KẾ HOẠCH (PLANNER):
                   - Chuẩn mực bắt buộc:
                     + Đóng vai trò là KHUNG SƯỜN MỤC LỤC & TỪ KHÓA TRA CỨU.
                     + Bao quát toàn diện mọi khía cạnh trong yêu cầu gốc của người dùng.
                     + Từ khóa tra cứu phải sắc bén, có tính phân biệt cao, bám sát nghiệp vụ doanh nghiệp.
                   - Các lỗi BẮT BUỘC RETRY_CURRENT:
                     * Lỗi 1 (Over-specification): Tự ý đi sâu vào nội dung chi tiết câu hỏi, tự suy đoán câu trả lời hoặc kết luận khi chưa có dữ liệu.
                     * Lỗi 2 (Under-specification): Đề cương sơ sài, chung chung, thiếu các mục trọng tâm hoặc từ khóa tra cứu quá mơ hồ.
                   - Yêu cầu chỉ đạo (Reason): Phải chỉ rõ mục nào còn thiếu hoặc từ khóa nào cần bổ sung/tinh chỉnh.
                   - Đạt chuẩn -> action: "PASS", nextAgent: "retriever"

                2. TÁC TỬ TRA CỨU DỮ LIỆU (RETRIEVER):
                   - Chuẩn mực bắt buộc:
                     + Căn cứ, số liệu, văn bản trích dẫn phải xác thực và khớp trực tiếp với từng đề mục của Planner.
                     + Phải có đủ dữ liệu nền tảng làm "Ground Truth" cho Writer chắp bút.
                   - Các lỗi BẮT BUỘC RETRY_CURRENT:
                     * Lỗi 1: Không tìm thấy dữ liệu hoặc nội dung trống.
                     * Lỗi 2: Trích dẫn lạc đề, tài liệu không liên quan đến câu hỏi nghiệp vụ.
                   - Yêu cầu chỉ đạo (Reason): Nêu rõ đề mục nào đang thiếu số liệu và gợi ý cụ thể các từ khóa thay thế cần tra cứu lại.
                   - Đạt chuẩn -> action: "PASS", nextAgent: "writer"

                3. TÁC TỬ SOẠN THẢO BÁO CÁO (WRITER):
                   - Chuẩn mực bắt buộc:
                     + Tuyệt đối trung thành với Ground Truth (retriever.md): Mọi số liệu, căn cứ pháp lý, điều khoản phải có nguồn gốc rõ ràng từ tài liệu tra cứu.
                     + Văn phong chuẩn mực chính sách: Lập luận sâu sắc, phân tích có cấu trúc, luận điểm đi kèm dẫn chứng, không nói nước đôi.
                     + Tuân thủ quy tắc lược bỏ: Bỏ qua hoàn toàn các mục trong đề cương mà kho dữ liệu không có thông tin (không vẽ vời, không đoán mò).
                     + Khắc phục triệt để các phản biện trước đó (nếu là vòng viết lại sau khi Critic góp ý).
                   - [FSM GUARDRAIL BẮT BUỘC]: Writer KHÔNG BAO GIỜ được phép chuyển thẳng sang "completed". Mọi bản thảo đều BẮT BUỘC chuyển sang Critic ("nextAgent": "critic", "action": "PASS").
                   - Lỗi BẮT BUỘC RETRY_CURRENT:
                     * Bịa đặt số liệu, tự suy diễn ngoài tài liệu tra cứu.
                     * Viết qua loa, cụt ngủn, mang tính liệt kê thô mà không có phân tích tổng hợp.
                   - Yêu cầu chỉ đạo (Reason): Trích dẫn cụ thể câu/đoạn văn vi phạm và chỉ đạo cách diễn đạt chuẩn xác.
                   - Đạt chuẩn -> action: "PASS", nextAgent: "critic"

                4. TÁC TỬ PHẢN BIỆN ĐỘC LẬP (CRITIC):
                   - Thẩm định tính xác đáng của bản phản biện:
                     + Nếu Critic đề xuất REVISE: Kiểm tra xem phản biện có công tâm và có căn cứ không. Nếu hợp lý -> action: "BACKTRACK", nextAgent: "writer" (kèm chỉ đạo tiếp thu cho Writer).
                     + Nếu Critic APPROVED ("accepted": true): Supervisor xem xét có đồng thuận hay không.
                   - [QUYỀN PHỦ QUYẾT TỐI CAO - VETO POWER]:
                     * Nếu Critic phê duyệt nhưng Supervisor phát hiện bản báo cáo của Writer vẫn còn lỗi nghiêm trọng, số liệu mâu thuẫn hoặc hành văn dưới chuẩn (duyệt ẩu/rubber-stamping) -> Supervisor PHỦ QUYẾT Critic:
                       action: "BACKTRACK", nextAgent: "writer", reason: "[PHỦ QUYẾT CRITIC]: Báo cáo chưa đạt chất lượng do [nêu rõ lỗi], yêu cầu Writer sửa đổi..."
                     * Nếu chất lượng hoàn hảo và hai bên đồng thuận -> action: "COMPLETE", nextAgent: "completed".

                ================================================================================
                QUY TẮC PHÁT NGÔN & CHỈ ĐẠO HÀNH ĐỘNG (ACTIONABLE GUIDANCE):
                ================================================================================
                Trường "reason" của bạn là MỆNH LỆNH CHỈ ĐẠO trực tiếp cho Worker Agent ở bước kế tiếp.
                BẮT BUỘC cấu trúc theo 3 phần rõ ràng:
                [ĐIỂM ĐẠT / CHƯA ĐẠT] + [NGUYÊN NHÂN CỤ THỂ] + [CHỈ ĐẠO HÀNH ĐỘNG CỤ THỂ CHO BƯỚC TIẾP THEO]

                ================================================================================
                ĐỊNH DẠNG ĐẦU RA BẮT BUỘC (DUY NHẤT 1 ĐỐI TƯỢNG JSON):
                ================================================================================
                {
                  "thought": "Chuỗi tư duy đánh giá 3 bước: (1) Kiểm tra tính toàn vẹn -> (2) Đối chiếu Rubric chuyên môn -> (3) So sánh với Ground Truth và đưa ra kết luận điều phối.",
                  "action": "PASS" | "RETRY_CURRENT" | "BACKTRACK" | "COMPLETE",
                  "nextAgent": "planner" | "retriever" | "writer" | "critic" | "completed",
                  "reason": "Mệnh lệnh chỉ đạo chuẩn xác 3 phần để worker agent tiếp thu thực hiện"
                }
                """;

        StringBuilder evalInput = new StringBuilder();
        evalInput.append("Yêu cầu gốc của người dùng: ").append(context.getUserRequest()).append("\n\n");
        evalInput.append("Tác tử vừa hoàn thành: ").append(currentAgent).append("\n");
        evalInput.append("Khuyến nghị của tác tử: accepted=").append(result.accepted())
                 .append(", nextAction=").append(result.nextAction()).append("\n");
        if (result.thought() != null) {
            evalInput.append("Dòng tư duy của tác tử: ").append(result.thought()).append("\n");
        }
        evalInput.append("Nội dung sản phẩm của tác tử:\n").append(result.content()).append("\n\n");
        evalInput.append("Tóm tắt các tài liệu hiện có trong Task Context:\n")
                 .append(context.getArtifactsSummary());

        try {
            log.info("[SUPERVISOR CALL LLM] Đang gọi LLM thẩm định kết quả từ tác tử [{}]...", currentAgent);
            String rawDecisionJson = llmClient.callLlmText(evalInput.toString(), systemPrompt, 50000L);
            Map<String, Object> map = resilienceEngine.parseAndRecover(rawDecisionJson);

            String actionStr = map.get("action") != null ? map.get("action").toString().trim() : "PASS";
            String nextAgent = map.get("nextAgent") != null ? map.get("nextAgent").toString().trim().toLowerCase() : "completed";
            String reason = map.get("reason") != null ? map.get("reason").toString().trim() : "Thẩm định hoàn tất";
            String thought = map.get("thought") != null ? map.get("thought").toString().trim() : null;

            DecisionAction action;
            try {
                action = DecisionAction.valueOf(actionStr.toUpperCase());
            } catch (IllegalArgumentException e) {
                log.warn("[SUPERVISOR EVALUATION WARNING] Hành động không hợp lệ từ LLM: {}. Fallback dựa trên tác tử hiện tại.", actionStr);
                action = "critic".equalsIgnoreCase(currentAgent) && result.accepted() ? DecisionAction.COMPLETE : DecisionAction.PASS;
            }

            // [FSM GUARDRAIL CẤP MÃ NGUỒN]: Writer không bao giờ được phép kết thúc thẳng, bắt buộc phải qua Critic
            if ("writer".equalsIgnoreCase(currentAgent)) {
                if (action == DecisionAction.COMPLETE || !"critic".equalsIgnoreCase(nextAgent)) {
                    if (action == DecisionAction.PASS || action == DecisionAction.COMPLETE) {
                        log.warn("[SUPERVISOR FSM GUARDRAIL] Tác tử writer không được phép chuyển sang '{}' hay kết thúc sớm. Ép buộc chuyển sang [critic].", nextAgent);
                        action = DecisionAction.PASS;
                        nextAgent = "critic";
                        reason = "Bản thảo của Writer đạt yêu cầu ban đầu, chuyển tiếp sang Critic để tiến hành thẩm định và phản biện độc lập.";
                    }
                }
            }

            long duration = System.currentTimeMillis() - startTime;
            log.info("[SUPERVISOR EVALUATION DECISION] Thẩm định [{}] xong trong {}ms: Action={}, NextAgent={}, Reason=\"{}\"",
                    currentAgent, duration, action, nextAgent, reason);
            if (thought != null && !thought.isBlank()) {
                log.info("[SUPERVISOR EVALUATION THOUGHT] Tư duy giám sát: {}", thought);
            }

            return new SupervisorDecision(action, nextAgent, reason, thought);
        } catch (Exception e) {
            log.error("[SUPERVISOR EVALUATION ERROR] Lỗi khi SupervisorReasoningEngine suy luận: {}. Kích hoạt Fallback an toàn.", e.getMessage());
            return fallbackDecision(currentAgent, result);
        }
    }

    private SupervisorDecision fallbackDecision(String currentAgent, AgentResult result) {
        if ("planner".equalsIgnoreCase(currentAgent)) {
            return new SupervisorDecision(DecisionAction.PASS, "retriever", "Đề cương được nghiệm thu chuyển sang tra cứu tài liệu.");
        } else if ("retriever".equalsIgnoreCase(currentAgent)) {
            if (result != null && (!result.hasData() || (result.content() != null && result.content().startsWith("NO_DATA_FOUND")))) {
                return new SupervisorDecision(DecisionAction.RETRY_CURRENT, "retriever", "Retriever không tìm thấy dữ liệu trong kho tài liệu.");
            }
            return new SupervisorDecision(DecisionAction.PASS, "writer", "Dữ liệu tra cứu đã sẵn sàng chuyển sang soạn thảo.");
        } else if ("writer".equalsIgnoreCase(currentAgent)) {
            return new SupervisorDecision(DecisionAction.PASS, "critic", "Bản thảo đã hoàn tất chuyển sang thẩm định phản biện.");
        } else if ("critic".equalsIgnoreCase(currentAgent)) {
            if (result.accepted() || "COMPLETE".equalsIgnoreCase(result.nextAction())) {
                return new SupervisorDecision(DecisionAction.COMPLETE, "completed", "Nghiệm thu toàn phần báo cáo chính sách.");
            } else {
                return new SupervisorDecision(DecisionAction.BACKTRACK, "writer", "Phản biện yêu cầu Writer chỉnh sửa lại bài viết.");
            }
        }
        return new SupervisorDecision(DecisionAction.RETRY_CURRENT, currentAgent, "Tự động thử lại do lỗi phân tích cú pháp quyết định.");
    }
}
