package com.vccorp.eap.agent.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vccorp.eap.agent.WorkerAgent;
import com.vccorp.eap.agent.dto.AgentRequest;
import com.vccorp.eap.agent.dto.AgentResult;
import com.vccorp.eap.dto.document.ChunkResultDto;
import com.vccorp.eap.dto.search.RagChatRequest;
import com.vccorp.eap.dto.search.RagChatResponse;
import com.vccorp.eap.infrastructure.security.SecurityContextHelper;
import com.vccorp.eap.mcp.orchestrator.ToolDispatcher;
import com.vccorp.eap.mcp.registry.ToolCatalogRegistry;
import com.vccorp.eap.mcp.resilience.ResilienceEngineFacade;
import com.vccorp.eap.model.User;
import com.vccorp.eap.service.helper.LlmClient;
import com.vccorp.eap.service.search.RetrievalService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Tác tử Thu Thập Dữ Liệu (Retriever Agent):
 * Tự chủ điều hướng giữa RAG (searchDocuments) và các công cụ MCP chuyên biệt (DocumentTools, DepartmentTools, UserTools...)
 * để tổng hợp căn cứ, trích dẫn xác thực bám sát đề cương nghiên cứu.
 */
@Component("retriever")
public class RetrieverAgent implements WorkerAgent {

    private static final Logger log = LoggerFactory.getLogger(RetrieverAgent.class);

    private final LlmClient llmClient;
    private final RetrievalService retrievalService;
    private final ResilienceEngineFacade resilienceEngine;
    private final ObjectMapper objectMapper;
    private final ToolDispatcher toolDispatcher;
    private final ToolCatalogRegistry toolCatalogRegistry;
    private final Path storageBasePath;
    private final int maxToolTurns;

    @Autowired
    public RetrieverAgent(
            LlmClient llmClient,
            RetrievalService retrievalService,
            ResilienceEngineFacade resilienceEngine,
            ObjectMapper objectMapper,
            @Autowired(required = false) ToolDispatcher toolDispatcher,
            @Autowired(required = false) ToolCatalogRegistry toolCatalogRegistry,
            @Value("${eap.multiagent.storage-base-dir:./eap-storage/tasks}") String storageBasePath,
            @Value("${eap.multiagent.retriever.max-tool-turns:4}") int maxToolTurns) {
        this.llmClient = llmClient;
        this.retrievalService = retrievalService;
        this.resilienceEngine = resilienceEngine;
        this.objectMapper = objectMapper;
        this.toolDispatcher = toolDispatcher;
        this.toolCatalogRegistry = toolCatalogRegistry;
        this.storageBasePath = Paths.get(storageBasePath);
        this.maxToolTurns = maxToolTurns > 0 ? maxToolTurns : 4;
    }

    /**
     * Constructor tương thích ngược cho unit test truyền các tham số cơ bản.
     */
    public RetrieverAgent(
            LlmClient llmClient,
            RetrievalService retrievalService,
            ResilienceEngineFacade resilienceEngine,
            ObjectMapper objectMapper,
            String storageBasePath) {
        this(llmClient, retrievalService, resilienceEngine, objectMapper, null, null, storageBasePath, 4);
    }

    @Override
    public String getAgentType() {
        return "retriever";
    }

    @Override
    public AgentResult execute(AgentRequest request) {
        long startTime = System.currentTimeMillis();
        log.info("[RETRIEVER START] Bắt đầu tra cứu tri thức và căn cứ cho task: {}", request.taskId());

        // Nếu hạ tầng MCP Tool có sẵn (ToolDispatcher & ToolCatalogRegistry) -> Thực hiện vòng lặp điều hướng tự chủ
        if (toolDispatcher != null && toolCatalogRegistry != null) {
            try {
                return executeWithMcpTools(request, startTime);
            } catch (Exception e) {
                log.warn("[RETRIEVER MCP FALLBACK] Vòng lặp công cụ MCP gặp sự cố: {}. Chuyển sang cơ chế tra cứu RAG dự phòng.", e.getMessage());
            }
        } else {
            log.info("[RETRIEVER INFO] ToolDispatcher hoặc ToolCatalogRegistry vắng mặt. Sử dụng cơ chế RAG trực tiếp.");
        }

        // Nhánh Fallback: Tra cứu trực tiếp qua RetrievalService
        return executeDirectRagFallback(request, startTime);
    }

