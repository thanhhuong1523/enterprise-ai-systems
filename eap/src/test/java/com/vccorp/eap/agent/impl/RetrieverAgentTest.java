package com.vccorp.eap.agent.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vccorp.eap.agent.dto.AgentRequest;
import com.vccorp.eap.agent.dto.AgentResult;
import com.vccorp.eap.dto.document.ChunkResultDto;
import com.vccorp.eap.dto.search.RagChatResponse;
import com.vccorp.eap.mcp.orchestrator.ToolDispatcher;
import com.vccorp.eap.mcp.registry.ToolCatalogRegistry;
import com.vccorp.eap.mcp.resilience.ResilienceEngineFacade;
import com.vccorp.eap.service.helper.LlmClient;
import com.vccorp.eap.service.search.RetrievalService;
import com.vccorp.eap.enums.Role;
import com.vccorp.eap.model.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class RetrieverAgentTest {

    @Mock
    private LlmClient llmClient;

    @Mock
    private RetrievalService retrievalService;

    @Mock
    private ResilienceEngineFacade resilienceEngine;

    @Mock
    private ToolDispatcher toolDispatcher;

    @Mock
    private ToolCatalogRegistry toolCatalogRegistry;

    private ObjectMapper objectMapper = new ObjectMapper();

    @TempDir
    Path tempStorage;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(toolCatalogRegistry.buildToolListForPrompt()).thenReturn(
                "1. searchDocuments: Tra cứu RAG\n2. getDocumentByTitle: Tra cứu theo tiêu đề\n3. listDepartments: Xem phòng ban");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testRetriever_RoutesToRagSearchDocuments_AndCompletes() {
        RetrieverAgent agent = new RetrieverAgent(
                llmClient,
                retrievalService,
                resilienceEngine,
                objectMapper,
                toolDispatcher,
                toolCatalogRegistry,
                tempStorage.toString(),
                4
        );

        // Turn 1: LLM quyết định gọi searchDocuments (RAG)
        when(llmClient.callLlmText(contains("[LƯỢT 1/4]"), anyString(), anyLong()))
                .thenReturn("{\"action\": \"searchDocuments\", \"action_input\": {\"query\": \"quy chế làm việc\"}}");
        when(resilienceEngine.parseAndRecover(contains("searchDocuments")))
                .thenReturn(Map.of("action", "searchDocuments", "action_input", Map.of("query", "quy chế làm việc")));

        // Giả lập toolDispatcher trả về RagChatResponse
        ChunkResultDto chunk = new ChunkResultDto(
                "Nội dung quy chế giờ làm việc từ 8h30 đến 17h30",
                0.95,
                "Quy chế 2026",
                "DOC-QC-2026",
                Map.of(),
                1,
                "[Quy chế 2026, Trang 1]"
        );
        RagChatResponse ragResponse = new RagChatResponse("Tìm thấy quy chế", List.of(chunk));
        when(toolDispatcher.executeTool(eq("searchDocuments"), anyMap())).thenReturn(ragResponse);

        // Turn 2: LLM nhận được kết quả và quyết định FINAL_ANSWER
        when(llmClient.callLlmText(contains("[LƯỢT 2/4]"), anyString(), anyLong()))
                .thenReturn("{\"action\": \"FINAL_ANSWER\", \"content\": \"# TÀI LIỆU TRA CỨU\\n\\nGiờ làm việc 8h30-17h30\", \"accepted\": true, \"nextAction\": \"PASS\"}");
        when(resilienceEngine.parseAndRecover(contains("FINAL_ANSWER")))
                .thenReturn(Map.of(
                        "action", "FINAL_ANSWER",
                        "content", "# TÀI LIỆU TRA CỨU\n\nGiờ làm việc 8h30-17h30",
                        "accepted", true,
                        "nextAction", "PASS"
                ));

        AgentRequest request = new AgentRequest("task-mcp-01", "Nghiên cứu giờ làm việc", "Đề cương: Tìm hiểu giờ làm việc");
        AgentResult result = agent.execute(request);

        assertThat(result).isNotNull();
        assertThat(result.accepted()).isTrue();
        assertThat(result.content()).contains("Giờ làm việc 8h30-17h30");
        assertThat(result.error()).isNull();

        // Xác minh toolDispatcher được gọi đúng công cụ RAG
        verify(toolDispatcher, times(1)).executeTool(eq("searchDocuments"), eq(Map.of("query", "quy chế làm việc")));
        verify(toolCatalogRegistry, times(1)).buildToolListForPrompt();
    }

    @Test
    void testRetriever_RoutesToMcpTools_GetDocumentByTitle() {
        RetrieverAgent agent = new RetrieverAgent(
                llmClient,
                retrievalService,
                resilienceEngine,
                objectMapper,
                toolDispatcher,
                toolCatalogRegistry,
                tempStorage.toString(),
                4
        );

        // Turn 1: LLM quyết định gọi MCP tool getDocumentByTitle
        when(llmClient.callLlmText(contains("[LƯỢT 1/4]"), anyString(), anyLong()))
                .thenReturn("{\"action\": \"getDocumentByTitle\", \"action_input\": {\"title\": \"Nội quy lao động 2026\"}}");
        when(resilienceEngine.parseAndRecover(contains("getDocumentByTitle")))
                .thenReturn(Map.of("action", "getDocumentByTitle", "action_input", Map.of("title", "Nội quy lao động 2026")));

        when(toolDispatcher.executeTool(eq("getDocumentByTitle"), anyMap()))
                .thenReturn("{\"id\": \"doc-uuid-123\", \"title\": \"Nội quy lao động 2026\", \"status\": \"ACTIVE\"}");

        // Turn 2: LLM hoàn tất
        when(llmClient.callLlmText(contains("[LƯỢT 2/4]"), anyString(), anyLong()))
                .thenReturn("{\"action\": \"FINAL_ANSWER\", \"content\": \"# TÀI LIỆU TRA CỨU\\n\\nĐã xác thực Nội quy lao động mã doc-uuid-123\", \"accepted\": true, \"nextAction\": \"PASS\"}");
        when(resilienceEngine.parseAndRecover(contains("doc-uuid-123")))
                .thenReturn(Map.of(
                        "action", "FINAL_ANSWER",
                        "content", "# TÀI LIỆU TRA CỨU\n\nĐã xác thực Nội quy lao động mã doc-uuid-123",
                        "accepted", true,
                        "nextAction", "PASS"
                ));

        AgentRequest request = new AgentRequest("task-mcp-02", "Tra cứu văn bản nội quy", "Đề cương: Tìm văn bản Nội quy lao động");
        AgentResult result = agent.execute(request);

        assertThat(result).isNotNull();
        assertThat(result.content()).contains("doc-uuid-123");
        verify(toolDispatcher, times(1)).executeTool(eq("getDocumentByTitle"), eq(Map.of("title", "Nội quy lao động 2026")));
    }

    @Test
    void testRetriever_FallbacksToRetrievalService_WhenToolDispatcherIsNull_AndChunksExist() {
        User mockUser = new User();
        mockUser.setUsername("testuser");
        mockUser.setRole(Role.ROLE_EMPLOYEE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(mockUser, null, List.of())
        );

        // Khởi tạo không có ToolDispatcher và ToolCatalogRegistry
        RetrieverAgent agent = new RetrieverAgent(
                llmClient,
                retrievalService,
                resilienceEngine,
                objectMapper,
                tempStorage.toString()
        );

        ChunkResultDto chunk = new ChunkResultDto(
                "Nội dung quy định nội bộ",
                0.92,
                "Quy định 2026",
                "DOC-001",
                Map.of(),
                1,
                "[Quy định 2026]"
        );
        when(retrievalService.search(any(), any())).thenReturn(
                new RagChatResponse("Kết quả RAG trực tiếp", List.of(chunk)));

        when(llmClient.callLlmText(anyString(), anyString(), anyLong()))
                .thenReturn("{\"content\": \"# TÀI LIỆU DỰ PHÒNG\", \"accepted\": true, \"nextAction\": \"PASS\"}");
        when(resilienceEngine.parseAndRecover(anyString()))
                .thenReturn(Map.of("content", "# TÀI LIỆU DỰ PHÒNG", "accepted", true, "nextAction", "PASS"));

        AgentRequest request = new AgentRequest("task-fallback-01", "Câu hỏi kiểm tra", "Input đề cương");
        AgentResult result = agent.execute(request);

        assertThat(result).isNotNull();
        assertThat(result.hasData()).isTrue();
        assertThat(result.content()).isEqualTo("# TÀI LIỆU DỰ PHÒNG");
        verifyNoInteractions(toolDispatcher);
    }

    @Test
    void testRetriever_WhenNoChunksFound_ReturnsNoDataFound() {
        // Khi không tìm thấy chunk nào từ RetrievalService -> Bắt buộc trả về NO_DATA_FOUND, hasData = false
        RetrieverAgent agent = new RetrieverAgent(
                llmClient,
                retrievalService,
                resilienceEngine,
                objectMapper,
                tempStorage.toString()
        );

        when(retrievalService.search(any(), any())).thenReturn(
                new RagChatResponse("Không tìm thấy", Collections.emptyList()));

        AgentRequest request = new AgentRequest("task-fallback-nodata", "Câu hỏi không có dữ liệu", "Input đề cương");
        AgentResult result = agent.execute(request);

        assertThat(result).isNotNull();
        assertThat(result.hasData()).isFalse();
        assertThat(result.content()).contains("NO_DATA_FOUND");
        verifyNoInteractions(llmClient);
    }
}
