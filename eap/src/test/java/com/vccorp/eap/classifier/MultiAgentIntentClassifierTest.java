package com.vccorp.eap.classifier;

import com.vccorp.eap.service.helper.LlmClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MultiAgentIntentClassifierTest {

    @Mock
    private LlmClient llmClient;

    @InjectMocks
    private MultiAgentIntentClassifier intentClassifier;

    @Test
    @DisplayName("TC-TEST-01: Phân loại câu lệnh nghiên cứu chính sách phức tạp sang DEEP_RESEARCH")
    void testIntentClassifierDeepResearch() {
        when(llmClient.callLlmText(anyString(), anyString(), anyLong()))
                .thenReturn("DEEP_RESEARCH");

        String prompt = "Hãy nghiên cứu và lập báo cáo chi tiết về quy chế đào tạo nhân sự mới năm 2026, đối chiếu với quy định cũ.";
        boolean result = intentClassifier.isDeepResearch(prompt);

        assertTrue(result, "Yêu cầu nghiên cứu chuyên sâu phải trả về true");
    }

    @Test
    @DisplayName("TC-TEST-02: Phân loại câu hỏi tra cứu đơn giản sang STANDARD")
    void testIntentClassifierStandardQuestion() {
        when(llmClient.callLlmText(anyString(), anyString(), anyLong()))
                .thenReturn("STANDARD");

        String prompt = "Phòng Hành chính Nhân sự nằm ở tầng mấy?";
        boolean result = intentClassifier.isDeepResearch(prompt);

        assertFalse(result, "Yêu cầu tra cứu đơn giản phải trả về false");
    }

    @Test
    @DisplayName("Phân loại an toàn: Khi prompt rỗng hoặc null trả về false")
    void testIntentClassifierEmptyPrompt() {
        assertFalse(intentClassifier.isDeepResearch(null));
        assertFalse(intentClassifier.isDeepResearch("   "));
    }

    @Test
    @DisplayName("Phân loại an toàn: Khi LLM gặp ngoại lệ tự động fallback về false")
    void testIntentClassifierFallbackOnException() {
        when(llmClient.callLlmText(anyString(), anyString(), anyLong()))
                .thenThrow(new RuntimeException("LLM connection timeout"));

        assertFalse(intentClassifier.isDeepResearch("Nghiên cứu chính sách bảo hiểm"));
    }
}