    /**
     * Vòng lặp ReAct tự chủ: LLM tự quyết định gọi công cụ RAG (searchDocuments) hay công cụ MCP theo từng đề mục.
     */
    private AgentResult executeWithMcpTools(AgentRequest request, long startTime) {
        String toolList = toolCatalogRegistry.buildToolListForPrompt();
        log.info("[RETRIEVER MCP] Đã nạp danh mục công cụ cho task: {}", request.taskId());

        String systemPrompt = """
                Bạn là Tác tử Thu Thập Dữ Liệu (Retriever Agent) tự chủ chuyên nghiệp trong mạng lưới đa tác tử của VCC.
                Nhiệm vụ của bạn là tiếp nhận ĐỀ CƯƠNG NGHIÊN CỨU & KẾ HOẠCH THU THẬP THÔNG TIN từ Planner, và sử dụng các CÔNG CỤ ĐƯỢC CẤP QUYỀN (gồm RAG và các công cụ MCP) để thu thập, trích xuất căn cứ xác thực (Ground Truth) nhằm giải đáp trọn vẹn các câu hỏi nghiên cứu của Đề cương.

                DANH SÁCH CÔNG CỤ ĐƯỢC CẤP QUYỀN:
                """ + toolList + """

                NGUYÊN TẮC TỰ CHỦ ĐIỀU HƯỚNG CÔNG CỤ (ROUTING GUIDELINES):
                1. Tự chủ lựa chọn công cụ phù hợp với từng mục thông tin trong đề cương:
                   - Tra cứu RAG (`searchDocuments`): Sử dụng khi cần tìm kiếm nội dung phi cấu trúc, văn bản quy chế, thông tư, chính sách hoặc kiến thức rộng từ kho tài liệu. Hãy truyền query chứa từ khóa trọng tâm của từng câu hỏi nghiên cứu.
                   - Tra cứu MCP Tools đích danh:
                     + Dùng `getDocumentByTitle` khi cần xem nội dung/UUID của tài liệu có tiêu đề cụ thể.
                     + Dùng `listOriginalDocuments` hoặc `listSharedDocuments` khi cần rà soát danh mục tài liệu phòng ban hoặc tài liệu liên kết chia sẻ.
                     + Dùng `listDepartments`, `getDepartmentByName` khi cần tra cứu cơ cấu tổ chức, vai trò, thẩm quyền phòng ban.
                     + Dùng `listUsers`, `getUserByName` khi cần tra cứu nhân sự, chức danh liên quan.
                     + Dùng các external MCP tools tương ứng nếu xuất hiện trong danh sách.
                2. Tích lũy bằng chứng: Ở mỗi lượt, đánh giá các thông tin đã thu thập từ các lượt trước. Nếu còn câu hỏi nghiên cứu nào chưa đủ dữ liệu, tiếp tục gọi công cụ tương ứng để bổ sung.
                3. Tuyệt đối không bịa đặt số liệu: Mọi số liệu, trích dẫn, điều khoản phải lấy từ kết quả thực tế của công cụ. Nếu mục nào chưa có dữ liệu, hãy ghi rõ: "[Chưa có dữ liệu từ tài liệu tra cứu]".
                4. Khi đã thu thập đủ thông tin phục vụ toàn bộ đề cương (hoặc đạt giới hạn số lượt), BẮT BUỘC trả về `action: "FINAL_ANSWER"` kèm toàn văn tài liệu căn cứ trích dẫn Markdown theo cấu trúc đối ứng các mục của đề cương.

                QUY CÁCH PHẢN HỒI (BẮT BUỘC TRẢ VỀ DUY NHẤT 1 ĐỐI TƯỢNG JSON):
                - Khi quyết định gọi công cụ:
                  {
                    "thought": "Lập luận vì sao chọn công cụ này (RAG hay MCP tool) và mục tiêu thông tin cần lấy cho đề cương...",
                    "action": "<tên_công_cụ>",
                    "action_input": { ... }
                  }
                - Khi đã đủ thông tin và tổng hợp kết quả cuối cùng:
                  {
                    "thought": "Đã thu thập đầy đủ căn cứ từ các công cụ, tiến hành tổng hợp theo đề cương...",
                    "action": "FINAL_ANSWER",
                    "content": "# TÀI LIỆU TRA CỨU & CĂN CỨ TRÍCH DẪN XÁC THỰC\\n\\n[Toàn văn báo cáo trích dẫn căn cứ số liệu đối ứng theo từng mục]",
                    "accepted": true,
                    "nextAction": "PASS"
                  }
                """;

        StringBuilder conversationHistory = new StringBuilder();
        conversationHistory.append(request.input());

        boolean anyDataFound = false;
        int turn = 1;
        while (turn <= maxToolTurns) {
            String turnPrompt = conversationHistory.toString() +
                    "\n\n[LƯỢT " + turn + "/" + maxToolTurns + "]: Hãy phân tích thông tin hiện có và đưa ra bước xử lý tiếp theo bằng JSON (gọi công cụ hoặc FINAL_ANSWER):";

            log.info("[RETRIEVER MCP TURN] Bắt đầu lượt {}/{} cho task: {}", turn, maxToolTurns, request.taskId());
            String rawJson = llmClient.callLlmText(turnPrompt, systemPrompt, 50000L);
            Map<String, Object> parsed = resilienceEngine.parseAndRecover(rawJson);

            String thought = parsed.get("thought") != null ? parsed.get("thought").toString().trim() : null;
            if (thought != null && !thought.isEmpty()) {
                log.info("[RETRIEVER REASONING] Lượt {}: {}", turn, thought);
            }

            String action = parsed.get("action") != null ? parsed.get("action").toString().trim() : null;
            if (action == null && parsed.containsKey("tool")) {
                action = parsed.get("tool").toString().trim();
            }

            // Nếu LLM quyết định FINAL_ANSWER hoặc không gọi tool
            if (action == null || "FINAL_ANSWER".equalsIgnoreCase(action)) {
                String content = parsed.get("content") != null ? parsed.get("content").toString().trim()
                        : (parsed.get("final_answer") != null ? parsed.get("final_answer").toString().trim() : "");
                if (!anyDataFound) {
                    log.warn("[RETRIEVER FINAL_ANSWER BUT NO DATA] Kết thúc nhưng không có công cụ nào trả về dữ liệu cho task: {}", request.taskId());
                    return buildAndPersistNoDataResult(request.taskId(), thought, startTime);
                }
                log.info("[RETRIEVER COMPLETE] Lượt {}: Hoàn thành thu thập dữ liệu với FINAL_ANSWER cho task: {}", turn, request.taskId());
                return buildAndPersistResult(request.taskId(), content, thought, startTime);
            }

            // Gọi công cụ MCP
            @SuppressWarnings("unchecked")
            Map<String, Object> actionInput = (Map<String, Object>) (parsed.get("action_input") instanceof Map
                    ? parsed.get("action_input")
                    : (parsed.get("parameters") instanceof Map ? parsed.get("parameters") : Map.of()));

            log.info("[RETRIEVER ROUTING] Lượt {}/{}: Tác tử tự quyết định gọi công cụ '{}' với input: {}",
                    turn, maxToolTurns, action, actionInput);

            Object toolResult;
            try {
                toolResult = toolDispatcher.executeTool(action, actionInput);
                if (isToolResultNotEmpty(toolResult)) {
                    anyDataFound = true;
                }
            } catch (Exception ex) {
                log.warn("[RETRIEVER TOOL WARNING] Gọi công cụ '{}' gặp lỗi: {}", action, ex.getMessage());
                toolResult = "Lỗi khi thực thi công cụ: " + ex.getMessage();
            }

            String formattedResult = formatToolResult(toolResult);
            conversationHistory.append("\n\n--- KẾT QUẢ TỪ CÔNG CỤ '").append(action).append("' (Lượt ").append(turn).append(") ---\n")
                    .append(formattedResult);

            turn++;
        }

        // Khi chạm maxToolTurns mà chưa FINAL_ANSWER: Kiểm tra xem đã có dữ liệu thực tế nào chưa
        if (!anyDataFound) {
            log.warn("[RETRIEVER REACH MAX TURNS NO DATA] Đã đạt tối đa {} lượt nhưng không tìm thấy dữ liệu cho task: {}", maxToolTurns, request.taskId());
            return buildAndPersistNoDataResult(request.taskId(), "Không tìm thấy dữ liệu sau " + maxToolTurns + " lượt tra cứu", startTime);
        }

        log.info("[RETRIEVER REACH MAX TURNS] Đã đạt tối đa {} lượt gọi công cụ. Yêu cầu LLM tổng hợp FINAL_ANSWER cho task: {}",
                maxToolTurns, request.taskId());
        String finalPrompt = conversationHistory.toString() +
                "\n\nĐã hoàn thành các lượt tra cứu công cụ. Dựa trên toàn bộ kết quả tra cứu ở trên, hãy tổng hợp BẢN DỮ LIỆU CĂN CỨ VÀ TRÍCH DẪN XÁC THỰC hoàn chỉnh dạng JSON với action: 'FINAL_ANSWER':";

        String rawFinalJson = llmClient.callLlmText(finalPrompt, systemPrompt, 50000L);
        Map<String, Object> finalParsed = resilienceEngine.parseAndRecover(rawFinalJson);
        String finalContent = finalParsed.get("content") != null ? finalParsed.get("content").toString().trim()
                : (finalParsed.get("final_answer") != null ? finalParsed.get("final_answer").toString().trim() : "");
        String finalThought = finalParsed.get("thought") != null ? finalParsed.get("thought").toString().trim() : "Tổng hợp sau max turns";

        return buildAndPersistResult(request.taskId(), finalContent, finalThought, startTime);
    }

