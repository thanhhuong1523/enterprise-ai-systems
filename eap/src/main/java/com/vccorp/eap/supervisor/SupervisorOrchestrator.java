package com.vccorp.eap.supervisor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vccorp.eap.agent.WorkerAgent;
import com.vccorp.eap.agent.dto.AgentRequest;
import com.vccorp.eap.agent.dto.AgentResult;
import com.vccorp.eap.model.TaskEntity;
import com.vccorp.eap.repository.TaskRepository;
import com.vccorp.eap.service.report.PdfReportGeneratorService;
import com.vccorp.eap.supervisor.chaos.AgentExecutionChaosHook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tổng công trình sư điều phối trung tâm (Supervisor Orchestrator):
 * Quản trị toàn bộ vòng đời tác vụ đa tác tử, máy trạng thái FSM, kiểm soát vòng lặp,
 * nhịp tim 15s chống timeout mạng, giới hạn bước 60s và thoái lui mềm dẻo.
 */
@Service
public class SupervisorOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(SupervisorOrchestrator.class);

    private final Map<String, WorkerAgent> agentRegistry = new ConcurrentHashMap<>();
    private final SupervisorReasoningEngine supervisorBrain;
    private final TaskRepository taskRepository;
    private final TaskAuditTrailLogger auditTrailLogger;
    private final AsyncTaskExecutor mcpTaskExecutor;
    private final ObjectMapper objectMapper;
    private final PdfReportGeneratorService pdfReportGeneratorService;
    private final AgentExecutionChaosHook chaosHook;
    private final Path storageBasePath;

    private final int maxGlobalRetries;
    private final int maxPerAgentRetries;
    private final long stepTimeoutMs;

    @Autowired
    public SupervisorOrchestrator(
            List<WorkerAgent> agents,
            SupervisorReasoningEngine supervisorBrain,
            TaskRepository taskRepository,
            TaskAuditTrailLogger auditTrailLogger,
            @Qualifier("mcpTaskExecutor") AsyncTaskExecutor mcpTaskExecutor,
            ObjectMapper objectMapper,
            PdfReportGeneratorService pdfReportGeneratorService,
            @Autowired(required = false) AgentExecutionChaosHook chaosHook,
            @Value("${eap.multiagent.storage-base-dir:./eap-storage/tasks}") String storageBasePath,
            @Value("${eap.multiagent.max-global-retries:10}") int maxGlobalRetries,
            @Value("${eap.multiagent.max-per-agent-retries:5}") int maxPerAgentRetries,
            @Value("${eap.multiagent.step-timeout-ms:60000}") long stepTimeoutMs) {
        for (WorkerAgent agent : agents) {
            this.agentRegistry.put(agent.getAgentType().toLowerCase(), agent);
        }
        this.supervisorBrain = supervisorBrain;
        this.taskRepository = taskRepository;
        this.auditTrailLogger = auditTrailLogger;
        this.mcpTaskExecutor = mcpTaskExecutor;
        this.objectMapper = objectMapper;
        this.pdfReportGeneratorService = pdfReportGeneratorService;
        this.chaosHook = chaosHook != null ? chaosHook : new AgentExecutionChaosHook();
        this.storageBasePath = Paths.get(storageBasePath);
        this.maxGlobalRetries = maxGlobalRetries;
        this.maxPerAgentRetries = maxPerAgentRetries;
        this.stepTimeoutMs = stepTimeoutMs;
    }

    public SupervisorOrchestrator(
            List<WorkerAgent> agents,
            SupervisorReasoningEngine supervisorBrain,
            TaskRepository taskRepository,
            TaskAuditTrailLogger auditTrailLogger,
            AsyncTaskExecutor mcpTaskExecutor,
            ObjectMapper objectMapper,
            PdfReportGeneratorService pdfReportGeneratorService,
            String storageBasePath,
            int maxGlobalRetries,
            int maxPerAgentRetries,
            long stepTimeoutMs) {
        this(agents, supervisorBrain, taskRepository, auditTrailLogger, mcpTaskExecutor, objectMapper,
                pdfReportGeneratorService, new AgentExecutionChaosHook(), storageBasePath, maxGlobalRetries,
                maxPerAgentRetries, stepTimeoutMs);
    }

    /**
     * Tiếp nhận yêu cầu nghiên cứu chuyên sâu, khởi tạo phiên làm việc và kích hoạt Virtual Thread.
     */
    public void executeWorkflowStream(String userRequest, SseEmitter emitter, SecurityContext securityContext) {
        String taskId = "task-" + UUID.randomUUID().toString().substring(0, 8);
        String traceId = "tr-" + UUID.randomUUID().toString().substring(0, 8);

        log.info("Khởi tạo tác vụ điều phối đa tác tử mới: taskId={}, traceId={}", taskId, traceId);

        // Lưu vết trạng thái ban đầu vào PostgreSQL
        TaskEntity taskEntity = new TaskEntity(taskId, userRequest);
        taskEntity.setStatus("RUNNING");
        taskEntity.setCurrentAgent("planner");
        taskEntity.setRetryCount(0);
        taskRepository.save(taskEntity);

        Path taskDir = storageBasePath.resolve(taskId);
        TaskExecutionContext context = new TaskExecutionContext(taskId, userRequest, taskDir);

        auditTrailLogger.logEvent(taskDir, traceId, taskId, "supervisor", "WORKFLOW_INITIALIZED",
                "INITIALIZE", 0L, true, "PASS", "Khởi tạo tác vụ nghiên cứu sâu", null, Map.of("request", userRequest));

        AtomicBoolean stopHeartbeat = new AtomicBoolean(false);

        mcpTaskExecutor.execute(() -> {
            long startTime = System.currentTimeMillis();
            try {
                if (securityContext != null) {
                    SecurityContextHolder.setContext(securityContext);
                }
                MDC.put("traceId", traceId);
                MDC.put("taskId", taskId);
                MDC.put("currentAgent", "planner");
                MDC.put("retryCount", "0");

                startHeartbeat(emitter, stopHeartbeat);

                runWorkflowLoop(taskId, "planner", context, emitter, traceId);
            } catch (Exception e) {
                log.error("Lỗi nghiêm trọng trong chu trình điều phối task {}: {}", taskId, e.getMessage(), e);
                sendSseEvent(emitter, "error", Map.of("code", "SYSTEM_ERROR", "message", "Lỗi hạ tầng: " + e.getMessage()));
                updateDbState(taskId, "FAILED", "supervisor", context.getRetryCount(), e.getMessage());
                auditTrailLogger.logEvent(taskDir, traceId, taskId, "supervisor", "TASK_FAILED",
                        "FAILURE", System.currentTimeMillis() - startTime, false, "ERROR", e.getMessage(), null, null);
                if (emitter != null) {
                    emitter.completeWithError(e);
                }
            } finally {
                stopHeartbeat.set(true);
                SecurityContextHolder.clearContext();
                MDC.clear();
            }
        });
    }

    /**
     * Tái tục tác vụ dở dang sau khi ứng dụng khởi động lại (Crash Recovery).
     */
    public String resumeWorkflow(String taskId, String currentAgentKey, TaskExecutionContext context) {
        String traceId = "tr-recovery-" + UUID.randomUUID().toString().substring(0, 6);
        log.info("SupervisorOrchestrator phục hồi tái tục tác vụ dở dang: taskId={}, currentAgent={}", taskId, currentAgentKey);

        auditTrailLogger.logEvent(context.getTaskDir(), traceId, taskId, "supervisor", "CRASH_RECOVERY_TRIGGERED",
                "RECOVERY", 0L, true, "RESUME", "Tự động phục hồi tác vụ sau sự cố khởi động lại", null, null);

        String startAgent = currentAgentKey != null ? currentAgentKey.toLowerCase() : "planner";

        // Kiểm tra xem sản phẩm chính thức của tác tử hiện tại đã có trên đĩa chưa
        String currentOfficialArtifact = startAgent + ".md";
        if (context.hasArtifact(currentOfficialArtifact)) {
            log.info("Tác tử {} đã có artifact chính thức trên đĩa. Thẩm định kết quả để chuyển tiếp.", startAgent);
            AgentResult syntheticResult = new AgentResult(taskId, startAgent, true, context.getArtifact(currentOfficialArtifact), "PASS", null);
            SupervisorDecision decision = supervisorBrain.evaluate(startAgent, syntheticResult, context);
            if (decision.action() == DecisionAction.PASS || decision.action() == DecisionAction.COMPLETE) {
                startAgent = decision.nextAgent();
            }
        }

        return runWorkflowLoop(taskId, startAgent, context, null, traceId);
    }

    /**
     * Vòng lặp điều phối chính (FSM) luân chuyển công việc giữa 4 Worker Agent dưới sự thẩm định của Supervisor.
     */
    public String runWorkflowLoop(String taskId, String startAgentKey, TaskExecutionContext context, SseEmitter emitter, String traceId) {
        String currentAgentKey = startAgentKey;
        Path taskDir = context.getTaskDir();

        while (!"completed".equalsIgnoreCase(currentAgentKey) && context.getRetryCount() < maxGlobalRetries) {
            MDC.put("currentAgent", currentAgentKey);
            MDC.put("retryCount", String.valueOf(context.getRetryCount()));

            long stepStart = System.currentTimeMillis();
            log.info("=== [STEP START] Bắt đầu bước thực thi: Tác tử = [{}], Lần thử = {}, TaskId = {} ===",
                    currentAgentKey, context.getRetryCount(), taskId);

            // 1. Cập nhật DB trạng thái RUNNING
            updateDbState(taskId, "RUNNING", currentAgentKey, context.getRetryCount(), null);

            // 2. Bắn sự kiện SSE agent_status
            sendSseEvent(emitter, "agent_status", Map.of(
                    "agent", currentAgentKey,
                    "status", "RUNNING",
                    "message", getAgentStatusMessage(currentAgentKey),
                    "retry", context.getRetryCount()
            ));

            auditTrailLogger.logEvent(taskDir, traceId, taskId, currentAgentKey, "AGENT_STEP_STARTED",
                    "AGENT_EXECUTION", 0L, null, null, null, null, null);

            // 3. Phân giải WorkflowStep an toàn chống hallucination
            WorkflowStep step;
            try {
                step = WorkflowStep.fromAgentKey(currentAgentKey);
            } catch (IllegalArgumentException e) {
                log.warn("[SUPERVISOR ROUTING WARNING] Khóa tác tử không hợp lệ '{}': {}. Tăng retry.", currentAgentKey, e.getMessage());
                context.incrementRetry();
                currentAgentKey = "planner";
                continue;
            }

            // 4. Tổng hợp Input cho tác tử từ RAM Context
            String inputForAgent = step.resolveInput(context);
            WorkerAgent agent = agentRegistry.get(currentAgentKey);

            if (agent == null) {
                log.error("[SUPERVISOR ROUTING ERROR] Không tìm thấy bean WorkerAgent cho khóa: {}", currentAgentKey);
                context.incrementRetry();
                continue;
            }

            // 5. Gọi tác tử với Timeout cứng 60s
            log.info("[AGENT DISPATCH] Đang gửi yêu cầu tới WorkerAgent [{}], độ dài input = {} ký tự",
                    currentAgentKey, inputForAgent != null ? inputForAgent.length() : 0);
            AgentRequest agentReq = new AgentRequest(taskId, context.getUserRequest(), inputForAgent);
            AgentResult agentResult = executeAgentWithTimeout(agent, agentReq, taskId, currentAgentKey);

            // =================== [CHAOS COMMAND HOOK - CHẾ ĐỘ TERMINAL FLAG] ===================
            agentResult = chaosHook.intercept(taskId, currentAgentKey, agentResult, taskDir);
            // ===================================================================================

            long agentDuration = System.currentTimeMillis() - stepStart;
            log.info("[AGENT COMPLETE] Tác tử [{}] hoàn thành sau {}ms. Accepted={}, NextAction={}",
                    currentAgentKey, agentDuration, agentResult.accepted(), agentResult.nextAction());

            // Bắn SSE agent_thought nếu có
            if (agentResult.thought() != null && !agentResult.thought().isBlank()) {
                sendSseEvent(emitter, "agent_thought", Map.of(
                        "agent", currentAgentKey,
                        "phase", "AGENT_EXECUTION",
                        "thought", agentResult.thought()
                ));
            }

            auditTrailLogger.logEvent(taskDir, traceId, taskId, currentAgentKey, "AGENT_STEP_COMPLETED",
                    "AGENT_EXECUTION", agentDuration, agentResult.accepted(), agentResult.nextAction(),
                    agentResult.thought(), agentResult.content(), Map.of("retry", context.getRetryCount()));

            // 5.1. [CHỐT CHẶN CHỐNG ẢO GIÁC - QUY TẮC 3-STRIKE CỦA RETRIEVER]:
            // Nếu Retriever cào dữ liệu mà 3 lần đều trả về không tìm thấy dữ liệu, thông báo người dùng không có thông tin
            // và kết thúc quy trình ngay lập tức với trạng thái COMPLETED, không chuyển sang Writer để đoán mò.
            if ("retriever".equalsIgnoreCase(currentAgentKey)) {
                boolean isNoData = !agentResult.hasData()
                        || agentResult.content() == null
                        || agentResult.content().isBlank()
                        || agentResult.content().startsWith("NO_DATA_FOUND")
                        || agentResult.content().toLowerCase().contains("không tìm thấy đoạn trích dẫn");

                if (isNoData) {
                    int noDataCount = context.incrementRetrieverNoDataCount();
                    log.warn("[RETRIEVER 3-STRIKE CHECK] Retriever không tìm thấy dữ liệu (Lần {}/3) cho task {}", noDataCount, taskId);

                    if (noDataCount >= 3) {
                        log.warn("[SUPERVISOR TERMINATION] Retriever đã 3 lần liên tiếp không tìm thấy dữ liệu. Hoàn tất tác vụ với trạng thái COMPLETED và thông báo cho người dùng.");
                        updateDbState(taskId, "COMPLETED", "retriever", context.getRetryCount(), null);

                        String noDataMessage = "Hệ thống đã thực hiện 3 lần tra cứu chuyên sâu trong kho lưu trữ dữ liệu nhưng không tìm thấy thông tin hoặc tài liệu phù hợp với yêu cầu của bạn. Hệ thống xin thông báo không có dữ liệu để phục vụ yêu cầu này.";

                        sendSseEvent(emitter, "content", Map.of(
                                "turn", context.getRetryCount(),
                                "type", "CONTENT",
                                "text", noDataMessage
                        ));
                        sendSseEvent(emitter, "done", Map.of(
                                "turn", context.getRetryCount(),
                                "type", "DONE",
                                "message", "Hoàn tất xử lý."
                        ));

                        auditTrailLogger.logEvent(taskDir, traceId, taskId, "supervisor", "TASK_COMPLETED_NO_DATA",
                                "COMPLETION", 0L, true, "COMPLETE", "Hoàn tất do không tìm thấy dữ liệu sau 3 lần tra cứu", noDataMessage, null);

                        if (emitter != null) {
                            emitter.complete();
                        }
                        return noDataMessage;
                    }
                } else {
                    context.resetRetrieverNoDataCount();
                }
            }

            // 6. Thẩm định độc lập qua Supervisor Reasoning Engine
            long evalStart = System.currentTimeMillis();
            log.info("[SUPERVISOR EVALUATION] Supervisor bắt đầu thẩm định độc lập chất lượng sản phẩm của tác tử [{}]...", currentAgentKey);
            SupervisorDecision decision = supervisorBrain.evaluate(currentAgentKey, agentResult, context);
            long evalDuration = System.currentTimeMillis() - evalStart;
            log.info("[SUPERVISOR DECISION] Phán quyết từ Supervisor cho [{}]: Action={}, NextAgent={}, Reason=\"{}\"",
                    currentAgentKey, decision.action(), decision.nextAgent(), decision.reason());

            if (decision.thought() != null && !decision.thought().isBlank()) {
                sendSseEvent(emitter, "agent_thought", Map.of(
                        "agent", "supervisor",
                        "phase", "EVALUATION",
                        "thought", decision.thought()
                ));
            }

            auditTrailLogger.logEvent(taskDir, traceId, taskId, "supervisor", "SUPERVISOR_DECISION_RECORDED",
                    "EVALUATION", evalDuration, decision.action() == DecisionAction.PASS || decision.action() == DecisionAction.COMPLETE,
                    decision.action().name(), decision.thought(), null, Map.of("action", decision.action().name(), "nextAgent", decision.nextAgent(), "reason", decision.reason()));

            // 7. Xử lý hành vi theo phán quyết của Supervisor
            // [FSM GUARDRAIL CẤP ORCHESTRATOR]: Writer tuyệt đối không được COMPLETE trực tiếp
            if ("writer".equalsIgnoreCase(currentAgentKey) && decision.action() == DecisionAction.COMPLETE) {
                log.warn("[ORCHESTRATOR FSM GUARDRAIL] Phát hiện Writer vi phạm quy tắc kết thúc trực tiếp. Ép buộc chuyển tiếp sang Critic.");
                decision = new SupervisorDecision(DecisionAction.PASS, "critic", "Bản thảo Writer đã xong, chuyển giao bắt buộc sang Critic thẩm định.");
            }

            // [FSM GUARDRAIL CẤP ORCHESTRATOR]: Nếu Retriever không có dữ liệu, tuyệt đối không được PASS sang Writer
            if ("retriever".equalsIgnoreCase(currentAgentKey) && (!agentResult.hasData() || agentResult.content().startsWith("NO_DATA_FOUND"))) {
                log.warn("[ORCHESTRATOR FSM GUARDRAIL] Retriever không có dữ liệu. Không cho phép PASS sang Writer. Ép buộc RETRY_CURRENT.");
                decision = new SupervisorDecision(DecisionAction.RETRY_CURRENT, "retriever",
                        "Retriever không tìm thấy dữ liệu trong kho tài liệu (Lần " + context.getRetrieverNoDataCount() + "/3). Yêu cầu thử lại với từ khóa khác.");
            }

            if (decision.action() == DecisionAction.PASS) {
                context.promoteToOfficial(step.getArtifactName(), agentResult.content());
                log.info("[ARTIFACT PROMOTION] Đã thăng cấp sản phẩm chính thức: {} cho task {}", step.getArtifactName(), taskId);
                auditTrailLogger.logEvent(taskDir, traceId, taskId, "supervisor", "ARTIFACT_PROMOTED",
                        "PROMOTION", 0L, true, "PASS", null, null, Map.of("file", step.getArtifactName()));
                context.clearFeedback();
                log.info("[WORKFLOW TRANSITION] Luồng chuyển tiếp thành công: [{}] -> [{}]", currentAgentKey, decision.nextAgent());
                currentAgentKey = decision.nextAgent();
            } else if (decision.action() == DecisionAction.COMPLETE) {
                // Chỉ cho phép COMPLETE nếu bước hiện tại là CRITIC
                if (!"critic".equalsIgnoreCase(currentAgentKey)) {
                    log.warn("[ORCHESTRATOR FSM GUARDRAIL] Tác tử [{}] cố tình COMPLETE quy trình. Chỉ có Critic mới có quyền này. Chuyển sang Critic.", currentAgentKey);
                    context.promoteToOfficial(step.getArtifactName(), agentResult.content());
                    currentAgentKey = "critic";
                } else {
                    context.promoteToOfficial(step.getArtifactName(), agentResult.content());
                    log.info("[ARTIFACT PROMOTION] Đã thăng cấp sản phẩm cuối cùng: {} cho task {}", step.getArtifactName(), taskId);
                    auditTrailLogger.logEvent(taskDir, traceId, taskId, "supervisor", "ARTIFACT_PROMOTED",
                            "PROMOTION", 0L, true, "COMPLETE", null, null, Map.of("file", step.getArtifactName()));
                    log.info("[WORKFLOW COMPLETE] Toàn bộ quy trình hoàn tất! Báo cáo chính sách đã được nghiệm thu toàn phần.");
                    currentAgentKey = "completed";
                }
            } else {
                // RETRY_CURRENT hoặc BACKTRACK
                context.incrementRetry();
                context.incrementAgentRetry(currentAgentKey);
                context.setLastFeedback(decision.reason());
                log.warn("[WORKFLOW RETRY/BACKTRACK] Chuyển hướng xử lý: Action={}, Tác tử tiếp theo = [{}], Lý do: {}",
                        decision.action(), decision.nextAgent(), decision.reason());

                sendSseEvent(emitter, "agent_feedback", Map.of(
                        "agent", currentAgentKey,
                        "type", decision.action().name(),
                        "feedback", decision.reason()
                ));

                auditTrailLogger.logEvent(taskDir, traceId, taskId, "supervisor",
                        decision.action() == DecisionAction.BACKTRACK ? "WORKFLOW_BACKTRACKED" : "AGENT_FEEDBACK_RECORDED",
                        "SUPERVISOR_ROUTING", 0L, false, decision.action().name(), decision.thought(), null,
                        Map.of("targetAgent", decision.nextAgent(), "reason", decision.reason(), "retry", context.getRetryCount()));

                // Kiểm soát kẹt cục bộ: Nếu một tác tử thử lại vượt quá trần cục bộ, xử lý thông minh
                if (context.isAgentRetryExceeded(currentAgentKey, maxPerAgentRetries)) {
                    if ("retriever".equalsIgnoreCase(currentAgentKey)) {
                        // KHI RETRIEVER CHẠM TRẦN DO HỆ THỐNG THIẾU TÀI LIỆU -> QUAY LẠI PLANNER ĐIỀU CHỈNH ĐỀ CƯƠNG
                        log.warn("[SUPERVISOR ADAPTIVE RETRY] Retriever đã chạm trần ({}) do kho tri thức không đủ dữ liệu. Quay lui về Planner để điều chỉnh lại đề cương bám sát thực tế.", maxPerAgentRetries);
                        currentAgentKey = "planner";
                        context.setLastFeedback("Kho dữ liệu nội bộ không có đủ tài liệu cho đề cương hiện tại (Retriever không tìm thấy thêm thông tin). Vui lòng điều chỉnh và thu hẹp đề cương bám sát các tài liệu thực tế hiện có.");
                    } else {
                        log.warn("[SUPERVISOR RETRY EXCEEDED] Tác tử [{}] đã chạm trần thử lại cục bộ ({}). Ép chuyển tiếp sang [{}]",
                                currentAgentKey, maxPerAgentRetries, decision.nextAgent());
                        currentAgentKey = decision.nextAgent();
                    }
                } else {
                    currentAgentKey = decision.nextAgent();
                }

                updateDbState(taskId, "RETRYING", currentAgentKey, context.getRetryCount(), decision.reason());
            }
        }

        // Kết thúc vòng lặp
        String cleanFileName = generateReportFileName(context.getUserRequest(), taskId);
        String downloadUrl = "/api/v1/tasks/" + taskId + "/download?format=pdf";

        if ("completed".equalsIgnoreCase(currentAgentKey)) {
            String finalReport = context.getArtifact("writer.md");
            updateDbState(taskId, "COMPLETED", "supervisor", context.getRetryCount(), null);

            // Sinh báo cáo PDF khổ A4 chính thức lưu tại taskDir
            try {
                Path pdfPath = taskDir.resolve("writer.pdf");
                pdfReportGeneratorService.generatePdfReport(taskId, "Báo Cáo Nghiên Cứu Chuyên Sâu", finalReport, pdfPath);
                log.info("[PDF EXPORT] Đã xuất bản thành công báo cáo PDF tại: {}", pdfPath);
            } catch (Exception e) {
                log.error("[PDF EXPORT ERROR] Không thể xuất báo cáo PDF cho task {}: {}", taskId, e.getMessage(), e);
            }

            sendSseEvent(emitter, "final_result", Map.of(
                    "report", finalReport != null ? finalReport : "",
                    "taskId", taskId,
                    "fileName", cleanFileName,
                    "downloadUrl", downloadUrl
            ));
            sendSseEvent(emitter, "content", Map.of(
                    "turn", context.getRetryCount(),
                    "type", "CONTENT",
                    "text", finalReport != null ? finalReport : "",
                    "fileName", cleanFileName,
                    "downloadUrl", downloadUrl
            ));
            sendSseEvent(emitter, "done", Map.of(
                    "turn", context.getRetryCount(),
                    "type", "DONE",
                    "message", "Hoàn tất xử lý."
            ));

            auditTrailLogger.logEvent(taskDir, traceId, taskId, "supervisor", "TASK_COMPLETED_SAFELY",
                    "COMPLETION", 0L, true, "COMPLETE", "Nghiệm thu toàn phần và hoàn tất báo cáo chính sách", finalReport, null);

            if (emitter != null) {
                emitter.complete();
            }
            return finalReport;
        } else {
            // Chạm trần thử lại toàn cục -> Thoái lui mềm dẻo (Graceful Degradation)
            log.warn("[GRACEFUL DEGRADATION] Tác vụ {} chạm trần thử lại toàn cục ({} lượt). Kích hoạt Thoái lui mềm dẻo.", taskId, maxGlobalRetries);

            String bestDraft = context.getArtifact("writer.md");
            if (bestDraft == null || bestDraft.isBlank()) {
                String noReportMsg = "Hệ thống không tìm thấy đủ dữ liệu để lập báo cáo sau " + context.getRetryCount() + " lượt xử lý.";
                updateDbState(taskId, "COMPLETED", "supervisor", context.getRetryCount(), null);
                sendSseEvent(emitter, "content", Map.of(
                        "turn", context.getRetryCount(),
                        "type", "CONTENT",
                        "text", noReportMsg
                ));
                sendSseEvent(emitter, "done", Map.of(
                        "turn", context.getRetryCount(),
                        "type", "DONE",
                        "message", "Hoàn tất xử lý."
                ));
                if (emitter != null) {
                    emitter.complete();
                }
                return noReportMsg;
            }

            String warningReason = context.getLastFeedback() != null ? context.getLastFeedback() : "Báo cáo đạt trần giới hạn thẩm định nhưng chưa đạt đồng thuận 100% từ Critic.";
            String warningDoc = "# CẢNH BÁO TỒN ĐỌNG & GIẢI TRÌNH ĐÁNH GIÁ\n\n"
                    + "- Tác vụ chạm trần số lượt chỉnh sửa tối đa: " + context.getRetryCount() + "/" + maxGlobalRetries + "\n"
                    + "- Chi tiết phản biện chưa giải quyết trọn vẹn: " + warningReason + "\n"
                    + "- Bản báo cáo dưới đây là bản hoàn thiện tốt nhất được bàn giao để phục vụ tham khảo.";

            try {
                Files.writeString(taskDir.resolve("WARNING.md"), warningDoc);
            } catch (IOException ignored) {
            }

            updateDbState(taskId, "COMPLETED_WITH_WARNING", "supervisor", context.getRetryCount(), warningReason);

            String fullWarningReport = warningDoc + "\n\n---\n\n" + (bestDraft != null ? bestDraft : "");

            // Sinh báo cáo PDF bản thoái lui
            try {
                Path pdfPath = taskDir.resolve("writer.pdf");
                pdfReportGeneratorService.generatePdfReport(taskId, "Báo Cáo Nghiên Cứu (Bản Thoái Lui)", fullWarningReport, pdfPath);
                log.info("[PDF EXPORT WARNING] Đã xuất bản báo cáo PDF bản thoái lui tại: {}", pdfPath);
            } catch (Exception e) {
                log.error("[PDF EXPORT WARNING ERROR] Không thể xuất báo cáo PDF cho task {}: {}", taskId, e.getMessage(), e);
            }

            sendSseEvent(emitter, "warning_result", Map.of(
                    "report", bestDraft != null ? bestDraft : "",
                    "warning", warningDoc,
                    "taskId", taskId,
                    "fileName", cleanFileName,
                    "downloadUrl", downloadUrl
            ));
            sendSseEvent(emitter, "content", Map.of(
                    "turn", context.getRetryCount(),
                    "type", "CONTENT",
                    "text", fullWarningReport,
                    "fileName", cleanFileName,
                    "downloadUrl", downloadUrl
            ));
            sendSseEvent(emitter, "done", Map.of(
                    "turn", context.getRetryCount(),
                    "type", "DONE",
                    "message", "Hoàn tất xử lý kèm cảnh báo."
            ));

            auditTrailLogger.logEvent(taskDir, traceId, taskId, "supervisor", "TASK_DEGRADED_WITH_WARNING",
                    "DEGRADATION", 0L, true, "WARNING", warningReason, bestDraft, null);

            if (emitter != null) {
                emitter.complete();
            }
            return bestDraft;
        }
    }

    /**
     * Đóng gói lời gọi tác tử trong CompletableFuture kèm thời gian chờ cứng (Timeout 60s).
     */
    private AgentResult executeAgentWithTimeout(WorkerAgent agent, AgentRequest req, String taskId, String agentKey) {
        CompletableFuture<AgentResult> future = CompletableFuture.supplyAsync(() -> agent.execute(req), mcpTaskExecutor);
        try {
            return future.get(stepTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException te) {
            future.cancel(true);
            log.error("Tác tử {} bị quá hạn thời gian thực thi ({}ms) cho task: {}", agentKey, stepTimeoutMs, taskId);
            return AgentResult.failure(taskId, agentKey, "Quá hạn thời gian xử lý bước (" + (stepTimeoutMs / 1000) + "s Timeout)");
        } catch (Exception e) {
            log.error("Lỗi bất thường khi thực thi tác tử {}: {}", agentKey, e.getMessage());
            return AgentResult.failure(taskId, agentKey, "Lỗi thực thi tác tử: " + e.getMessage());
        }
    }

    /**
     * Khởi chạy Virtual Thread chuyên trách phát nhịp tim SSE mỗi 15 giây.
     */
    private void startHeartbeat(SseEmitter emitter, AtomicBoolean stopFlag) {
        if (emitter == null) {
            return;
        }
        Thread.ofVirtual().name("heartbeat-emitter").start(() -> {
            while (!stopFlag.get()) {
                try {
                    Thread.sleep(15000);
                    if (stopFlag.get()) break;
                    sendSseEvent(emitter, "heartbeat", Map.of(
                            "timestamp", System.currentTimeMillis(),
                            "status", "ALIVE"
                    ));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.debug("Luồng nhịp tim kết thúc: {}", e.getMessage());
                    break;
                }
            }
        });
    }

    private void sendSseEvent(SseEmitter emitter, String eventName, Object data) {
        if (emitter == null) {
            return;
        }
        try {
            String json = (data instanceof String strData)
                    ? objectMapper.writeValueAsString(Map.of("text", strData))
                    : objectMapper.writeValueAsString(data);
            emitter.send(SseEmitter.event().name(eventName).data(json, MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            log.warn("Không thể gửi sự kiện SSE '{}': {}", eventName, e.getMessage());
        }
    }

    private void updateDbState(String taskId, String status, String currentAgent, int retryCount, String lastError) {
        try {
            taskRepository.findById(taskId).ifPresent(task -> {
                task.setStatus(status);
                task.setCurrentAgent(currentAgent);
                task.setRetryCount(retryCount);
                if (lastError != null) {
                    task.setLastError(lastError);
                }
                task.setUpdatedAt(Instant.now());
                taskRepository.save(task);
            });
        } catch (Exception e) {
            log.error("Không thể cập nhật trạng thái DB cho task {}: {}", taskId, e.getMessage());
        }
    }

    private String generateReportFileName(String userRequest, String taskId) {
        if (userRequest == null || userRequest.isBlank()) {
            return "Bao_cao_" + taskId + ".pdf";
        }
        String slug = userRequest.toLowerCase()
                .replaceAll("^(tạo|lập|hãy|viết|nghiên cứu|cho tôi|báo cáo|về|một|1|chi tiết)\\s+", "")
                .replaceAll("[^a-zA-Z0-9\\s]", "")
                .trim()
                .replaceAll("\\s+", "_");
        if (slug.length() > 30) {
            slug = slug.substring(0, 30);
        }
        if (slug.isBlank()) {
            slug = taskId;
        }
        return "Bao_cao_" + slug + ".pdf";
    }

    private String getAgentStatusMessage(String agentKey) {
        return switch (agentKey.toLowerCase()) {
            case "planner" -> "🧭 Đang lập đề cương nghiên cứu chuyên sâu...";
            case "retriever" -> "🔍 Đang tra cứu văn bản quy chế & trích dẫn chứng cứ...";
            case "writer" -> "✍️ Đang soạn thảo báo cáo chính sách hoàn chỉnh...";
            case "critic" -> "🧐 Đang thẩm định đối soát độc lập chống bịa đặt...";
            default -> "Đang xử lý bước: " + agentKey;
        };
    }
}
