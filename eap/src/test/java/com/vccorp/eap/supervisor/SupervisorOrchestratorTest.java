package com.vccorp.eap.supervisor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vccorp.eap.agent.WorkerAgent;
import com.vccorp.eap.agent.dto.AgentRequest;
import com.vccorp.eap.agent.dto.AgentResult;
import com.vccorp.eap.model.TaskEntity;
import com.vccorp.eap.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.SimpleAsyncTaskExecutor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupervisorOrchestratorTest {

    @Mock
    private SupervisorReasoningEngine supervisorBrain;

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private TaskAuditTrailLogger auditTrailLogger;

    @Mock
    private WorkerAgent plannerAgent;

    @Mock
    private WorkerAgent retrieverAgent;

    @Mock
    private WorkerAgent writerAgent;

    @Mock
    private WorkerAgent criticAgent;

    @TempDir
    Path tempDir;

    private SupervisorOrchestrator orchestrator;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();

        lenient().when(plannerAgent.getAgentType()).thenReturn("planner");
        lenient().when(retrieverAgent.getAgentType()).thenReturn("retriever");
        lenient().when(writerAgent.getAgentType()).thenReturn("writer");
        lenient().when(criticAgent.getAgentType()).thenReturn("critic");

        com.vccorp.eap.supervisor.chaos.AgentExecutionChaosHook cleanHook = new com.vccorp.eap.supervisor.chaos.AgentExecutionChaosHook();
        org.springframework.test.util.ReflectionTestUtils.setField(cleanHook, "flagDir", tempDir.resolve("empty-flags").toString());

        orchestrator = new SupervisorOrchestrator(
                List.of(plannerAgent, retrieverAgent, writerAgent, criticAgent),
                supervisorBrain,
                taskRepository,
                auditTrailLogger,
                new SimpleAsyncTaskExecutor(),
                objectMapper,
                new com.vccorp.eap.service.report.PdfReportGeneratorService(),
                cleanHook,
                tempDir.toString(),
                5, // maxGlobalRetries = 5
                2, // maxPerAgentRetries = 2 (cho các bài test adaptive retry giả lập 2 lượt)
                1000L // stepTimeoutMs = 1s for fast test
        );

        lenient().when(taskRepository.findById(anyString())).thenReturn(Optional.of(new TaskEntity("test-task", "Yêu cầu")));
    }

    @Test
    @DisplayName("Happy Path: Quy trình tuần tự qua 4 agent hoàn thành báo cáo chính thức")
    void testHappyPathExecution() {
        String taskId = "task-happy-01";
        Path taskDir = tempDir.resolve(taskId);
        TaskExecutionContext context = new TaskExecutionContext(taskId, "Soạn chính sách", taskDir);

        // Planner
        when(plannerAgent.execute(any(AgentRequest.class)))
                .thenReturn(new AgentResult(taskId, "planner", true, "# Đề cương nghiên cứu chi tiết", "PASS", null, "Đã lập xong"));
        when(supervisorBrain.evaluate(eq("planner"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "retriever", "Đề cương duyệt"));

        // Retriever
        when(retrieverAgent.execute(any(AgentRequest.class)))
                .thenReturn(new AgentResult(taskId, "retriever", true, "Căn cứ pháp lý...", "PASS", null, "Đã tra cứu xong"));
        when(supervisorBrain.evaluate(eq("retriever"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "writer", "Dữ liệu đầy đủ"));

        // Writer
        when(writerAgent.execute(any(AgentRequest.class)))
                .thenReturn(new AgentResult(taskId, "writer", true, "# Bản thảo báo cáo hoàn chỉnh", "PASS", null, "Đã soạn xong"));
        when(supervisorBrain.evaluate(eq("writer"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "critic", "Bản thảo tốt"));

        // Critic
        when(criticAgent.execute(any(AgentRequest.class)))
                .thenReturn(new AgentResult(taskId, "critic", true, "Phê duyệt 100%", "COMPLETE", null, "Không có lỗi"));
        when(supervisorBrain.evaluate(eq("critic"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.COMPLETE, "completed", "Nghiệm thu toàn phần"));

        String finalResult = orchestrator.runWorkflowLoop(taskId, "planner", context, null, "tr-001");

        assertThat(finalResult).isEqualTo("# Bản thảo báo cáo hoàn chỉnh");
        assertThat(context.hasArtifact("planner.md")).isTrue();
        assertThat(context.hasArtifact("retriever.md")).isTrue();
        assertThat(context.hasArtifact("writer.md")).isTrue();
        assertThat(context.hasArtifact("critic.md")).isTrue();
    }

    @Test
    @DisplayName("Backtrack: Critic từ chối khiến hệ thống quay lui về Writer để sửa đổi và sau đó thành công")
    void testBacktrackWorkflow() {
        String taskId = "task-backtrack-01";
        Path taskDir = tempDir.resolve(taskId);
        TaskExecutionContext context = new TaskExecutionContext(taskId, "Yêu cầu", taskDir);

        // Planner
        when(plannerAgent.execute(any())).thenReturn(new AgentResult(taskId, "planner", true, "Đề cương", "PASS", null));
        when(supervisorBrain.evaluate(eq("planner"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "retriever", "OK"));

        // Retriever
        when(retrieverAgent.execute(any())).thenReturn(new AgentResult(taskId, "retriever", true, "Dữ liệu", "PASS", null));
        when(supervisorBrain.evaluate(eq("retriever"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "writer", "OK"));

        // Writer lần 1 và lần 2
        when(writerAgent.execute(any()))
                .thenReturn(new AgentResult(taskId, "writer", true, "Bản thảo v1", "PASS", null))
                .thenReturn(new AgentResult(taskId, "writer", true, "Bản thảo v2 đã sửa", "PASS", null));

        when(supervisorBrain.evaluate(eq("writer"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "critic", "Chuyển critic"));

        // Critic lần 1 reject -> BACKTRACK về writer; lần 2 accept -> COMPLETE
        when(criticAgent.execute(any()))
                .thenReturn(new AgentResult(taskId, "critic", false, "Thiếu số liệu", "REVISE", null))
                .thenReturn(new AgentResult(taskId, "critic", true, "Đã chuẩn", "COMPLETE", null));

        when(supervisorBrain.evaluate(eq("critic"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.BACKTRACK, "writer", "Bổ sung số liệu"))
                .thenReturn(new SupervisorDecision(DecisionAction.COMPLETE, "completed", "Hoàn tất"));

        String finalResult = orchestrator.runWorkflowLoop(taskId, "planner", context, null, "tr-002");

        assertThat(finalResult).isEqualTo("Bản thảo v2 đã sửa");
        assertThat(context.getRetryCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Chạm trần thử lại (Max Retries) kích hoạt Thoái lui mềm dẻo và sinh WARNING.md")
    void testGracefulDegradationOnMaxRetries() throws IOException {
        String taskId = "task-degradation-01";
        Path taskDir = tempDir.resolve(taskId);
        TaskExecutionContext context = new TaskExecutionContext(taskId, "Yêu cầu khó", taskDir);

        // Planner & Retriever pass
        when(plannerAgent.execute(any())).thenReturn(new AgentResult(taskId, "planner", true, "Đề cương", "PASS", null));
        when(supervisorBrain.evaluate(eq("planner"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "retriever", "OK"));

        when(retrieverAgent.execute(any())).thenReturn(new AgentResult(taskId, "retriever", true, "Dữ liệu", "PASS", null));
        when(supervisorBrain.evaluate(eq("retriever"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "writer", "OK"));

        // Writer trả về bản thảo
        when(writerAgent.execute(any())).thenReturn(new AgentResult(taskId, "writer", true, "Bản thảo chưa đạt 100%", "PASS", null));
        when(supervisorBrain.evaluate(eq("writer"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "critic", "Chuyển critic"));

        // Critic liên tục BACKTRACK
        when(criticAgent.execute(any())).thenReturn(new AgentResult(taskId, "critic", false, "Vẫn còn sai lệch", "REVISE", null));
        when(supervisorBrain.evaluate(eq("critic"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.BACKTRACK, "writer", "Chưa đạt yêu cầu"));

        String result = orchestrator.runWorkflowLoop(taskId, "planner", context, null, "tr-003");

        assertThat(result).isEqualTo("Bản thảo chưa đạt 100%");
        assertThat(context.getRetryCount()).isGreaterThanOrEqualTo(3);

        Path warningFile = taskDir.resolve("WARNING.md");
        assertThat(Files.exists(warningFile)).isTrue();
        String warningContent = Files.readString(warningFile);
        assertThat(warningContent).contains("CẢNH BÁO TỒN ĐỌNG & GIẢI TRÌNH ĐÁNH GIÁ");
    }

    @Test
    @DisplayName("Bảo vệ quá hạn bước (Step Timeout Guard): Xử lý an toàn khi Agent chạy quá thời gian cấu hình")
    void testStepTimeoutGuard() {
        String taskId = "task-timeout-01";
        Path taskDir = tempDir.resolve(taskId);
        TaskExecutionContext context = new TaskExecutionContext(taskId, "Yêu cầu", taskDir);

        // Planner agent bị treo lâu hơn 1000ms
        when(plannerAgent.execute(any())).thenAnswer(invocation -> {
            Thread.sleep(2500L);
            return new AgentResult(taskId, "planner", true, "Không kịp", "PASS", null);
        });

        // Khi timeout, orchestrator gửi AgentResult có lỗi vào supervisorBrain
        when(supervisorBrain.evaluate(eq("planner"), any(AgentResult.class), any()))
                .thenAnswer(inv -> {
                    AgentResult res = inv.getArgument(1);
                    assertThat(res.error()).contains("Quá hạn thời gian xử lý bước");
                    return new SupervisorDecision(DecisionAction.RETRY_CURRENT, "planner", "Thử lại do timeout");
                });

        // Chỉ cho chạy 1 lượt rồi ép dừng bằng cách set max retries
        SupervisorOrchestrator timeoutOrchestrator = new SupervisorOrchestrator(
                List.of(plannerAgent, retrieverAgent, writerAgent, criticAgent),
                supervisorBrain,
                taskRepository,
                auditTrailLogger,
                new SimpleAsyncTaskExecutor(),
                objectMapper,
                new com.vccorp.eap.service.report.PdfReportGeneratorService(),
                tempDir.toString(),
                1, // max retries = 1 để dừng ngay sau timeout
                1,
                300L // 300ms timeout
        );

        timeoutOrchestrator.runWorkflowLoop(taskId, "planner", context, null, "tr-timeout");

        assertThat(context.getRetryCount()).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("FSM Guardrail Orchestrator: Ngăn chặn Writer hoàn tất sớm, bắt buộc sinh critic.md")
    void testFsmGuardrail_WriterCannotSkipCritic_Orchestrator() {
        String taskId = "task-fsm-writer-01";
        Path taskDir = tempDir.resolve(taskId);
        TaskExecutionContext context = new TaskExecutionContext(taskId, "Yêu cầu", taskDir);

        // Planner
        when(plannerAgent.execute(any())).thenReturn(new AgentResult(taskId, "planner", true, "Đề cương", "PASS", null));
        when(supervisorBrain.evaluate(eq("planner"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "retriever", "OK"));

        // Retriever
        when(retrieverAgent.execute(any())).thenReturn(new AgentResult(taskId, "retriever", true, "Dữ liệu", "PASS", null));
        when(supervisorBrain.evaluate(eq("retriever"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "writer", "OK"));

        // Writer xong -> SupervisorBrain vô tình trả về COMPLETE (giả định)
        when(writerAgent.execute(any())).thenReturn(new AgentResult(taskId, "writer", true, "# Báo cáo", "PASS", null));
        when(supervisorBrain.evaluate(eq("writer"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.COMPLETE, "completed", "Kết thúc sớm"));

        // Critic phải được gọi sau đó
        when(criticAgent.execute(any())).thenReturn(new AgentResult(taskId, "critic", true, "Đạt chuẩn", "COMPLETE", null));
        when(supervisorBrain.evaluate(eq("critic"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.COMPLETE, "completed", "Nghiệm thu toàn phần"));

        String result = orchestrator.runWorkflowLoop(taskId, "planner", context, null, "tr-guardrail");

        assertThat(result).isEqualTo("# Báo cáo");
        assertThat(context.hasArtifact("critic.md")).isTrue();
        verify(criticAgent, times(1)).execute(any());
    }

    @Test
    @DisplayName("Adaptive Backtrack: Khi Retriever chạm trần retry do thiếu dữ liệu, tự động quay lui về Planner điều chỉnh đề cương")
    void testRetrieverExceededRetries_BacktracksToPlanner() {
        String taskId = "task-retriever-backtrack-01";
        Path taskDir = tempDir.resolve(taskId);
        TaskExecutionContext context = new TaskExecutionContext(taskId, "Yêu cầu vĩ mô", taskDir);

        // Planner lần 1 (đề cương vĩ mô) và lần 2 (đề cương thu hẹp bám sát dữ liệu thực tế)
        when(plannerAgent.execute(any()))
                .thenReturn(new AgentResult(taskId, "planner", true, "Đề cương vĩ mô (Kyoto, Florence...)", "PASS", null))
                .thenReturn(new AgentResult(taskId, "planner", true, "Đề cương thu hẹp (Ninh Bình cơ bản)", "PASS", null));
        when(supervisorBrain.evaluate(eq("planner"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "retriever", "Duyệt"));

        // Retriever thử 2 lần nhưng hệ thống không có dữ liệu -> Supervisor đánh giá RETRY_CURRENT
        // Khi Retriever chạm trần retry (maxPerAgentRetries = 2), Orchestrator chuyển về Planner
        // Sau đó lần 2 Planner chạy xong, Retriever chạy tiếp lần 3 và lần này Supervisor duyệt PASS sang Writer
        when(retrieverAgent.execute(any())).thenReturn(new AgentResult(taskId, "retriever", true, "Chỉ tìm thấy Ninh Binh 3 trang", "PASS", null));
        when(supervisorBrain.evaluate(eq("retriever"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.RETRY_CURRENT, "retriever", "Chưa đủ dữ liệu vĩ mô"))
                .thenReturn(new SupervisorDecision(DecisionAction.RETRY_CURRENT, "retriever", "Chưa đủ dữ liệu vĩ mô"))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "writer", "Dữ liệu thu hẹp đã khớp"));

        when(writerAgent.execute(any())).thenReturn(new AgentResult(taskId, "writer", true, "Báo cáo bám sát dữ liệu", "PASS", null));
        when(supervisorBrain.evaluate(eq("writer"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "critic", "Sang thẩm định"));

        when(criticAgent.execute(any())).thenReturn(new AgentResult(taskId, "critic", true, "Đạt chuẩn", "COMPLETE", null));
        when(supervisorBrain.evaluate(eq("critic"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.COMPLETE, "completed", "Nghiệm thu"));

        String result = orchestrator.runWorkflowLoop(taskId, "planner", context, null, "tr-backtrack-test");

        assertThat(result).isEqualTo("Báo cáo bám sát dữ liệu");
        // Planner đã được gọi 2 lần (lần đầu và lần sau khi backtrack)
        verify(plannerAgent, times(2)).execute(any());
        assertThat(context.hasArtifact("critic.md")).isTrue();
    }

    @Test
    @DisplayName("Quy tắc 3-strike Retriever: Nếu 3 lần đều không tìm thấy dữ liệu thì ngắt ngay, cập nhật COMPLETED và báo người dùng không có thông tin, không gọi Writer")
    void testRetrieverThreeStrikesNoData_TerminatesWorkflowWithCompletedStatus() {
        String taskId = "task-3strike-01";
        Path taskDir = tempDir.resolve(taskId);
        TaskExecutionContext context = new TaskExecutionContext(taskId, "Yêu cầu tài liệu không tồn tại", taskDir);

        // Planner hoàn thành lập đề cương
        when(plannerAgent.execute(any())).thenReturn(new AgentResult(taskId, "planner", true, "Đề cương nghiên cứu", "PASS", null));
        when(supervisorBrain.evaluate(eq("planner"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "retriever", "Duyệt đề cương"));

        // Retriever trả về noDataFound (hasData = false, content bắt đầu bằng NO_DATA_FOUND)
        AgentResult noDataResult = AgentResult.noDataFound(taskId, "retriever", "Không tìm thấy trong kho lưu trữ");
        when(retrieverAgent.execute(any())).thenReturn(noDataResult);
        when(supervisorBrain.evaluate(eq("retriever"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.RETRY_CURRENT, "retriever", "Thử lại tra cứu"));

        // Tạo orchestrator với maxGlobalRetries = 10 để đảm bảo việc dừng là do quy tắc 3-strike chứ không phải max global retries
        SupervisorOrchestrator testOrchestrator = new SupervisorOrchestrator(
                List.of(plannerAgent, retrieverAgent, writerAgent, criticAgent),
                supervisorBrain,
                taskRepository,
                auditTrailLogger,
                new org.springframework.core.task.SimpleAsyncTaskExecutor(),
                objectMapper,
                new com.vccorp.eap.service.report.PdfReportGeneratorService(),
                tempDir.toString(),
                10, // maxGlobalRetries
                5,  // maxPerAgentRetries
                1000L
        );

        String result = testOrchestrator.runWorkflowLoop(taskId, "planner", context, null, "tr-3strike");

        // Xác minh kết quả trả về đúng thông điệp thông báo không có dữ liệu
        assertThat(result).contains("Hệ thống đã thực hiện 3 lần tra cứu chuyên sâu");
        assertThat(result).contains("không tìm thấy thông tin hoặc tài liệu phù hợp");

        // Xác minh Writer và Critic TUYỆT ĐỐI không được gọi thực thi
        verify(writerAgent, never()).execute(any());
        verify(criticAgent, never()).execute(any());

        // Xác minh Retriever được gọi đúng 3 lần
        verify(retrieverAgent, times(3)).execute(any());

        // Xác minh không sinh file writer.pdf
        assertThat(Files.exists(taskDir.resolve("writer.pdf"))).isFalse();
    }

    @Test
    @DisplayName("Quy tắc 3-strike Retriever: Nếu lần 1, 2 không có dữ liệu nhưng lần 3 tìm thấy -> Tiếp tục chuyển sang Writer và hoàn thành báo cáo")
    void testRetrieverSucceedsOnThirdAttempt_ProceedsToWriter() {
        String taskId = "task-3strike-success-01";
        Path taskDir = tempDir.resolve(taskId);
        TaskExecutionContext context = new TaskExecutionContext(taskId, "Yêu cầu có dữ liệu ở lần 3", taskDir);

        // Planner
        when(plannerAgent.execute(any())).thenReturn(new AgentResult(taskId, "planner", true, "Đề cương", "PASS", null));
        when(supervisorBrain.evaluate(eq("planner"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "retriever", "Duyệt đề cương"));

        // Retriever lần 1, 2 không có dữ liệu; lần 3 có dữ liệu
        AgentResult noData1 = AgentResult.noDataFound(taskId, "retriever", "Lần 1 không thấy");
        AgentResult noData2 = AgentResult.noDataFound(taskId, "retriever", "Lần 2 không thấy");
        AgentResult successData = new AgentResult(taskId, "retriever", true, "Căn cứ pháp lý đầy đủ", "PASS", null);

        when(retrieverAgent.execute(any()))
                .thenReturn(noData1)
                .thenReturn(noData2)
                .thenReturn(successData);

        when(supervisorBrain.evaluate(eq("retriever"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.RETRY_CURRENT, "retriever", "Thử lại lần 1"))
                .thenReturn(new SupervisorDecision(DecisionAction.RETRY_CURRENT, "retriever", "Thử lại lần 2"))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "writer", "Dữ liệu lần 3 đã đủ"));

        // Writer & Critic
        when(writerAgent.execute(any())).thenReturn(new AgentResult(taskId, "writer", true, "Bản thảo báo cáo", "PASS", null));
        when(supervisorBrain.evaluate(eq("writer"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "critic", "Chuyển critic"));

        when(criticAgent.execute(any())).thenReturn(new AgentResult(taskId, "critic", true, "Duyệt 100%", "COMPLETE", null));
        when(supervisorBrain.evaluate(eq("critic"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.COMPLETE, "completed", "Nghiệm thu toàn phần"));

        SupervisorOrchestrator testOrchestrator = new SupervisorOrchestrator(
                List.of(plannerAgent, retrieverAgent, writerAgent, criticAgent),
                supervisorBrain,
                taskRepository,
                auditTrailLogger,
                new org.springframework.core.task.SimpleAsyncTaskExecutor(),
                objectMapper,
                new com.vccorp.eap.service.report.PdfReportGeneratorService(),
                tempDir.toString(),
                10,
                5,
                1000L
        );

        String result = testOrchestrator.runWorkflowLoop(taskId, "planner", context, null, "tr-3strike-success");

        assertThat(result).isEqualTo("Bản thảo báo cáo");
        verify(retrieverAgent, times(3)).execute(any());
        verify(writerAgent, times(1)).execute(any());
        verify(criticAgent, times(1)).execute(any());
        assertThat(context.hasArtifact("writer.md")).isTrue();
        assertThat(context.hasArtifact("critic.md")).isTrue();
    }

    @Test
    @DisplayName("Chaos Command Test: Writer bị xóa sạch nội dung bởi cờ lệnh, Supervisor ra lệnh RETRY_CURRENT và Writer viết lại thành công")
    void testWriterContentWiped_SupervisorTriggersRetryAndRecovers() throws IOException {
        String taskId = "task-chaos-writer-01";
        Path taskDir = tempDir.resolve(taskId);
        TaskExecutionContext context = new TaskExecutionContext(taskId, "Soạn chính sách nhân sự", taskDir);

        Path flagDir = tempDir.resolve("flags");
        Files.createDirectories(flagDir);
        Path writerFlag = flagDir.resolve("chaos_wipe_writer");
        Files.createFile(writerFlag);

        com.vccorp.eap.supervisor.chaos.AgentExecutionChaosHook testHook = new com.vccorp.eap.supervisor.chaos.AgentExecutionChaosHook();
        org.springframework.test.util.ReflectionTestUtils.setField(testHook, "enabled", true);
        org.springframework.test.util.ReflectionTestUtils.setField(testHook, "flagDir", flagDir.toString());

        SupervisorOrchestrator chaosOrchestrator = new SupervisorOrchestrator(
                List.of(plannerAgent, retrieverAgent, writerAgent, criticAgent),
                supervisorBrain,
                taskRepository,
                auditTrailLogger,
                new org.springframework.core.task.SimpleAsyncTaskExecutor(),
                objectMapper,
                new com.vccorp.eap.service.report.PdfReportGeneratorService(),
                testHook,
                tempDir.toString(),
                5,
                3,
                1000L
        );

        // Planner
        when(plannerAgent.execute(any()))
                .thenReturn(new AgentResult(taskId, "planner", true, "# Đề cương", "PASS", null));
        when(supervisorBrain.evaluate(eq("planner"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "retriever", "Đề cương đạt"));

        // Retriever
        when(retrieverAgent.execute(any()))
                .thenReturn(new AgentResult(taskId, "retriever", true, "Dữ liệu chính sách", "PASS", null));
        when(supervisorBrain.evaluate(eq("retriever"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.PASS, "writer", "Dữ liệu đạt"));

        // Writer: Lần 1 sinh bài nhưng sẽ bị hook xóa rỗng. Lần 2 viết lại hoàn chỉnh sau khi gỡ cờ.
        AgentResult writerAttempt1 = new AgentResult(taskId, "writer", true, "# Bản thảo bài viết ban đầu", "PASS", null);
        AgentResult writerAttempt2 = new AgentResult(taskId, "writer", true, "# Bản thảo bài viết hoàn thiện lần 2", "PASS", null);

        when(writerAgent.execute(any()))
                .thenAnswer(inv -> {
                    return writerAttempt1;
                })
                .thenAnswer(inv -> {
                    return writerAttempt2;
                });

        when(supervisorBrain.evaluate(eq("writer"), any(), any()))
                .thenAnswer(inv -> {
                    AgentResult res = inv.getArgument(1);
                    // Lần 1: nội dung bị hook xóa rỗng
                    if (res.content() == null || res.content().isBlank()) {
                        // Sau khi Supervisor bắt lỗi lần 1, người dùng gỡ cờ để lần 2 thành công
                        Files.deleteIfExists(writerFlag);
                        return new SupervisorDecision(DecisionAction.RETRY_CURRENT, "writer", "Tác tử chưa sinh nội dung hoặc bị xóa");
                    }
                    return new SupervisorDecision(DecisionAction.PASS, "critic", "Bản thảo lần 2 hoàn chỉnh");
                });

        // Critic
        when(criticAgent.execute(any()))
                .thenReturn(new AgentResult(taskId, "critic", true, "Đạt chuẩn 100%", "COMPLETE", null));
        when(supervisorBrain.evaluate(eq("critic"), any(), any()))
                .thenReturn(new SupervisorDecision(DecisionAction.COMPLETE, "completed", "Nghiệm thu toàn phần"));

        String result = chaosOrchestrator.runWorkflowLoop(taskId, "planner", context, null, "tr-chaos-01");

        assertThat(result).isEqualTo("# Bản thảo bài viết hoàn thiện lần 2");
        verify(writerAgent, times(2)).execute(any());
        verify(criticAgent, times(1)).execute(any());
        assertThat(context.getRetryCount()).isEqualTo(1);
        assertThat(context.getArtifact("writer.md")).isEqualTo("# Bản thảo bài viết hoàn thiện lần 2");
    }
}