    /**
     * Nhánh Fallback: Tra cứu cơ bản bằng RetrievalService khi ToolDispatcher không khả dụng.
     */
    private AgentResult executeDirectRagFallback(AgentRequest request, long startTime) {
        User currentUser = SecurityContextHelper.getCurrentUserOrNull();
        StringBuilder rawRetrievedInfo = new StringBuilder();
        int chunkCount = 0;

        if (currentUser != null && retrievalService != null) {
            try {
                RagChatRequest ragRequest = new RagChatRequest(request.userRequest());
                RagChatResponse searchResponse = retrievalService.search(ragRequest, currentUser);
                if (searchResponse != null) {
                    if (searchResponse.response() != null && !searchResponse.response().isBlank()) {
                        rawRetrievedInfo.append("Tổng quan tìm kiếm:\n").append(searchResponse.response()).append("\n\n");
                    }
                    List<ChunkResultDto> chunks = searchResponse.chunks();
                    if (chunks != null && !chunks.isEmpty()) {
                        chunkCount = chunks.size();
                        rawRetrievedInfo.append("Các đoạn trích dẫn văn bản tìm thấy:\n");
                        for (ChunkResultDto chunk : chunks) {
                            rawRetrievedInfo.append("- [Nguồn: ").append(chunk.documentTitle())
                                    .append(", Trang: ").append(chunk.pageNumber()).append("]: ")
                                    .append(chunk.content()).append("\n");
                        }
                    }
                }
                log.info("[RETRIEVER FALLBACK SEARCH] Tìm thấy {} chunks dữ liệu cho task: {}", chunkCount, request.taskId());
            } catch (Exception e) {
                log.warn("[RETRIEVER FALLBACK WARNING] Không thể tra cứu vector thông qua RetrievalService: {}.", e.getMessage());
            }
        }

        // Programmatic Check: Nếu không có đoạn trích dẫn nào từ hệ thống tài liệu -> Trả về NO_DATA_FOUND ngay lập tức
        if (chunkCount == 0 && (rawRetrievedInfo.length() == 0 || rawRetrievedInfo.toString().toLowerCase().contains("không tìm thấy"))) {
            log.warn("[RETRIEVER DIRECT FALLBACK NO DATA] Không tìm thấy chunk nào từ RetrievalService cho task: {}", request.taskId());
            return buildAndPersistNoDataResult(request.taskId(), "Không tìm thấy đoạn trích dẫn nào từ kho dữ liệu nội bộ", startTime);
        }

        String fallbackSystemPrompt = """
                Bạn là Tác tử Thu Thập Dữ Liệu (Retriever Agent) trong mạng lưới đa tác tử của VCC.
                Nhiệm vụ của bạn là tiếp nhận ĐỀ CƯƠNG NGHIÊN CỨU & KẾ HOẠCH TRA CỨU từ Planner, kết hợp dữ liệu văn bản trích dẫn nội bộ để tổng hợp thành BẢN DỮ LIỆU CĂN CỨ VÀ TRÍCH DẪN XÁC THỰC (Ground Truth).

                Nguyên tắc thực thi:
                1. Bám sát các chỉ dẫn từ khóa trong từng mục của đề cương để trích xuất căn cứ xác thực, số liệu cụ thể, tên văn bản, nghị định, thông tư hoặc điều khoản quy định.
                2. Sắp xếp thông tin đối ứng theo đúng các đề mục của đề cương.
                3. ĐẶC BIỆT: Tuyệt đối KHÔNG tự sáng tạo hoặc bịa đặt số liệu khi tài liệu không đề cập. Nếu mục nào chưa có dữ liệu, hãy ghi rõ: "[Chưa có dữ liệu từ tài liệu tra cứu]".
                4. Tập trung cung cấp DỮ LIỆU THỰC TẾ & BẰNG CHỨNG (Evidence), không sa vào viết văn bình luận hay nhận xét cảm tính.

                ĐẦU RA BẮT BUỘC PHẢI LÀ MỘT ĐỐI TƯỢNG JSON với cấu trúc sau (không kèm văn bản ngoài JSON):
                {
                  "thought": "Dòng tư duy đối chiếu dữ liệu trích dẫn và tổng hợp căn cứ...",
                  "accepted": true,
                  "content": "# TÀI LIỆU TRA CỨU & CĂN CỨ TRÍCH DẪN XÁC THỰC\\n\\n[Toàn văn tài liệu tra cứu bằng Markdown với số liệu, trích dẫn đối ứng theo từng mục]",
                  "nextAction": "PASS"
                }
                """;

        String userPrompt = request.input();
        if (rawRetrievedInfo.length() > 0) {
            userPrompt = userPrompt + "\n\n--- DỮ LIỆU TÌM KIẾM TỪ KHO TRI THỨC VCC ---\n" + rawRetrievedInfo;
        }

        try {
            String rawJson = llmClient.callLlmText(userPrompt, fallbackSystemPrompt, 50000L);
            AgentResult result = parseRawJsonWithResilience(request.taskId(), rawJson, resilienceEngine, objectMapper);
            return buildAndPersistResult(request.taskId(), result.content(), result.thought(), startTime);
        } catch (Exception e) {
            log.error("[RETRIEVER ERROR] Lỗi khi RetrieverAgent fallback cho task {}: {}", request.taskId(), e.getMessage(), e);
            return AgentResult.failure(request.taskId(), getAgentType(), "Lỗi RetrieverAgent: " + e.getMessage());
        }
    }

