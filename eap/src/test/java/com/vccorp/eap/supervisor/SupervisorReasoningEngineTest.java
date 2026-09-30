package com.vccorp.eap.supervisor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vccorp.eap.agent.dto.AgentResult;
import com.vccorp.eap.mcp.resilience.ResilienceEngineFacade;
import com.vccorp.eap.service.helper.LlmClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupervisorReasoningEngineTest {

    @Mock
    private LlmClient llmClient;

    @Mock
    private ResilienceEngineFacade resilienceEngine;

    private ObjectMapper objectMapper;
    private SupervisorReasoningEngine reasoningEngine;

    @TempDir
    Path tempDir;

    private TaskExecutionContext context;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        reasoningEngine = new SupervisorReasoningEngine(llmClient, resilienceEngine, objectMapper);
        context = new TaskExecutionContext("task-eval-01", "Soạn thảo chính sách", tempDir);
    }

    @Test
    @DisplayName("evaluate trả về RETRY_CURRENT ngay lập tức khi AgentResult có lỗi kỹ thuật mà không gọi LLM")
    void testEvaluateTechnicalFailureReturnsRetryImmediately() {
        AgentResult failedResult = AgentResult.failure("task-eval-01", "planner", "Lỗi kết nối cơ sở dữ liệu");

        SupervisorDecision decision = reasoningEngine.evaluate("planner", failedResult, context);

        assertThat(decision.action()).isEqualTo(DecisionAction.RETRY_CURRENT);
        assertThat(decision.nextAgent()).isEqualTo("planner");
        assertThat(decision.reason()).contains("Lỗi kết nối cơ sở dữ liệu");
        verifyNoInteractions(llmClient);
    }

    @Test
    @DisplayName("evaluate thẩm định thành công khi LLM trả về JSON hợp lệ")
    void testEvaluateSuccessWithValidJson() {
        AgentResult agentResult = new AgentResult("task-eval-01", "planner", true, "Đề cương nghiên cứu chi tiết...", "PASS", null, "Tư duy tốt");

        String mockLlmJson = "{\"action\":\"PASS\",\"nextAgent\":\"retriever\",\"reason\":\"Đề cương đạt chuẩn\",\"thought\":\"Phân tích hợp lý\"}";
        when(llmClient.callLlmText(anyString(), anyString(), anyLong())).thenReturn(mockLlmJson);
        when(resilienceEngine.parseAndRecover(mockLlmJson)).thenReturn(Map.of(
                "action", "PASS",
                "nextAgent", "retriever",
                "reason", "Đề cương đạt chuẩn",
                "thought", "Phân tích hợp lý"
        ));

        SupervisorDecision decision = reasoningEngine.evaluate("planner", agentResult, context);

        assertThat(decision.action()).isEqualTo(DecisionAction.PASS);
        assertThat(decision.nextAgent()).isEqualTo("retriever");
        assertThat(decision.reason()).isEqualTo("Đề cương đạt chuẩn");
        assertThat(decision.thought()).isEqualTo("Phân tích hợp lý");
    }

    @Test
    @DisplayName("evaluate kích hoạt fallback an toàn khi LLM gặp sự cố")
    void testEvaluateFallbackWhenLlmFails() {
        AgentResult agentResult = new AgentResult("task-eval-01", "retriever", true, "Tài liệu tra cứu...", "PASS", null);
        when(llmClient.callLlmText(anyString(), anyString(), anyLong())).thenThrow(new RuntimeException("LLM Timeout 50s"));

        SupervisorDecision decision = reasoningEngine.evaluate("retriever", agentResult, context);

        // Fallback của retriever là PASS -> writer
        assertThat(decision.action()).isEqualTo(DecisionAction.PASS);
        assertThat(decision.nextAgent()).isEqualTo("writer");
        assertThat(decision.reason()).contains("Dữ liệu tra cứu đã sẵn sàng");
    }

    @Test
    @DisplayName("evaluate fallback cho Critic khi Critic từ chối (REVISE)")
    void testEvaluateFallbackForCriticRejected() {
        AgentResult criticRejected = new AgentResult("task-eval-01", "critic", false, "Chưa đạt điều 3...", "REVISE", null);
        when(llmClient.callLlmText(anyString(), anyString(), anyLong())).thenThrow(new RuntimeException("JSON corrupted"));

        SupervisorDecision decision = reasoningEngine.evaluate("critic", criticRejected, context);

        assertThat(decision.action()).isEqualTo(DecisionAction.BACKTRACK);
        assertThat(decision.nextAgent()).isEqualTo("writer");
        assertThat(decision.reason()).contains("Phản biện yêu cầu Writer chỉnh sửa lại bài viết");
    }

    @Test
    @DisplayName("evaluate fallback cho Critic khi Critic chấp thuận (APPROVED)")
    void testEvaluateFallbackForCriticApproved() {
        AgentResult criticApproved = new AgentResult("task-eval-01", "critic", true, "Đạt chuẩn 100%...", "COMPLETE", null);
        when(llmClient.callLlmText(anyString(), anyString(), anyLong())).thenThrow(new RuntimeException("LLM offline"));

        SupervisorDecision decision = reasoningEngine.evaluate("critic", criticApproved, context);

        assertThat(decision.action()).isEqualTo(DecisionAction.COMPLETE);
        assertThat(decision.nextAgent()).isEqualTo("completed");
        assertThat(decision.reason()).contains("Nghiệm thu toàn phần");
    }

    @Test
    @DisplayName("FSM Guardrail: Writer không bao giờ được phép COMPLETE thẳng hoặc bỏ qua Critic")
    void testFsmGuardrail_WriterCannotSkipCritic() {
        AgentResult writerResult = new AgentResult("task-eval-01", "writer", true, "# Báo cáo đã viết xong", "PASS", null);

        // Giả lập LLM hallucinate ra COMPLETE sang completed sau khi Writer viết xong
        String hallucinatedJson = "{\"action\":\"COMPLETE\",\"nextAgent\":\"completed\",\"reason\":\"Báo cáo quá xuất sắc kết thúc luôn\",\"thought\":\"Không cần qua critic\"}";
        when(llmClient.callLlmText(anyString(), anyString(), anyLong())).thenReturn(hallucinatedJson);
        when(resilienceEngine.parseAndRecover(hallucinatedJson)).thenReturn(Map.of(
                "action", "COMPLETE",
                "nextAgent", "completed",
                "reason", "Báo cáo quá xuất sắc kết thúc luôn"
        ));

        SupervisorDecision decision = reasoningEngine.evaluate("writer", writerResult, context);

        // Guardrail phải ép thành PASS -> critic
        assertThat(decision.action()).isEqualTo(DecisionAction.PASS);
        assertThat(decision.nextAgent()).isEqualTo("critic");
        assertThat(decision.reason()).contains("Critic");
    }
}
