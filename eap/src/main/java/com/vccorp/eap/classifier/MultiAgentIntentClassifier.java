package com.vccorp.eap.classifier;

import com.vccorp.eap.service.helper.LlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Bộ Phân Loại Ý Định Thông Minh (Multi-Agent Intent Classifier):
 * Phân tích ngữ nghĩa câu lệnh để định tuyến sang phân hệ Đa tác tử (DEEP_RESEARCH)
 * hoặc giữ nguyên luồng tra cứu/công cụ đơn lẻ (STANDARD).
 */
@Component
public class MultiAgentIntentClassifier {

    private static final Logger log = LoggerFactory.getLogger(MultiAgentIntentClassifier.class);

    private final LlmClient llmClient;

    public MultiAgentIntentClassifier(LlmClient llmClient) {
        this.llmClient = llmClient;
    }

    /**
     * Xác định xem yêu cầu của người dùng có phải là nghiên cứu sâu / soạn thảo báo cáo phức tạp hay không.
     */
    public boolean isDeepResearch(String userPrompt) {
        if (userPrompt == null || userPrompt.trim().isEmpty()) {
            return false;
        }

        String systemPrompt = """
                Bạn là Bộ Phân Loại Ý Định (Intent Classifier) của Nền tảng AI VCC.
                Nhiệm vụ của bạn là phân loại câu lệnh của người dùng vào một trong hai nhóm:
                1. "DEEP_RESEARCH": Các yêu cầu nghiên cứu chuyên sâu, tổng hợp chính sách phức tạp, đối chiếu so sánh quy chế nhiều điều khoản, lập đề án hoặc soạn thảo báo cáo chi tiết có phản biện.
                2. "STANDARD": Các câu hỏi tra cứu thông tin nhanh, hỏi đáp đơn giản về văn bản, tra cứu phòng ban, người dùng hoặc thao tác công cụ thông thường.

                CHỈ TRẢ VỀ DUY NHẤT MỘT TỪ: "DEEP_RESEARCH" hoặc "STANDARD". Tuyệt đối không giải thích thêm.
                """;

        try {
            String response = llmClient.callLlmText(userPrompt, systemPrompt, 10000L);
            if (response != null) {
                String normalized = response.trim().toUpperCase();
                boolean isDeep = normalized.contains("DEEP_RESEARCH");
                log.info("Phân loại ý định cho prompt '{}': {} (raw: {})",
                        userPrompt.length() > 50 ? userPrompt.substring(0, 50) + "..." : userPrompt,
                        isDeep ? "DEEP_RESEARCH" : "STANDARD",
                        normalized);
                return isDeep;
            }
        } catch (Exception e) {
            log.warn("Không thể phân loại ý định qua LLM: {}. Fallback về STANDARD.", e.getMessage());
        }

        return false;
    }
}