    /**
     * Kiểm tra xem kết quả từ Tool có chứa dữ liệu thực tế hay rỗng/báo không tìm thấy.
     */
    private boolean isToolResultNotEmpty(Object toolResult) {
        if (toolResult == null) {
            return false;
        }
        if (toolResult instanceof RagChatResponse ragResponse) {
            return ragResponse.chunks() != null && !ragResponse.chunks().isEmpty();
        }
        if (toolResult instanceof List<?> list) {
            return !list.isEmpty();
        }
        if (toolResult instanceof String str) {
            String trimmed = str.trim().toLowerCase();
            if (trimmed.isEmpty() || trimmed.contains("không tìm thấy") || trimmed.contains("not found")
                    || trimmed.contains("lỗi") || trimmed.equals("[]") || trimmed.equals("{}")) {
                return false;
            }
            return true;
        }
        return true;
    }

    /**
     * Định dạng kết quả từ Tool trả về thành văn bản dễ đọc cho LLM.
     */
    private String formatToolResult(Object toolResult) {
        if (toolResult == null) {
            return "Không có dữ liệu trả về từ công cụ.";
        }
        if (toolResult instanceof RagChatResponse ragResponse) {
            StringBuilder sb = new StringBuilder();
            if (ragResponse.response() != null && !ragResponse.response().isBlank()) {
                sb.append("Tóm tắt: ").append(ragResponse.response()).append("\n\n");
            }
            List<ChunkResultDto> chunks = ragResponse.chunks();
            if (chunks != null && !chunks.isEmpty()) {
                sb.append("Các đoạn trích dẫn:\n");
                for (ChunkResultDto chunk : chunks) {
                    sb.append("- [Nguồn: ").append(chunk.documentTitle())
                            .append(", Trang: ").append(chunk.pageNumber()).append("]: ")
                            .append(chunk.content()).append("\n");
                }
            } else {
                sb.append("Không tìm thấy đoạn trích dẫn nào trong kho tài liệu.");
            }
            return sb.toString();
        }
        if (toolResult instanceof String s) {
            return s;
        }
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(toolResult);
        } catch (Exception e) {
            return toolResult.toString();
        }
    }

    /**
     * Đóng gói AgentResult thành công và lưu file nháp phiên bản retriever-tmp-vN.md.
     */
    private AgentResult buildAndPersistResult(String taskId, String content, String thought, long startTime) {
        AgentResult result = AgentResult.success(taskId, getAgentType(), content, "PASS", thought);
        long duration = System.currentTimeMillis() - startTime;
        log.info("[RETRIEVER RESULT] Hoàn tất tra cứu cho task: {} trong {}ms. Accepted={}, NextAction={}",
                taskId, duration, result.accepted(), result.nextAction());

        if (content != null && !content.isBlank()) {
            Path taskDir = storageBasePath.resolve(taskId);
            int version = writeTmpFile(taskDir, content);
            log.info("[RETRIEVER DRAFT] Đã ghi file nháp version v{} cho task: {} tại {}", version, taskId, taskDir);
        }
        return result;
    }

    /**
     * Đóng gói AgentResult khi không tìm thấy dữ liệu (hasData = false) và lưu file nháp.
     */
    private AgentResult buildAndPersistNoDataResult(String taskId, String thought, long startTime) {
        AgentResult result = AgentResult.noDataFound(taskId, getAgentType(), thought != null ? thought : "Không tìm thấy dữ liệu từ kho tri thức");
        long duration = System.currentTimeMillis() - startTime;
        log.warn("[RETRIEVER NO DATA] Không tìm thấy dữ liệu từ kho tri thức cho task: {} sau {}ms", taskId, duration);

        Path taskDir = storageBasePath.resolve(taskId);
        int version = writeTmpFile(taskDir, result.content());
        log.info("[RETRIEVER DRAFT NO DATA] Đã ghi file nháp version v{} cho task: {} tại {}", version, taskId, taskDir);
        return result;
    }
}
