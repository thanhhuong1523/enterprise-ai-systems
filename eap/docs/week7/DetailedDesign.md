# TÀI LIỆU THIẾT KẾ CHI TIẾT (DETAILED DESIGN DESCRIPTION - DDD)
**Tuần 7: Mạng Lưới Đa Tác Tử Phối Hợp & Bền Vững Trạng Thái (Multi-Agent Persistence & Orchestration)**

---

## 1. Thông Tin Tài Liệu & Kiểm Soát (Document Control)

### 1.1. Thông Tin Tài Liệu
| Thuộc tính | Chi tiết tài liệu |
| :--- | :--- |
| **Mã tài liệu** | **DDD-EAP-W7-001** |
| **Tiêu đề Tài liệu** | Tài liệu Thiết kế Chi tiết Phân hệ Điều Phối Đa Tác Tử Phân Cấp & Bền Vững Trạng Thái |
| **Dự án** | Nền tảng Doanh nghiệp VCC (VCC Enterprise AI Platform - VCC-EAP) |
| **Phân hệ** | Hierarchical Multi-Agent Supervisor & State Persistence Subsystem |
| **Phiên bản** | **2.0 (Official Baseline)** |
| **Trạng thái** | **ĐÃ PHÊ DUYỆT (APPROVED)** |
| **Ngày phát hành** | 2026-09-24 |
| **Khung tiêu chuẩn** | **IEEE Std 1016-2009** (Systems Design — Software Design Descriptions); **C4 Model** (Component View L3 & Code View L4). |

### 1.2. Lịch Sử Sửa Đổi (Revision History)
| Phiên bản | Ngày | Tác giả | Tóm tắt Nội dung Sửa đổi |
| :--- | :--- | :--- | :--- |
| 1.0 | 2026-09-22 | Senior Software Engineer | Bản thiết kế chi tiết cơ sở: đặc tả các lớp điều phối Supervisor, giao diện WorkerAgent và bảng dữ liệu. |
| 1.1 | 2026-09-23 | Lead Technical Architect | Bổ sung thiết kế bảng dữ liệu, cấu trúc thư mục artifacts và thuật toán Crash Recovery. |
| **2.0** | **2026-09-24** | **Lead Technical Architect** | Chuẩn hóa toàn diện theo chuẩn IEEE 1016-2009 và C4 Level 3/4; hoàn thiện các bảng đặc tả lớp, biểu đồ tuần tự, hợp đồng giao diện, ma trận truy vết yêu cầu; tối ưu hóa cho mô hình triển khai đơn máy chủ (Single-Server): chuẩn hóa schema audit-trail.jsonl lưu trọn vẹn content/thought/output, cải tiến thuật toán cắt tỉa thông minh Context Window trong TaskExecutionContext, và bổ sung dịch vụ định kỳ dọn dẹp đĩa cứng TaskStorageCleanupScheduler. |

---

## 2. Kiến Trúc Thành Phần C4 Level 3 (Component View - IEEE 1016 Composition Viewpoint)

### 2.1. Phân Rã Thành Phần & Trách Nhiệm (Component Breakdown & Responsibilities)

Phân hệ Tuần 7 bao gồm 10 thành phần logic cốt lõi đảm nhiệm toàn bộ vòng đời tiếp nhận yêu cầu, phân loại ý định, điều phối đa tác tử, duy trì trạng thái bền vững và tự động phục hồi sau sự cố:

| STT | Tên Thành Phần | Gói Mã Nguồn (Package) | Trách Nhiệm Thiết Kế Cốt Lõi |
| :--- | :--- | :--- | :--- |
| **1** | `MultiAgentIntentClassifier` | `com.vccorp.eap.classifier` | Phân tích câu lệnh của người dùng qua mô hình LLM siêu nhẹ để phân loại yêu cầu: `STANDARD` (chuyển sang RAG/MCP) hoặc `DEEP_RESEARCH` (kích hoạt Supervisor). |
| **2** | `SupervisorOrchestrator` | `com.vccorp.eap.supervisor` | Đóng vai trò tổng công trình sư trung tâm; quản trị vòng lặp điều phối tuần tự giữa 4 Worker Agent, cập nhật cơ sở dữ liệu, quản lý nhịp tim và kiểm soát timeout từng bước. |
| **3** | `SupervisorReasoningEngine` | `com.vccorp.eap.supervisor` | Bộ não suy luận độc lập của Supervisor; đánh giá chất lượng sản phẩm trung gian của từng Worker Agent và ra quyết định chuyển tuyến (`PASS`, `RETRY_CURRENT`, `BACKTRACK`, `COMPLETE`). |
| **4** | `TaskExecutionContext` | `com.vccorp.eap.supervisor` | Ngữ cảnh thực thi trong bộ nhớ RAM; tích lũy các tài liệu chính thức (`artifacts`), đếm số lần thử lại toàn cục và cục bộ, lưu giữ chỉ đạo sửa đổi (`lastFeedback`). |
| **5** | `WorkflowStep` | `com.vccorp.eap.supervisor` | Enum định nghĩa các bước trong chuỗi nghiệp vụ (`PLANNER`, `RETRIEVER`, `WRITER`, `CRITIC`); tích hợp hàm phân giải dữ liệu đầu vào an toàn (`inputResolver`) và phân giải an toàn chống hallucination. |
| **6** | `WorkerAgent` (Interface) | `com.vccorp.eap.agent` | Giao diện chuẩn mực cho các tác tử thừa hành; định nghĩa phương thức thực thi `execute()`, thủ tục tự tăng phiên bản ghi tệp nháp `writeTmpFile()`, và bộ phân tích cú pháp JSON in-RAM. |
| **7** | `WorkerAgent Implementations` | `com.vccorp.eap.agent.impl` | Bộ 4 tác tử chuyên môn hóa: `PlannerAgent` (lập đề cương), `RetrieverAgent` (tra cứu tri thức), `WriterAgent` (soạn thảo báo cáo), `CriticAgent` (phản biện chống bịa đặt). |
| **8** | `CrashRecoveryManager` | `com.vccorp.eap.recovery` | Lắng nghe sự kiện `ApplicationReadyEvent`; quét các tác vụ dở dang (`RUNNING`, `RETRYING`) trong DB, tái nạp ngữ cảnh từ đĩa và kích hoạt tiếp tục luồng xử lý. |
| **9** | `TaskRepository` & `TaskEntity` | `com.vccorp.eap.repository` / `model` | Tầng truy cập dữ liệu quan hệ (Spring Data JPA); thao tác với bảng `tbl_tasks` trong PostgreSQL để lưu vết trạng thái điều phối siêu nhẹ. |
| **10** | `ResilienceEngineFacade` | `com.vccorp.eap.mcp.resilience` | Đường ống kháng lỗi cú pháp dữ liệu LLM trong RAM (kế thừa từ Tuần 6); bảo vệ tiến trình JVM đạt tỷ lệ sập Crash Rate = 0%. |
| **11** | `TaskStorageCleanupScheduler` | `com.vccorp.eap.storage` | Tác vụ định kỳ chạy ngầm (Scheduled Task) trên máy chủ duy nhất; tự động quét và dọn dẹp các tệp nháp `tmp-vN.md` của các tác vụ hoàn tất quá 30 ngày, chống tràn ổ cứng. |

---

### 2.2. Cấu Trúc Gói Mã Nguồn (Package Structure)

```
eap/src/main/java/com/vccorp/eap/
├── agent/
│   ├── WorkerAgent.java                        // Giao diện chung cho Worker Agents
│   ├── dto/
│   │   ├── AgentRequest.java                   // Record đầu vào gửi tới Worker Agent
│   │   └── AgentResult.java                    // Record kết quả trả về từ Worker Agent
│   └── impl/
│       ├── PlannerAgent.java                   // Tác tử lập kế hoạch và đề cương
│       ├── RetrieverAgent.java                 // Tác tử tra cứu văn bản và trích dẫn
│       ├── WriterAgent.java                    // Tác tử soạn thảo báo cáo chính sách
│       └── CriticAgent.java                    // Tác tử phản biện độc lập chống bịa đặt
├── classifier/
│   └── MultiAgentIntentClassifier.java         // Phân loại ý định Deep Research qua LLM
├── model/
│   └── TaskEntity.java                         // Thực thể JPA bảng tbl_tasks trong PostgreSQL
├── recovery/
│   └── CrashRecoveryManager.java               // Dịch vụ tự động phục hồi tác vụ sau sập nguồn
├── repository/
│   └── TaskRepository.java                     // Spring Data JPA Repository cho bảng tbl_tasks
├── storage/
│   └── TaskStorageCleanupScheduler.java        // Tác vụ định kỳ dọn dẹp các tệp nháp cũ > 30 ngày
└── supervisor/
    ├── DecisionAction.java                     // Enum phán quyết: PASS, RETRY_CURRENT, BACKTRACK, COMPLETE
    ├── SupervisorDecision.java                 // Record kết quả suy luận của Supervisor
    ├── SupervisorReasoningEngine.java          // Động cơ suy luận thẩm định chất lượng
    ├── SupervisorOrchestrator.java             // Bộ điều phối vòng lặp trung tâm
    ├── TaskExecutionContext.java               // Quản lý ngữ cảnh và bộ nhớ RAM của Task
    └── WorkflowStep.java                       // Enum định nghĩa bước và phân giải input
```

---

### 2.3. Sơ Đồ Kiến Trúc Thành Phần (C4 Level 3 Component Diagram)

```mermaid
graph TB
    subgraph ClientLayer["Lớp Giao Tiếp Người Dùng"]
        ChatUI["ChatWidget (Khung Chat SPA)"]
    end

    subgraph IngressRoutingLayer["Lớp Tiếp Nhận & Phân Tuyến"]
        StreamCtrl["AssistantStreamController<br/><i>(POST /api/v1/ai/assistant/chat/stream)</i>"]
        Classifier["MultiAgentIntentClassifier<br/><i>(LLM Intent Detection)</i>"]
        LegacyOrch["AgentOrchestratorImpl<br/><i>(RAG / MCP Router)</i>"]
    end

    subgraph SupervisorSubsystem["Phân Hệ Đầu Não Giám Sát (Supervisor Core)"]
        Supervisor["SupervisorOrchestrator<br/><i>(Vòng lặp điều phối chính)</i>"]
        Brain["SupervisorReasoningEngine<br/><i>(Thẩm định độc lập & Phán quyết)</i>"]
        TaskContext["TaskExecutionContext<br/><i>(Quản trị RAM Context & Thăng cấp file)</i>"]
        StepDef["WorkflowStep<br/><i>(Enum phân giải input)</i>"]
        HeartbeatWorker["Heartbeat Virtual Worker<br/><i>(15s Ping Emitter)</i>"]
    end

    subgraph WorkerAgentsSubsystem["Phân Hệ Tác Tử Chuyên Môn (Worker Agents)"]
        Planner["PlannerAgent<br/><i>(Lập đề cương)</i>"]
        Retriever["RetrieverAgent<br/><i>(Tra cứu tri thức)</i>"]
        Writer["WriterAgent<br/><i>(Soạn thảo báo cáo)</i>"]
        Critic["CriticAgent<br/><i>(Phản biện độc lập)</i>"]
        Resilience["ResilienceEngineFacade<br/><i>(Vá lỗi JSON in-RAM)</i>"]
    end

    subgraph PersistenceSubsystem["Phân Hệ Bền Vững & Khôi Phục (Dual Persistence)"]
        TaskRepo["TaskRepository<br/><i>(Spring Data JPA)</i>"]
        PostgresTable[("Bảng 'tbl_tasks'<br/><i>(PostgreSQL DB)</i>")]
        DiskStorage[("Thư mục 'tasks/{id}/'<br/><i>(Local File System)</i>")]
        RecoveryMgr["CrashRecoveryManager<br/><i>(@EventListener ApplicationReady)</i>"]
    end

    ChatUI -->|"POST stream request"| StreamCtrl
    StreamCtrl -->|"streamChat()"| LegacyOrch
    LegacyOrch -->|"isDeepResearch()"| Classifier
    Classifier -->|"True"| Supervisor
    Classifier -->|"False"| LegacyOrch

    Supervisor -->|"Khởi chạy luồng nhịp tim"| HeartbeatWorker
    HeartbeatWorker -.->|"SSE event: heartbeat"| ChatUI
    Supervisor -->|"SSE events: status, result"| ChatUI

    Supervisor -->|"Quản lý vòng lặp"| TaskContext
    Supervisor -->|"Phân giải bước"| StepDef
    Supervisor -->|"Thẩm định kết quả"| Brain

    Supervisor -->|"execute(AgentRequest)"| Planner
    Supervisor -->|"execute(AgentRequest)"| Retriever
    Supervisor -->|"execute(AgentRequest)"| Writer
    Supervisor -->|"execute(AgentRequest)"| Critic

    Planner -.->|"parse & recover"| Resilience
    Retriever -.->|"parse & recover"| Resilience
    Writer -.->|"parse & recover"| Resilience
    Critic -.->|"parse & recover"| Resilience

    Planner -->|"Ghi tmp-vN.md"| DiskStorage
    Retriever -->|"Ghi tmp-vN.md"| DiskStorage
    Writer -->|"Ghi tmp-vN.md"| DiskStorage
    Critic -->|"Ghi tmp-vN.md"| DiskStorage

    TaskContext -->|"Thăng cấp *.md"| DiskStorage
    Supervisor -->|"Lưu trạng thái task"| TaskRepo
    TaskRepo -->|"SQL CRUD"| PostgresTable

    RecoveryMgr -->|"Quét task RUNNING"| TaskRepo
    RecoveryMgr -->|"Nạp *.md vào RAM"| DiskStorage
    RecoveryMgr -->|"resumeWorkflow()"| Supervisor

    style ClientLayer fill:#E1F5FE,stroke:#0288D1,stroke-width:1px
    style IngressRoutingLayer fill:#E8EAF6,stroke:#3F51B5,stroke-width:1px
    style SupervisorSubsystem fill:#E8F5E9,stroke:#2E7D32,stroke-width:2px
    style WorkerAgentsSubsystem fill:#FFF9C4,stroke:#FBC02D,stroke-width:1px
    style PersistenceSubsystem fill:#FFF3E0,stroke:#FF9800,stroke-width:1px
```

---

## 3. Đặc Tả Thiết Kế Lớp C4 Level 4 (Code View - IEEE 1016 Logical Viewpoint)

### 3.1. Sơ Đồ Lớp Chi Tiết (Detailed UML Class Diagram)

```mermaid
classDiagram
    direction TB

    class WorkerAgent {
        <<interface>>
        +getAgentType() String
        +execute(AgentRequest request) AgentResult
        +writeTmpFile(Path taskDir, String content) int
        +parseRawJsonWithResilience(String taskId, String rawJson, ResilienceEngineFacade facade, ObjectMapper mapper) AgentResult
    }

    class PlannerAgent {
        -ChatClient chatClient
        -ResilienceEngineFacade resilienceEngine
        -ObjectMapper objectMapper
        +getAgentType() String
        +execute(AgentRequest request) AgentResult
    }

    class RetrieverAgent {
        -ChatClient chatClient
        -RetrievalService retrievalService
        -ResilienceEngineFacade resilienceEngine
        -ObjectMapper objectMapper
        +getAgentType() String
        +execute(AgentRequest request) AgentResult
    }

    class WriterAgent {
        -ChatClient chatClient
        -ResilienceEngineFacade resilienceEngine
        -ObjectMapper objectMapper
        +getAgentType() String
        +execute(AgentRequest request) AgentResult
    }

    class CriticAgent {
        -ChatClient chatClient
        -ResilienceEngineFacade resilienceEngine
        -ObjectMapper objectMapper
        +getAgentType() String
        +execute(AgentRequest request) AgentResult
    }

    WorkerAgent <|.. PlannerAgent
    WorkerAgent <|.. RetrieverAgent
    WorkerAgent <|.. WriterAgent
    WorkerAgent <|.. CriticAgent

    class SupervisorOrchestrator {
        -Map~String, WorkerAgent~ agentRegistry
        -SupervisorReasoningEngine supervisorBrain
        -TaskRepository taskRepository
        -AsyncTaskExecutor mcpTaskExecutor
        -Path storageBasePath
        -int MAX_GLOBAL_RETRIES = 5
        -int MAX_PER_AGENT_RETRIES = 2
        -long STEP_TIMEOUT_MS = 60000
        +executeWorkflowStream(String userRequest, SseEmitter emitter, SecurityContext securityContext) void
        +resumeWorkflow(String taskId, String currentAgentKey, TaskExecutionContext context) String
        -runWorkflowLoop(String taskId, String startAgentKey, TaskExecutionContext context, SseEmitter emitter) String
        -executeAgentWithTimeout(WorkerAgent agent, AgentRequest request, String taskId, String agentKey) AgentResult
        -startHeartbeat(SseEmitter emitter, AtomicBoolean stopFlag) void
        -updateDbState(String taskId, String status, String currentAgent, int retryCount, String lastError) void
    }

    class SupervisorReasoningEngine {
        -ChatClient chatClient
        +evaluate(String currentAgent, AgentResult result, TaskExecutionContext context) SupervisorDecision
    }

    class TaskExecutionContext {
        -String taskId
        -String userRequest
        -Path taskDir
        -Map~String, String~ artifacts
        -Map~String, Integer~ agentRetries
        -int retryCount
        -String lastFeedback
        +promoteToOfficial(String fileName, String content) void
        +getArtifact(String fileName) String
        +hasArtifact(String fileName) boolean
        +incrementRetry() int
        +incrementAgentRetry(String agentKey) int
        +isAgentRetryExceeded(String agentKey, int maxPerAgent) boolean
        +getArtifactsSummary() String
        +clearFeedback() void
    }

    class WorkflowStep {
        <<enumeration>>
        PLANNER
        RETRIEVER
        WRITER
        CRITIC
        -String agentKey
        -String artifactName
        -Function~TaskExecutionContext, String~ inputResolver
        +getAgentKey() String
        +getArtifactName() String
        +resolveInput(TaskExecutionContext ctx) String
        +fromAgentKey(String key)$ WorkflowStep
    }

    class CrashRecoveryManager {
        -TaskRepository taskRepository
        -SupervisorOrchestrator supervisorOrchestrator
        -Path storageBasePath
        +onApplicationReady(ApplicationReadyEvent event) void
        +recoverInterruptedTasks() void
    }

    class TaskEntity {
        -String taskId
        -String userRequest
        -String status
        -String currentAgent
        -int retryCount
        -String lastError
        -Instant createdAt
        -Instant updatedAt
    }

    class DecisionAction {
        <<enumeration>>
        PASS
        RETRY_CURRENT
        BACKTRACK
        COMPLETE
    }

    class SupervisorDecision {
        <<record>>
        +DecisionAction action
        +String nextAgent
        +String reason
    }

    class AgentRequest {
        <<record>>
        +String taskId
        +String userRequest
        +String input
    }

    class AgentResult {
        <<record>>
        +String taskId
        +String agent
        +boolean accepted
        +String content
        +String nextAction
        +String error
    }

    SupervisorOrchestrator --> SupervisorReasoningEngine : Sử dụng để thẩm định
    SupervisorOrchestrator --> TaskExecutionContext : Quản lý trạng thái
    SupervisorOrchestrator --> WorkflowStep : Phân giải bước
    SupervisorOrchestrator o-- WorkerAgent : Điều phối thực thi
    SupervisorReasoningEngine --> SupervisorDecision : Sinh ra phán quyết
    SupervisorDecision --> DecisionAction : Chứa hành động
    SupervisorOrchestrator ..> AgentRequest : Tạo yêu cầu
    SupervisorOrchestrator ..> AgentResult : Tiếp nhận kết quả
    CrashRecoveryManager --> SupervisorOrchestrator : Kích hoạt resumeWorkflow
    CrashRecoveryManager --> TaskEntity : Truy vấn DB
```

---

### 3.2. Bảng Đặc Tả Chi Tiết Các Lớp & Record (Detailed Class Specifications)

#### 1. Lớp `SupervisorOrchestrator`
* **Gói mã nguồn**: `com.vccorp.eap.supervisor`
* **Mục đích**: Thành phần trung tâm quản trị toàn bộ vòng đời tác vụ đa tác tử, thực hiện luân chuyển trạng thái, điều phối luồng ảo, bắn nhịp tim và giao tiếp cơ sở dữ liệu.
* **Các thuộc tính chính**:
  - `agentRegistry` (`Map<String, WorkerAgent>`): Bảng tra cứu động các bean WorkerAgent dựa trên Spring Context.
  - `supervisorBrain` (`SupervisorReasoningEngine`): Động cơ suy luận thẩm định chất lượng.
  - `taskRepository` (`TaskRepository`): Tầng truy xuất dữ liệu lưu vết bảng `tbl_tasks`.
  - `mcpTaskExecutor` (`AsyncTaskExecutor`): Bộ thực thi luồng ảo Java 21 hỗ trợ kế thừa `SecurityContext`.
  - `storageBasePath` (`Path`): Đường dẫn tuyệt đối tới thư mục gốc lưu trữ artifacts (`./tasks`).
  - Hạn mức: `MAX_GLOBAL_RETRIES = 5`, `MAX_PER_AGENT_RETRIES = 2`, `STEP_TIMEOUT_MS = 60000L`.
* **Các phương thức chính**:

| Tên Phương Thức | Tham Số Đầu Vào | Kiểu Trả Về | Mô Tả Nghiệp Vụ Chi Tiết |
| :--- | :--- | :--- | :--- |
| `executeWorkflowStream` | `String userRequest`, `SseEmitter emitter`, `SecurityContext securityContext` | `void` | Khởi tạo mã tác vụ UUID ngẫu nhiên; ghi nhận trạng thái `RUNNING` vào DB; kích hoạt một Virtual Thread độc lập, gắn bộ phát nhịp tim và khởi chạy `runWorkflowLoop`. |
| `resumeWorkflow` | `String taskId`, `String currentAgentKey`, `TaskExecutionContext context` | `String` | Phục hồi tác vụ sau sự cố sập nguồn; kiểm tra tệp artifact của tác tử hiện tại đã có trên đĩa hay chưa; nếu đã có, gọi `supervisorBrain` thẩm định để lấy bước tiếp theo; nếu chưa có, tiếp tục chạy lại từ tác tử đó. |
| `runWorkflowLoop` | `String taskId`, `String startAgentKey`, `TaskExecutionContext context`, `SseEmitter emitter` | `String` | Vòng lặp điều phối chính: kiểm tra hạn mức retry, phân giải `WorkflowStep`, gọi `executeAgentWithTimeout`, thẩm định qua `supervisorBrain`, thăng cấp artifact khi `PASS`/`COMPLETE`, hoặc tăng chỉ số retry khi `RETRY`/`BACKTRACK`. |
| `executeAgentWithTimeout` | `WorkerAgent agent`, `AgentRequest req`, `String taskId`, `String agentKey` | `AgentResult` | Đóng gói lời gọi tác tử trong `CompletableFuture` với thời gian chờ cứng 60s; nếu quá hạn, tự động trả về `AgentResult` thất bại kèm lỗi quá hạn để Supervisor xử lý thử lại. |
| `startHeartbeat` | `SseEmitter emitter`, `AtomicBoolean stopFlag` | `void` | Kích hoạt Virtual Thread chạy ngầm; định kỳ mỗi 15 giây gửi sự kiện SSE `heartbeat` tới Client cho đến khi cờ `stopFlag` được bật thành `true`. |

---

#### 2. Lớp `SupervisorReasoningEngine`
* **Gói mã nguồn**: `com.vccorp.eap.supervisor`
* **Mục đích**: Bộ não thẩm định khách quan của Supervisor, sử dụng mô hình LLM độc lập để đánh giá kết quả của Worker Agent đối chiếu với đề cương, dữ liệu trích dẫn và yêu cầu ban đầu.
* **Phương thức chính**:

| Tên Phương Thức | Tham Số Đầu Vào | Kiểu Trả Về | Mô Tả Logic Xử Lý |
| :--- | :--- | :--- | :--- |
| `evaluate` | `String currentAgent`, `AgentResult result`, `TaskExecutionContext context` | `SupervisorDecision` | Xây dựng prompt chứa yêu cầu gốc, kết quả bước vừa chạy, toàn bộ tóm tắt các artifacts hiện có; yêu cầu LLM đóng vai trò Supervisor đánh giá theo tiêu chuẩn 4 tác tử; trả về đối tượng `SupervisorDecision` (gồm `action`, `nextAgent`, `reason`). |

---

#### 3. Lớp `TaskExecutionContext`
* **Gói mã nguồn**: `com.vccorp.eap.supervisor`
* **Mục đích**: Quản lý vòng đời dữ liệu trong bộ nhớ RAM cho một tác vụ cụ thể, đóng vai trò cầu nối đồng bộ giữa bộ nhớ RAM và ổ lưu trữ cục bộ.
* **Các phương thức chính**:

| Tên Phương Thức | Tham Số | Kiểu Trả Về | Mô Tả Chi Tiết |
| :--- | :--- | :--- | :--- |
| `promoteToOfficial` | `String fileName`, `String content` | `void` | Lưu nội dung văn bản vào bảng `artifacts` trong RAM đồng thời ghi trực tiếp tệp chính thức (ví dụ: `planner.md`) xuống thư mục đĩa `tasks/{taskId}/`. |
| `getArtifact` | `String fileName` | `String` | Lấy nội dung tài liệu chính thức từ RAM Context (đảm bảo Zero-Disk-Read trong điều phối thông thường). |
| `incrementRetry` | *(Không có)* | `int` | Tăng chỉ số đếm số lần thử lại toàn cục của tác vụ và trả về giá trị mới. |
| `incrementAgentRetry` | `String agentKey` | `int` | Tăng chỉ số đếm số lần thử lại cục bộ riêng cho tác tử được chỉ định. |
| `isAgentRetryExceeded` | `String agentKey`, `int maxPerAgent` | `boolean` | Kiểm tra xem một tác tử cụ thể đã vượt quá hạn mức thử lại cục bộ hay chưa (mặc định trần là 2 lần). |
| `getArtifactsSummary` | *(Không có)* | `String` | Tổng hợp bản tóm tắt các artifacts hiện có theo chiến lược Context Window thông minh: giữ trọn vẹn `planner.md` (<1,500 ký tự) và `critic.md`, cắt tỉa `retriever.md` tối đa 2,500 ký tự đầu và `writer.md` tối đa 4,000 ký tự đầu (kèm độ dài còn lại). Tổng dung lượng gửi sang Supervisor Brain luôn được kiểm soát trong khoảng 8,000 - 10,000 ký tự (~2,500 tokens), bảo vệ an toàn Token Window. |


---

#### 4. Enum `WorkflowStep`
* **Gói mã nguồn**: `com.vccorp.eap.supervisor`
* **Mục đích**: Định nghĩa cấu trúc từng bước trong chu trình làm việc và chứa logic tổng hợp ngữ cảnh đầu vào (`inputResolver`) tương ứng:
  - `PLANNER`: Tệp đích `planner.md`; tổng hợp yêu cầu gốc và chỉ đạo sửa đổi (nếu có).
  - `RETRIEVER`: Tệp đích `retriever.md`; trích xuất `planner.md` từ RAM và kèm chỉ đạo tra cứu bổ sung.
  - `WRITER`: Tệp đích `writer.md`; trích xuất `planner.md`, `retriever.md`, `critic.md` (nếu có) và chỉ đạo chỉnh sửa.
  - `CRITIC`: Tệp đích `critic.md`; trích xuất bộ ba đối soát: `planner.md`, `retriever.md` và `writer.md`.
* **Phương thức tĩnh an toàn**:
  - `fromAgentKey(String key)`: Chuyển đổi từ chuỗi khóa tác tử sang enum tương ứng. Ném ngoại lệ `IllegalArgumentException` rõ ràng nếu gặp khóa lạ, loại trừ triệt để nguy cơ LLM Hallucination tự sinh tên bước lạ.

---

#### 5. Giao Diện `WorkerAgent` & Các Lớp Triển Khai
* **Gói mã nguồn**: `com.vccorp.eap.agent`
* **Các phương thức mặc định (default methods)**:
  - `writeTmpFile(Path taskDir, String content)`: Sử dụng Java NIO quét thư mục `tasks/{taskId}/`, tìm kiếm các tệp có mẫu tên `{agent}-tmp-v{n}.md`, xác định $v_{\text{max}}$, tăng lên $v_{\text{next}} = v_{\text{max}} + 1$, và ghi tệp nháp mới xuống đĩa. Trả về số phiên bản vừa ghi.
  - `parseRawJsonWithResilience(String taskId, String rawJson, ResilienceEngineFacade resilienceEngine, ObjectMapper mapper)`: Đưa chuỗi thô từ LLM qua bộ vá lỗi 4 tầng in-RAM; nếu thành công ánh xạ thành `AgentResult`, nếu thất bại đóng gói lỗi thành kết quả yêu cầu thử lại (`RETRY_CURRENT`).
* **Đặc tả 4 lớp triển khai (`com.vccorp.eap.agent.impl`)**:
  - `PlannerAgent`: Prompt chuyên biệt cho việc phân rã đề bài thành 5 thành phần: Mục tiêu, Phạm vi, Câu hỏi nghiên cứu, Khung phân tích và Cấu trúc dự kiến.
  - `RetrieverAgent`: Sử dụng `RetrievalService` kết hợp LLM để tra cứu kho tri thức vector, tổng hợp các đoạn trích dẫn có căn cứ văn bản rõ ràng.
  - `WriterAgent`: Soạn thảo báo cáo bằng Markdown chuyên nghiệp, chia chương mục rõ ràng, tích hợp toàn bộ căn cứ và trích dẫn thu thập được.
  - `CriticAgent`: Hoạt động như một thẩm định viên độc lập; kiểm tra từng luận điểm của Writer đối chiếu với dữ liệu Retriever; trả về quyết định `APPROVED` hoặc chỉ rõ các lỗi mâu thuẫn/bịa đặt cần khắc phục.

---

#### 6. Lớp `CrashRecoveryManager`
* **Gói mã nguồn**: `com.vccorp.eap.recovery`
* **Mục đích**: Đảm bảo cam kết SLA phục hồi sau sự cố sập nguồn đạt 100%.
* **Logic thực thi**:
  - Lắng nghe `@EventListener(ApplicationReadyEvent.class)`.
  - Thực thi truy vấn `taskRepository.findByStatusIn(List.of("RUNNING", "RETRYING"))`.
  - Với mỗi tác vụ dở dang, tạo đối tượng `TaskExecutionContext`, quét thư mục `tasks/{taskId}/` để nạp các tệp `*.md` đã có vào RAM.
  - Cập nhật số lần retry trong DB (`retryCount++`, `lastError = "Auto-recovered after crash"`).
  - Gọi `supervisorOrchestrator.resumeWorkflow(taskId, task.getCurrentAgent(), context)` để tiếp tục hoàn thành tác vụ.

---

#### 7. Cấu Trúc Các DTO Hợp Đồng Dữ Liệu
* **`AgentRequest`** (`record` trong `com.vccorp.eap.agent.dto`):
  - `taskId` (`String`): Mã định danh duy nhất của tác vụ.
  - `userRequest` (`String`): Câu lệnh yêu cầu nguyên bản của người dùng.
  - `input` (`String`): Ngữ cảnh đầu vào đã được Supervisor tổng hợp an toàn từ RAM.
* **`AgentResult`** (`record` trong `com.vccorp.eap.agent.dto`):
  - `taskId` (`String`): Mã tác vụ.
  - `agent` (`String`): Tên tác tử vừa thực thi (`planner`, `retriever`, `writer`, `critic`).
  - `accepted` (`boolean`): Khuyến nghị chủ quan của tác tử.
  - `content` (`String`): Toàn văn nội dung Markdown do tác tử sinh ra.
  - `nextAction` (`String`): Đề xuất hành động tiếp theo (`PASS`, `RETRY_CURRENT`, `REVISE_RETRIEVER`, `COMPLETE`).
  - `error` (`String`): Thông báo lỗi kỹ thuật (hoặc `null`).
* **`SupervisorDecision`** (`record` trong `com.vccorp.eap.supervisor`):
  - `action` (`DecisionAction`): Hành vi phán quyết của Supervisor (`PASS`, `RETRY_CURRENT`, `BACKTRACK`, `COMPLETE`).
  - `nextAgent` (`String`): Tác tử tiếp theo được chỉ định thực thi.
  - `reason` (`String`): Lập luận suy luận của Supervisor và chỉ đạo cụ thể cho bước tiếp theo.

---

## 4. Hợp Đồng Giao Diện, Dữ Liệu & Bền Vững (Interface, Storage & Data Contracts - IEEE 1016 Interface Viewpoint)

### 4.1. Hợp Đồng Kênh Truyền Server-Sent Events (SSE Stream Contract)
* **Endpoint tiếp nhận duy nhất**: `POST /api/v1/ai/assistant/chat/stream`
* **Giao thức**: Server-Sent Events (MIME type: `text/event-stream;charset=UTF-8`).
* **Bảng Quy Chuẩn Các Sự Kiện Truyền Phát**:

| Tên Sự Kiện (`event`) | Cấu Trúc Dữ Liệu (`data`) | Thời Điểm Kích Hoạt | Mô Tả Ý Nghĩa Hiển Thị |
| :--- | :--- | :--- | :--- |
| `agent_status` | JSON: `{"agent":"planner", "status":"RUNNING", "message":"🧭 Đang lập đề cương...", "retry":0}` | Bắt đầu mỗi bước tác tử | Cập nhật thanh trạng thái tiến trình từng bước trên khung chat. |
| `agent_thought` | JSON: `{"agent":"critic", "phase":"EVALUATION", "thought":"Kiểm tra đối soát số liệu Điều 3 đối chiếu với tài liệu quy chế..."}` | Khi tác tử hoặc Supervisor sinh dòng suy luận nội bộ | Hiển thị hộp suy luận mở rộng (collapsible thought block) giúp người dùng quan sát trực tiếp tư duy của Agent. |
| `heartbeat` | JSON: `{"timestamp": 1727165000000, "status": "ALIVE"}` | Định kỳ mỗi 15 giây | Giữ kết nối mạng luôn tích cực, loại trừ 100% nguy cơ HTTP 504 Timeout. |
| `agent_feedback` | JSON: `{"agent":"writer", "type":"REVISE", "feedback":"Thiếu số liệu điều 3..."}` | Khi Supervisor chỉ đạo sửa đổi | Thông báo minh bạch cho người dùng biết bản thảo đang được phản biện hiệu chỉnh. |
| `final_result` | Markdown Text: Toàn văn nội dung báo cáo chính thức | Khi quy trình hoàn tất thành công | Trình bày toàn văn báo cáo chính sách hoàn chỉnh trên khung chat. |
| `warning_result` | JSON: `{"report":"...", "warning":"Chạm trần thử lại: Chi tiết cảnh báo..."}` | Khi chạm trần retry (Degradation) | Bàn giao báo cáo tốt nhất hiện có kèm văn bản cảnh báo giải trình. |
| `error` | JSON: `{"code":"SYSTEM_ERROR", "message":"Lỗi hạ tầng không thể phục hồi"}` | Lỗi hạ tầng nghiêm trọng | Báo lỗi dứt khoát cho người dùng và đóng kênh stream. |
| `done` | Chuỗi ký tự: `"[DONE]"` | Kết thúc toàn bộ quy trình | Báo hiệu cho Client biết luồng stream đã hoàn tất và đóng kết nối an toàn. |

---

### 4.2. Thiết Kế Lược Đồ Bảng Cơ Sở Dữ Liệu (PostgreSQL `tbl_tasks` Table Schema)

Bảng `tbl_tasks` chỉ lưu trữ thông tin điều phối siêu nhẹ, tuyệt đối không lưu nội dung văn bản báo cáo:

| Tên Cột | Kiểu Dữ Liệu SQL | Ràng Buộc | Giá Trị Mặc Định | Mô Tả Nghiệp Vụ |
| :--- | :--- | :--- | :--- | :--- |
| `task_id` | `VARCHAR(64)` | `PRIMARY KEY` | Không có | Khóa chính, mã định danh duy nhất (UUID) của tác vụ (ví dụ: `task-a1b2c3d4`). |
| `user_request` | `TEXT` | `NOT NULL` | Không có | Câu lệnh yêu cầu nguyên bản từ người dùng tại khung chat. |
| `status` | `VARCHAR(32)` | `NOT NULL` | `'PENDING'` | Trạng thái điều phối: `PENDING`, `RUNNING`, `RETRYING`, `COMPLETED`, `COMPLETED_WITH_WARNING`, `FAILED`. |
| `current_agent` | `VARCHAR(32)` | `NOT NULL` | `'planner'` | Tác tử hiện tại đang nắm quyền xử lý (`planner`, `retriever`, `writer`, `critic`, `supervisor`). |
| `retry_count` | `INTEGER` | `NOT NULL` | `0` | Chỉ số đếm tổng số lần thử lại/sửa đổi toàn cục của tác vụ. |
| `last_error` | `TEXT` | `NULL` | `NULL` | Thông điệp lỗi hoặc lập luận chỉ đạo sửa đổi gần nhất từ Supervisor. |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL` | `CURRENT_TIMESTAMP` | Thời điểm khởi tạo tác vụ trong hệ thống. |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL` | `CURRENT_TIMESTAMP` | Thời điểm cập nhật trạng thái tác vụ gần nhất. |

* **Chỉ mục hiệu năng (Performance Indexes)**:
  - `CREATE INDEX idx_tbl_tasks_status ON tbl_tasks(status);` — Phục vụ truy vấn nhanh cho `CrashRecoveryManager` khi ứng dụng khởi động.

---

### 4.3. Đặc Tả Không Gian Lưu Trữ Artifacts Trên Ổ Đĩa (`tasks/{taskId}/`)

Đường dẫn lưu trữ được cấu hình qua tham số: `eap.multiagent.storage-base-dir=${TASK_STORAGE_PATH:./tasks}`.

```
tasks/{taskId}/
├── audit-trail.jsonl          // NHẬT KÝ TRACING TOÀN BỘ (Ghi vết dòng suy nghĩ, trao đổi và thời gian từng bước)
├── planner-tmp-v1.md          // Tệp nháp v1 do Planner tự ghi
├── planner-tmp-v2.md          // Tệp nháp v2 do Planner ghi khi cần chỉnh sửa
├── planner.md                 // ĐỀ CƯƠNG CHÍNH THỨC (Supervisor thăng cấp từ v2)
│
├── retriever-tmp-v1.md        // Tệp nháp v1 do Retriever tự ghi
├── retriever.md               // DỮ LIỆU CHÍNH THỨC (Supervisor thăng cấp từ v1)
│
├── writer-tmp-v1.md           // Tệp nháp v1 do Writer tự ghi
├── writer-tmp-v2.md           // Tệp nháp v2 do Writer soạn lại sau phản biện
├── writer.md                  // BÁO CÁO BÀN GIAO CHÍNH THỨC (Supervisor thăng cấp từ v2)
│
├── critic-tmp-v1.md           // Báo cáo phản biện nháp v1 của Critic
├── critic.md                  // PHẢN BIỆN CHÍNH THỨC (Supervisor thăng cấp)
└── WARNING.md                 // CẢNH BÁO TỒN ĐỌNG (Chỉ sinh ra khi chạm trần COMPLETED_WITH_WARNING)
```

* **Quy ước bất biến**:
  - Tệp `audit-trail.jsonl`: Được mở ở chế độ ghi tiếp (append-only), tự động cập nhật ngay khi mỗi tác tử hoàn thành một nhịp suy luận, bàn giao hoặc thẩm định.
  - Worker Agent **chỉ được phép ghi** các tệp nháp theo mẫu regex: `^{agent}-tmp-v\d+\.md$`.
  - Tác tử Giám sát (Supervisor) là **thực thể duy nhất có quyền tạo và thăng cấp** các tệp chính thức: `{agent}.md` và `WARNING.md`.

---

## 5. Thiết Kế Quy Trình Động (Dynamic Behavioral Design - IEEE 1016 Interaction Viewpoint)

### 5.1. Sơ Đồ Tuần Tự 1: Chu Trình Phối Hợp Đa Tác Tử Hoàn Chỉnh (Happy Path)

```mermaid
sequenceDiagram
    autonumber
    actor User as Người dùng (ChatWidget)
    participant Ctrl as AssistantStreamController
    participant Orch as AgentOrchestratorImpl (Router)
    participant Clf as MultiAgentIntentClassifier
    participant SV as SupervisorOrchestrator (Virtual Thread)
    participant DB as TaskRepository (PostgreSQL)
    participant FS as Local Disk Storage (tasks/{id})
    participant PL as PlannerAgent
    participant RT as RetrieverAgent
    participant WR as WriterAgent
    participant CR as CriticAgent

    User->>Ctrl: POST /api/v1/ai/assistant/chat/stream
    Ctrl->>Orch: streamChat(userPrompt)
    Orch->>Clf: isDeepResearch(userPrompt)
    Clf-->>Orch: true (Yêu cầu báo cáo chuyên sâu)
    
    Orch->>SV: executeWorkflowStream(prompt, emitter, securityContext)
    Ctrl-->>User: HTTP 200 OK (Mở kết nối SSE Stream)

    activate SV
    Note over SV: Khởi chạy Heartbeat Emitter (15s/lần)
    SV->>DB: INSERT tbl_tasks (status='RUNNING', currentAgent='planner')
    SV->>FS: Khởi tạo thư mục tasks/{taskId}/

    %% Bước 1: Planner
    SV-->>User: SSE event: agent_status [Planner đang lập đề cương]
    SV->>PL: execute(AgentRequest) [Timeout 60s]
    PL->>FS: Ghi planner-tmp-v1.md
    PL-->>SV: AgentResult[accepted=true, content=Đề cương]
    SV->>SV: SupervisorBrain evaluate: PASS
    SV->>FS: Thăng cấp: planner.md
    SV->>DB: UPDATE tbl_tasks (currentAgent='retriever')

    %% Bước 2: Retriever
    SV-->>User: SSE event: agent_status [Retriever đang tra cứu tài liệu]
    SV->>RT: execute(AgentRequest) [Timeout 60s]
    RT->>FS: Ghi retriever-tmp-v1.md
    RT-->>SV: AgentResult[accepted=true, content=Dữ liệu trích dẫn]
    SV->>SV: SupervisorBrain evaluate: PASS
    SV->>FS: Thăng cấp: retriever.md
    SV->>DB: UPDATE tbl_tasks (currentAgent='writer')

    %% Bước 3: Writer
    SV-->>User: SSE event: agent_status [Writer đang soạn thảo bài viết]
    SV->>WR: execute(AgentRequest) [Timeout 60s]
    WR->>FS: Ghi writer-tmp-v1.md
    WR-->>SV: AgentResult[accepted=true, content=Bài viết hoàn chỉnh]
    SV->>SV: SupervisorBrain evaluate: PASS
    SV->>FS: Thăng cấp: writer.md
    SV->>DB: UPDATE tbl_tasks (currentAgent='critic')

    %% Bước 4: Critic
    SV-->>User: SSE event: agent_status [Critic đang thẩm định phản biện]
    SV->>CR: execute(AgentRequest) [Timeout 60s]
    CR->>FS: Ghi critic-tmp-v1.md
    CR-->>SV: AgentResult[accepted=true, nextAction=COMPLETE]

    %% Bước 5: Nghiệm thu & Hoàn tất
    SV->>SV: SupervisorBrain evaluate: Đồng thuận COMPLETE
    SV->>FS: Thăng cấp: critic.md
    SV->>DB: UPDATE tbl_tasks (status='COMPLETED')
    SV-->>User: SSE event: final_result [Toàn văn writer.md]
    SV-->>User: SSE event: done
    deactivate SV
```

---

### 5.2. Sơ Đồ Tuần Tự 2: Chu Trình Tự Động Phục Hồi Sau Sự Cố (Crash Recovery Workflow)

```mermaid
sequenceDiagram
    autonumber
    actor Boot as Spring Boot Startup
    participant Rec as CrashRecoveryManager
    participant DB as TaskRepository (PostgreSQL)
    participant FS as Local Storage (tasks/{id})
    participant Orch as SupervisorOrchestrator
    participant Brain as SupervisorReasoningEngine

    Boot->>Rec: @EventListener(ApplicationReadyEvent)
    Rec->>DB: SELECT * FROM tbl_tasks WHERE status IN ('RUNNING', 'RETRYING')
    
    loop Với từng Task dở dang
        Rec->>FS: Nạp toàn bộ các file chính thức (*.md) vào RAM Context
        Rec->>DB: UPDATE tbl_tasks (retryCount++, lastError='Auto-recovered after crash')
        Rec->>Orch: resumeWorkflow(taskId, currentAgent, context)
        
        alt Tệp chính thức của currentAgent đã tồn tại trên đĩa
            Note over Orch: Tạo synthetic result từ tệp chính thức đã có
            Orch->>Brain: evaluate(currentAgent, syntheticResult, context)
            Brain-->>Orch: SupervisorDecision(action=PASS, nextAgent=kế tiếp)
            Orch->>Orch: runWorkflowLoop(taskId, nextAgent, context, null)
        else Chưa có tệp chính thức của currentAgent
            Note over Orch: Tiếp tục chạy lại từ đúng currentAgent bị ngắt
            Orch->>Orch: runWorkflowLoop(taskId, currentAgent, context, null)
        end
    end
```

---

### 5.3. Sơ Đồ Tuần Tự 3: Chu Trình Phản Biện & Quay Lui Có Kiểm Soát (Backtrack Workflow)

```mermaid
sequenceDiagram
    autonumber
    actor User as Người dùng
    participant SV as SupervisorOrchestrator
    participant DB as TaskRepository
    participant FS as Local Storage
    participant WR as WriterAgent
    participant CR as CriticAgent
    participant Brain as SupervisorReasoningEngine

    SV->>WR: execute(AgentRequest) [Lần soạn thảo 1]
    WR->>FS: Ghi writer-tmp-v1.md
    WR-->>SV: AgentResult (Bản thảo v1)
    SV->>FS: Thăng cấp tạm thời writer.md
    
    SV->>CR: execute(AgentRequest) [Critic thẩm định]
    CR->>FS: Ghi critic-tmp-v1.md
    CR-->>SV: AgentResult [accepted=false, nextAction=REVISE, content="Thiếu căn cứ Điều 5"]
    
    SV->>Brain: evaluate("critic", result, context)
    Brain-->>SV: SupervisorDecision [action=BACKTRACK, nextAgent="writer", reason="Cần bổ sung Điều 5"]
    
    SV->>DB: UPDATE tbl_tasks (status='RETRYING', currentAgent='writer', retryCount=1)
    SV-->>User: SSE event: agent_feedback ["Phản biện: Cần bổ sung Điều 5"]
    
    Note over SV: Tích hợp feedback của Critic vào ngữ cảnh của Writer
    SV->>WR: execute(AgentRequest kèm feedback) [Lần soạn thảo 2]
    WR->>FS: Ghi writer-tmp-v2.md (Tự tăng phiên bản)
    WR-->>SV: AgentResult (Bản thảo v2 đã sửa lỗi)
    SV->>SV: SupervisorBrain evaluate: PASS
    SV->>FS: Thăng cấp đè: writer.md (từ tmp-v2)
    SV->>CR: execute(AgentRequest) [Critic thẩm định lại]
    CR-->>SV: AgentResult [accepted=true, nextAction=COMPLETE]
    SV->>DB: UPDATE tbl_tasks (status='COMPLETED')
    SV-->>User: SSE event: final_result [writer.md đã hoàn thiện]
```

---

### 5.4. Sơ Đồ Tuần Tự 4: Thoái Lui Mềm Dẻo Khi Chạm Trần Giới Hạn Thử Lại (Graceful Degradation)

```mermaid
sequenceDiagram
    autonumber
    actor User as Người dùng
    participant SV as SupervisorOrchestrator
    participant DB as TaskRepository
    participant FS as Local Storage
    participant CR as CriticAgent

    Note over SV: Tác vụ đã thử lại 4 lần (retryCount = 4)
    SV->>CR: execute(AgentRequest)
    CR-->>SV: AgentResult [accepted=false, nextAction=REVISE]
    
    Note over SV: Tăng retryCount = 5 -> Chạm trần MAX_GLOBAL_RETRIES!
    SV->>SV: Kích hoạt cơ chế Thoái Lui Mềm Dẻo (Graceful Degradation)
    SV->>FS: Ghi tệp WARNING.md (Giải trình các điểm tồn đọng của Critic)
    SV->>DB: UPDATE tbl_tasks (status='COMPLETED_WITH_WARNING', retryCount=5)
    
    SV-->>User: SSE event: warning_result [Bản thảo writer.md tốt nhất kèm nội dung WARNING.md]
    SV-->>User: SSE event: done
```

---

## 6. Đặc Tả Thuật Toán & Logic Thủ Tục (Procedural Logic - IEEE 1016 Procedural Viewpoint)

### 6.1. Thuật Toán Vòng Lặp Điều Phối Tự Động (`runWorkflowLoop`)
* **Đầu vào**: `taskId`, `startAgentKey`, `TaskExecutionContext context`, `SseEmitter emitter`.
* **Đầu ra**: Chuỗi kết quả báo cáo Markdown hoàn chỉnh.
* **Các bước thủ tục chi tiết**:
  1. Gán `currentAgentKey = startAgentKey`.
  2. Bắt đầu vòng lặp `while ("completed" != currentAgentKey && context.retryCount < MAX_GLOBAL_RETRIES)`:
     - a. Cập nhật trạng thái DB thành `RUNNING`, lưu `currentAgentKey`.
     - b. Gửi sự kiện SSE `agent_status` thông báo cho Client (kiểm tra an toàn `if (emitter != null)`).
     - c. Gọi `WorkflowStep.fromAgentKey(currentAgentKey)` để phân giải bước an toàn. Nếu ngoại lệ tên bước lạ, tăng `retryCount`, ghi nhận phản hồi và tiếp tục vòng lặp.
     - d. Gọi `currentStep.resolveInput(context)` để tổng hợp ngữ cảnh đầu vào tương ứng từ RAM.
     - e. Tra cứu bean `WorkerAgent` tương ứng từ `agentRegistry`. Nếu `agent == null`, tăng retry và thử lại.
     - f. Gọi `executeAgentWithTimeout(agent, request)` với thời gian chờ 60 giây.
     - g. Chuyển kết quả sang `supervisorBrain.evaluate(currentAgentKey, result, context)`. **Phòng vệ Exception**: Bọc trong `try-catch`; nếu LLM trả về lỗi cú pháp hoặc ngoại lệ giải mã JSON, tự động bắt lỗi và fallback về `SupervisorDecision(RETRY_CURRENT, currentAgentKey, "Lỗi phân tích cú pháp quyết định từ bộ não giám sát")` thay vì để sập JVM.
     - h. Nếu `decision.action()` là `PASS` hoặc `COMPLETE`:
       - Thăng cấp artifact: gọi `context.promoteToOfficial(currentAgentKey + ".md", result.content())`.
       - Xóa thông điệp phản hồi cũ: `context.clearFeedback()`.
       - Gán `currentAgentKey = decision.nextAgent()`.
     - i. Nếu `decision.action()` là `RETRY_CURRENT` hoặc `BACKTRACK`:
       - Tăng biến đếm thử lại: `context.incrementRetry()` và `context.incrementAgentRetry(currentAgentKey)`.
       - Ghi nhận chỉ đạo của Supervisor: `context.setLastFeedback(decision.reason())`.
       - Kiểm tra nếu `context.isAgentRetryExceeded(currentAgentKey, 2)`: ép chuyển tiếp sang `decision.nextAgent()` để tránh kẹt cục bộ.
       - Cập nhật DB trạng thái `RETRYING` kèm lý do lỗi.
  3. Sau khi kết thúc vòng lặp `while`:
     - a. Nếu `currentAgentKey == "completed"`: Cập nhật DB `COMPLETED`, bắn SSE `final_result` và trả về kết quả.
     - b. Nếu kết thúc do chạm trần `context.retryCount >= MAX_GLOBAL_RETRIES`:
       - Tạo tệp `WARNING.md` tổng hợp các bất đồng của Critic và chỉ đạo của Supervisor.
       - Cập nhật DB trạng thái `COMPLETED_WITH_WARNING`.
       - Bắn SSE `warning_result` kèm bản `writer.md` tốt nhất hiện có.
     - c. Trả về kết quả văn bản.

---

### 6.2. Thuật Toán Tự Tăng Phiên Bản & Ghi Tệp Nháp (`writeTmpFile`)
* **Đầu vào**: `Path taskDir`, `String content`.
* **Đầu ra**: Số phiên bản vừa ghi (`int nextVersion`).
* **Các bước thủ tục**:
  1. Kiểm tra và tự động khởi tạo thư mục `taskDir` nếu chưa tồn tại (`Files.createDirectories(taskDir)`).
  2. Khởi tạo biểu thức chính quy: `pattern = Pattern.compile("^" + getAgentType() + "-tmp-v(\\d+)\\.md$")`.
  3. Mở luồng danh sách tệp `Files.list(taskDir)`:
     - Lọc các tệp có tên khớp với biểu thức `pattern`.
     - Bóc tách nhóm số phiên bản `group(1)`, chuyển sang kiểu `int`.
     - Tìm giá trị lớn nhất: `maxVersion = max(versions, 0)`.
  4. Tính toán phiên bản tiếp theo: `nextVersion = maxVersion + 1`.
  5. Tạo tên tệp mới: `fileName = String.format("%s-tmp-v%d.md", getAgentType(), nextVersion)`.
  6. Ghi nội dung văn bản xuống tệp: `Files.writeString(taskDir.resolve(fileName), content)`.
  7. Trả về `nextVersion`.

---

### 6.3. Thuật Toán Phục Hồi Tác Vụ Dở Dang Sau Sự Cố (`CrashRecoveryManager`)
* **Kích hoạt**: Bắt sự kiện `ApplicationReadyEvent` từ Spring Boot Framework.
* **Các bước thủ tục**:
  1. Thực thi truy vấn JPA: `taskRepository.findByStatusIn(["RUNNING", "RETRYING"])`.
  2. Kiểm tra danh sách rỗng $\rightarrow$ Dừng thủ tục, ghi log hệ thống sẵn sàng.
  3. Với mỗi bản ghi `TaskEntity` trong danh sách:
     - a. Khởi tạo đối tượng `TaskExecutionContext context` theo `taskId`.
     - b. Quét thư mục đĩa `tasks/{taskId}/`: nếu phát hiện tệp chính thức nào (`planner.md`, `retriever.md`, `writer.md`, `critic.md`), nạp toàn bộ nội dung tệp đó vào bảng băm `artifacts` trong RAM Context.
     - c. Tăng chỉ số thử lại: `task.setRetryCount(task.getRetryCount() + 1)`.
     - d. Cập nhật `task.setLastError("Auto-recovered after crash")` và lưu vào DB.
     - e. Gọi `supervisorOrchestrator.resumeWorkflow(task.getTaskId(), task.getCurrentAgent(), context)`.
     - f. Ghi nhận log phục hồi thành công cho từng mã tác vụ.

---

## 7. Thiết Kế Đa Luồng, Bền Vững & Quản Trị Tài Nguyên (Resource & Concurrency Design - IEEE 1016 Resource Viewpoint)

### 7.1. Đặc Tả Mô Hình Luồng Ảo Java 21 & Bộ Phát Nhịp Tim (Virtual Threads)
* **Khởi tạo luồng điều phối**:
  - Mỗi yêu cầu người dùng kích hoạt `executeWorkflowStream` được thực thi trên một luồng ảo riêng biệt: `Thread.ofVirtual().name("supervisor-stream-" + taskId).start(...)`.
  - Luồng ảo không chiếm dụng luồng hệ điều hành (OS Carrier Thread) trong suốt thời gian chờ đợi phản hồi từ LLM hoặc I/O ổ đĩa, giúp máy chủ có thể đồng thời xử lý hàng trăm tác vụ nghiên cứu sâu mà không gây cạn kiệt tài nguyên bộ nhớ.
* **Bộ phát nhịp tim (Heartbeat Virtual Worker)**:
  - Khởi chạy một luồng ảo con chạy song song: `Thread.ofVirtual().name("heartbeat-" + taskId).start(...)`.
  - Vòng lặp: gửi sự kiện SSE `heartbeat` $\rightarrow$ tạm dừng 15 giây (`Thread.sleep(15000)`) $\rightarrow$ kiểm tra cờ nguyên tử `stopHeartbeat.get()`.
  - Khi luồng điều phối chính hoàn tất hoặc gặp ngoại lệ, cờ `stopHeartbeat.set(true)` được kích hoạt trong khối `finally` để giải phóng luồng nhịp tim ngay lập tức.

### 7.2. Quy Ước Kế Thừa & Làm Sạch Ngữ Cảnh Bảo Mật (SecurityContext Lifecycle)
* **Kế thừa ngữ cảnh**:
  - Luồng Servlet ban đầu trích xuất `SecurityContext` từ `SecurityContextHolder.getContext()`.
  - Chuyển đối tượng `SecurityContext` này vào tham số của `executeWorkflowStream`.
  - Bên trong Virtual Thread, thiết lập ngữ cảnh trước khi gọi logic nghiệp vụ: `SecurityContextHolder.setContext(securityContext)`.
* **Làm sạch an toàn**:
  - Khối lệnh điều phối bắt buộc phải được bọc trong cấu trúc `try ... finally`.
  - Khối `finally` thực thi lệnh: `SecurityContextHolder.clearContext()` nhằm ngăn chặn triệt để nguy cơ rò rỉ thông tin xác thực người dùng trên các luồng ảo tái sử dụng.

### 7.3. Cơ Chế Định Kỳ Dọn Dẹp Đĩa Cứng (Single-Server Disk Retention Scheduler)
Nhằm bảo vệ phân vùng ổ cứng cục bộ của máy chủ duy nhất không bị phình to qua thời gian bởi hàng loạt tệp nháp tạm thời (`tmp-vN.md`), hệ thống thiết kế dịch vụ dọn dẹp chạy định kỳ ngầm:
* **Thành phần**: `TaskStorageCleanupScheduler` (`@Component`, `@EnableScheduling`).
* **Lịch trình thực thi**: `@Scheduled(cron = "${eap.multiagent.cleanup-cron:0 0 2 * * ?}")` (Mặc định tự động kích hoạt vào lúc 02:00 sáng mỗi ngày).
* **Quy tắc dọn dẹp an toàn (Retention Policy)**:
  1. Truy vấn các tác vụ trong cơ sở dữ liệu có trạng thái hoàn tất (`COMPLETED` hoặc `COMPLETED_WITH_WARNING`) và thời gian cập nhật `updated_at < CURRENT_TIMESTAMP - 30 days`.
  2. Định vị thư mục `tasks/{taskId}/` tương ứng trên đĩa cục bộ.
  3. **Xóa bỏ các tệp nháp trung gian**: Quét và xóa các tệp khớp mẫu regex `^[a-z]+-tmp-v\\d+\\.md$`.
  4. **BẢO TỒN VĨNH VIỄN CÁC TÀI LIỆU CHÍNH THỨC & KIỂM TOÁN**: Tuyệt đối không xóa các tệp `planner.md`, `retriever.md`, `writer.md`, `critic.md`, `WARNING.md` và tệp vết kiểm toán toàn diện `audit-trail.jsonl`.
  5. Ghi nhật ký hệ thống số lượng tệp nháp đã dọn dẹp và dung lượng đĩa giải phóng được.

---

## 8. Thiết Kế Ghi Nhật Ký, Tracing & Quan Sát Hệ Thống (Logging, Tracing & Observability Design - IEEE 1016 Management Viewpoint)

Nhằm đáp ứng yêu cầu vận hành doanh nghiệp, kiểm toán độ tin cậy và cho phép người dùng/quản trị viên quan sát chi tiết từng bước hoạt động của mạng lưới đa tác tử, hệ thống thiết kế khung quan sát đa tầng (Multi-Tier Observability Framework).

### 8.1. Kiến Trúc Quan Sát Hệ Thống Đa Tầng (Multi-Tier Observability Architecture)

Khung quan sát bao gồm 4 kênh ghi nhận thông tin đồng bộ và bổ trợ lẫn nhau:

```mermaid
flowchart TD
    subgraph MultiAgentEngine ["Bộ Điều Phối & Tác Tử (JVM Virtual Threads)"]
        SupervisorStep["Supervisor / Worker Agent Execution Step"]
    end

    subgraph ObservabilityChannels ["Các Kênh Quan Sát Đa Tầng"]
        K1["Kênh 1: MDC Structured Application Log<br/><i>(Logback / SLF4J / ELK)</i><br/>Ghi log tập trung, theo dõi tải và gỡ lỗi kỹ thuật"]
        K2["Kênh 2: File Vết Kiểm Toán Chuyên Biệt<br/><i>(tasks/{taskId}/audit-trail.jsonl)</i><br/>Lưu trữ bất biến dòng suy nghĩ, quyết định & artifacts"]
        K3["Kênh 3: Kênh Sự Kiện Thời Gian Thực<br/><i>(SSE Stream: agent_status, agent_thought)</i><br/>Hiển thị trực quan từng nhịp xử lý trên giao diện Chat"]
        K4["Kênh 4: Bảng Trạng Thái Điều Phối DB<br/><i>(PostgreSQL bảng tbl_tasks)</i><br/>Lưu giữ trạng thái tổng thể, tiến trình & chỉ số retry"]
    end

    SupervisorStep -->|"1. Ghi log có cấu trúc (MDC)"| K1
    SupervisorStep -->|"2. Append-only JSONL"| K2
    SupervisorStep -->|"3. Server-Sent Events"| K3
    SupervisorStep -->|"4. Đồng bộ JPA State"| K4

    style MultiAgentEngine fill:#E8F5E9,stroke:#2E7D32,stroke-width:2px
    style K1 fill:#E3F2FD,stroke:#1565C0,stroke-width:1px
    style K2 fill:#FFF3E0,stroke:#E65100,stroke-width:1px
    style K3 fill:#FCE4EC,stroke:#C2185B,stroke-width:1px
    style K4 fill:#FFF8E1,stroke:#FFA000,stroke-width:1px
```

### 8.2. Tiêu Chuẩn Ngữ Cảnh Chẩn Đoán (MDC - Mapped Diagnostic Context)
Mỗi luồng ảo khi thực thi tác vụ đa tác tử đều được tiêm các cặp khóa-giá trị chẩn đoán vào `org.slf4j.MDC` trước khi ghi log và làm sạch khi thoát luồng:

| Khóa MDC | Kiểu Dữ Liệu | Ví Dụ Giá Trị | Mục Đích Quan Sát & Lọc Log |
| :--- | :--- | :--- | :--- |
| `traceId` | `String` | `tr-8f92b1a0` | Định danh phiên yêu cầu phân tán xuyên suốt từ Servlet sang Virtual Threads. |
| `taskId` | `String` | `task-a1b2c3d4` | Định danh duy nhất của tác vụ đa tác tử đang xử lý. |
| `currentAgent` | `String` | `writer` | Tác tử hiện tại đang nắm quyền điều phối hoặc thực thi. |
| `retryCount` | `Integer` | `1` | Số lần thử lại/sửa đổi hiện tại của tác vụ. |
| `stepPhase` | `String` | `LLM_REASONING` | Giai đoạn thực thi cụ thể: `INITIALIZE`, `PREPARING_INPUT`, `LLM_PROMPT`, `LLM_REASONING`, `SYNTAX_RESILIENCE`, `SUPERVISOR_EVAL`, `PROMOTING_ARTIFACT`. |

### 8.3. Sơ Đồ Tracing Nhật Ký Suy Nghĩ & Trao Đổi Nội Bộ (Agent Tracing & Thought Exchange)

Sơ đồ thể hiện chu trình ghi nhận nhật ký tư duy nội bộ (`thought`), trao đổi thông tin và phán quyết chuyển tuyến qua từng bước tác tử:

```mermaid
sequenceDiagram
    autonumber
    actor User as Người dùng (Khung Chat)
    participant SV as Supervisor Orchestrator
    participant Log as Trace Engine (audit-trail.jsonl)
    participant AG as Worker Agent (Planner/Retriever/Writer/Critic)
    participant LLM as Mô hình AI (Gemini)
    participant Brain as Supervisor Reasoning Engine

    Note over SV,Log: Bắt đầu Bước X (ví dụ: Writer)
    SV->>Log: Ghi Event: STEP_STARTED [taskId, agent=writer, retry=0]
    SV-->>User: SSE: agent_status ["✍️ Writer đang soạn thảo báo cáo..."]

    SV->>AG: execute(AgentRequest)
    AG->>LLM: Gửi Prompt kèm Ngữ cảnh
    LLM-->>AG: Phản hồi dòng tư duy (thought) & nội dung bản thảo
    
    AG->>Log: Ghi Event: AGENT_THOUGHT_RECORDED [thought="Cần cấu trúc 3 phần theo đề cương..."]
    AG-->>User: SSE: agent_thought [thought preview]
    
    AG->>AG: Ghi tệp nháp writer-tmp-v1.md
    AG->>Log: Ghi Event: ARTIFACT_DRAFT_WRITTEN [file="writer-tmp-v1.md", size=14200]
    AG-->>SV: AgentResult [accepted=true, content="..."]

    Note over SV,Brain: Supervisor Thẩm Định Độc Lập
    SV->>Brain: evaluate("writer", result, context)
    Brain->>Log: Ghi Event: SUPERVISOR_EVALUATING [inputSummary]
    Brain-->>SV: SupervisorDecision [action=PASS, nextAgent="critic", reason="Bài viết bám sát đề cương"]
    
    SV->>Log: Ghi Event: SUPERVISOR_DECISION_RECORDED [action=PASS, nextAgent="critic", reason="..."]
    SV->>Log: Ghi Event: ARTIFACT_PROMOTED [file="writer.md"]
    SV-->>User: SSE: agent_status ["✅ Bản thảo đạt chuẩn, chuyển tiếp Critic thẩm định"]
```

### 8.4. Đặc Tả Cấu Trúc Bản Ghi Nhật Ký JSON & Tệp Kiểm Toán (`audit-trail.jsonl`)
Mỗi dòng trong tệp `tasks/{taskId}/audit-trail.jsonl` là một đối tượng JSON độc lập, tuân thủ cấu trúc chuẩn hóa lưu trữ đầy đủ toàn văn nội dung kết quả (`content`), dòng tư duy (`thought`), trạng thái và phán quyết:

| Trường JSON | Kiểu Dữ Liệu | Mô Tả Ý Nghĩa |
| :--- | :--- | :--- |
| `timestamp` | `String (ISO-8601)` | Thời điểm phát sinh sự kiện (`2026-09-24T15:30:00.125+07:00`). |
| `traceId` | `String` | Mã định danh truy vết toàn cục. |
| `taskId` | `String` | Mã định danh tác vụ. |
| `agent` | `String` | Tác tử liên quan: `supervisor`, `planner`, `retriever`, `writer`, `critic`. |
| `eventType` | `String` | Loại sự kiện từ Danh mục Sự kiện Giám sát. |
| `phase` | `String` | Giai đoạn xử lý cụ thể (`THINKING`, `AGENT_EXECUTION`, `EVALUATION`, `PROMOTION`). |
| `durationMs` | `Long` | Thời gian thực thi giai đoạn tương ứng (mili-giây). |
| `accepted` | `Boolean` | Khuyến nghị của Agent hoặc trạng thái đồng thuận (hoặc `null`). |
| `nextAction` | `String` | Đề xuất hành động tiếp theo (`PASS`, `RETRY_CURRENT`, `BACKTRACK`, `COMPLETE`). |
| `thought` | `String` | Toàn văn dòng suy luận/tư duy nội bộ của Agent hoặc Supervisor. |
| `content` | `String` | **Toàn văn nội dung/bản thảo Markdown mà Agent sinh ra** (đảm bảo kiểm toán trọn vẹn 100% dữ liệu gốc). |
| `payload` | `Object` | Dữ liệu siêu nhẹ bổ trợ: `version`, `fileName`, `bytes`, `charCount`, `sourcesCount`, `reason`. |

#### Ví dụ Bản Ghi Nhật Ký Thực Tế Trong Tệp `audit-trail.jsonl`:

```json
{"timestamp":"2026-09-24T15:30:12.102+07:00","traceId":"tr-8f92b1a0","taskId":"task-a1b2c3d4","agent":"planner","eventType":"AGENT_STEP_COMPLETED","phase":"AGENT_EXECUTION","durationMs":1420,"accepted":true,"nextAction":"PASS","thought":"Đề bài yêu cầu phân tích chính sách đào tạo 2026. Lập đề cương gồm 5 phần chi tiết...","content":"# ĐỀ CƯƠNG BÁO CÁO NGHIÊN CỨU\n\n## 1. Mục tiêu đào tạo\n- Chuẩn hóa năng lực đội ngũ...\n\n## 2. Phạm vi áp dụng\n- Áp dụng toàn tập đoàn...","payload":{"version":1,"fileName":"planner-tmp-v1.md","bytes":3280,"charCount":980}}
{"timestamp":"2026-09-24T15:30:15.820+07:00","traceId":"tr-8f92b1a0","taskId":"task-a1b2c3d4","agent":"supervisor","eventType":"SUPERVISOR_DECISION_RECORDED","phase":"EVALUATION","durationMs":2270,"accepted":true,"nextAction":"PASS","thought":"Đánh giá đề cương Planner: Cấu trúc logic, bao hàm đầy đủ 5 thành phần bắt buộc.","content":null,"payload":{"action":"PASS","nextAgent":"retriever","reason":"Đề cương đầy đủ 5 thành phần, phân chia logic rõ ràng."}}
{"timestamp":"2026-09-24T15:30:45.310+07:00","traceId":"tr-8f92b1a0","taskId":"task-a1b2c3d4","agent":"critic","eventType":"AGENT_FEEDBACK_RECORDED","phase":"EVALUATION","durationMs":3100,"accepted":false,"nextAction":"REVISE","thought":"Đối chiếu số liệu học phí giữa Writer và Retriever phát hiện sai lệch nghiêm trọng.","content":"# BẢN ĐÁNH GIÁ PHẢN BIỆN\n\n- Điểm sai: Mục 3 bản thảo Writer nêu tỷ lệ hỗ trợ 80% là không có căn cứ; tài liệu Retriever trích dẫn Điều 4 quy định mức 50%.\n- Yêu cầu: Writer sửa lại chính xác theo Điều 4.","payload":{"critique":"Mục 3 bản thảo Writer nêu tỷ lệ hỗ trợ học phí 80% là sai lệch so với Điều 4."}}
{"timestamp":"2026-09-24T15:30:47.115+07:00","traceId":"tr-8f92b1a0","taskId":"task-a1b2c3d4","agent":"supervisor","eventType":"WORKFLOW_BACKTRACKED","phase":"SUPERVISOR_ROUTING","durationMs":1805,"accepted":false,"nextAction":"BACKTRACK","thought":"Đồng thuận với phản biện của Critic. Cần chỉ đạo Writer sửa lại ngay.","content":null,"payload":{"action":"BACKTRACK","targetAgent":"writer","retryNumber":1,"instruction":"Writer sửa lại mức hỗ trợ học phí thành 50% theo đúng tài liệu trích dẫn Điều 4."}}
```

### 8.5. Danh Mục Các Mã Sự Kiện Giám Sát (Observability Event Catalog)

| Mã Sự Kiện (`eventType`) | Mức Log | Điểm Phát Sinh | Mục Đích Quan Sát & Vận Hành |
| :--- | :--- | :--- | :--- |
| `WORKFLOW_INITIALIZED` | `INFO` | Bắt đầu nhận câu hỏi tại Controller | Xác nhận tiếp nhận tác vụ mới và cấp phát mã định danh `taskId`. |
| `AGENT_STEP_STARTED` | `INFO` | Bắt đầu chuyển quyền cho một tác tử | Theo dõi thời điểm chuyển giao công việc giữa các tác tử. |
| `AGENT_THOUGHT_RECORDED` | `DEBUG` | Sau khi LLM phản hồi dòng suy luận | Ghi nhận tư duy logic của tác tử phục vụ kiểm toán và hiển thị UI. |
| `ARTIFACT_DRAFT_WRITTEN` | `INFO` | Tác tử ghi xong tệp nháp `tmp-vN.md` | Theo dõi quá trình tự tăng phiên bản của Worker Agent. |
| `SUPERVISOR_EVALUATING` | `DEBUG` | Supervisor bắt đầu gọi reasoning engine | Theo dõi quá trình thẩm định độc lập chất lượng đầu ra. |
| `SUPERVISOR_DECISION_RECORDED` | `INFO` | Supervisor phán quyết xong | Ghi nhận hành động phán quyết (`PASS`, `RETRY`, `BACKTRACK`, `COMPLETE`). |
| `ARTIFACT_PROMOTED` | `INFO` | Supervisor thăng cấp tệp chính thức | Lưu vết thời điểm nghiệm thu một tài liệu chính thức (`*.md`). |
| `AGENT_FEEDBACK_RECORDED` | `WARN` | Critic hoặc Supervisor phát hiện lỗi | Ghi nhận các điểm sai lệch, mâu thuẫn cần khắc phục. |
| `WORKFLOW_BACKTRACKED` | `WARN` | Kích hoạt quay lui về tác tử tiền đề | Theo dõi chu trình hiệu chỉnh chéo giữa các tác tử. |
| `CRASH_RECOVERY_TRIGGERED` | `WARN` | Khi khởi động ứng dụng gặp task dở dang | Đánh dấu sự kiện tự phục hồi sau sự cố sập nguồn. |
| `TASK_COMPLETED_SAFELY` | `INFO` | Toàn bộ quy trình hoàn tất thành công | Đánh dấu kết thúc chu trình nghiệp vụ thành công. |
| `TASK_DEGRADED_WITH_WARNING` | `WARN` | Chạm trần thử lại (Max 5 turns) | Ghi nhận sự kiện thoái lui mềm dẻo và phát sinh `WARNING.md`. |

---

## 9. Ma Trận Truy Vết Yêu Cầu & Thiết Kế Kiểm Thử (Traceability Matrix & Test Design - IEEE 1016 Verification Viewpoint)

### 9.1. Ma Trận Truy Vết Yêu Cầu (Requirements Traceability Matrix)

| Mã PRD | Tên Yêu Cầu Nghiệp Vụ | Mã ADD | Lớp & Thành Phần Cài Đặt Chi Tiết | Ca Kiểm Thử Xác Thực |
| :--- | :--- | :--- | :--- | :--- |
| **FR-7.1** | Phân loại ý định nghiên cứu sâu | Section 5.6 | `MultiAgentIntentClassifier` | `TC-TEST-01`, `TC-TEST-02` |
| **FR-7.2** | Quy trình phối hợp 4 tác tử có giám sát | Section 5.1 | `SupervisorOrchestrator`, `PlannerAgent`, `RetrieverAgent`, `WriterAgent`, `CriticAgent` | `TC-TEST-03`, `TC-TEST-04` |
| **FR-7.3** | Thẩm định độc lập & phòng chống bịa đặt | Section 5.1.4 | `CriticAgent`, `SupervisorReasoningEngine` | `TC-TEST-05`, `TC-TEST-06` |
| **FR-7.4** | Bền vững trạng thái & khôi phục sau sự cố | Section 5.2, 5.3 | `TaskExecutionContext`, `CrashRecoveryManager`, `TaskRepository` | `TC-TEST-07`, `TC-TEST-08` |
| **FR-7.5** | Kiểm soát vòng lặp & thoái lui mềm dẻo | Section 5.4 | `SupervisorOrchestrator` (hạn mức retry), sinh `WARNING.md` | `TC-TEST-09`, `TC-TEST-10` |
| **FR-7.6** | Truyền phát tiến trình & nhịp tim SSE | Section 5.5 | `AssistantStreamController`, luồng Heartbeat Virtual Thread | `TC-TEST-11`, `TC-TEST-12` |
| **FR-7.7** | Quản lý phiên bản tệp tự tăng | Section 5.1.3 | Phương thức `writeTmpFile()`, `promoteToOfficial()` | `TC-TEST-13`, `TC-TEST-14` |
| **NFR-7.1** | SLA khôi phục sau sập nguồn 100% | Section 3.1 | `CrashRecoveryManager` (@EventListener) | `TC-TEST-07`, `TC-TEST-08` |
| **NFR-7.2** | SLA chống treo hệ thống (0% vòng lặp) | Section 3.1 | Bộ đếm `MAX_GLOBAL_RETRIES`, `MAX_PER_AGENT_RETRIES` | `TC-TEST-09`, `TC-TEST-10` |
| **NFR-7.3** | SLA giữ kết nối không bị 504 Timeout | Section 3.1 | Luồng ảo Heartbeat 15 giây | `TC-TEST-11` |
| **NFR-7.4** | SLA timeout bước tác tử tối đa 60 giây | Section 3.1 | `executeAgentWithTimeout()` (CompletableFuture.orTimeout) | `TC-TEST-15` |

---

### 9.2. Danh Mục Các Ca Kiểm Thử Tự Động Đại Diện (Test Catalog)

| Mã Kiểm Thử | Tên Ca Kiểm Thử | Loại Kiểm Thử | Kịch Bản Kiểm Thử & Tiêu Chí Đạt Kỳ Vọng |
| :--- | :--- | :--- | :--- |
| **TC-TEST-01** | `testIntentClassifierDeepResearch` | Unit Test | Truyền câu hỏi phức tạp về báo cáo quy chế $\rightarrow$ Kết quả trả về `true` (`DEEP_RESEARCH`). |
| **TC-TEST-02** | `testIntentClassifierStandardQuestion` | Unit Test | Truyền câu hỏi tra cứu địa chỉ phòng ban $\rightarrow$ Kết quả trả về `false` (`STANDARD`). |
| **TC-TEST-03** | `testFullHappyPathWorkflow` | Integration Test | Chạy luồng phối hợp 4 tác tử với kết quả giả định đạt chuẩn $\rightarrow$ Sinh đủ `planner.md`, `retriever.md`, `writer.md`, `critic.md`; trạng thái DB chuyển `COMPLETED`. |
| **TC-TEST-04** | `testAutoIncrementTmpVersioning` | Unit Test | Gọi `writeTmpFile` 3 lần liên tiếp cho Planner $\rightarrow$ Sinh đúng 3 tệp nháp: `v1.md`, `v2.md`, `v3.md`; không ghi đè tệp cũ. |
| **TC-TEST-05** | `testCriticRejectionTriggersBacktrack` | Unit Test | Giả lập Critic trả về `accepted=false` kèm feedback $\rightarrow$ Supervisor chuyển `action=BACKTRACK`, tăng `retryCount`, nạp feedback vào Writer. |
| **TC-TEST-06** | `testSupervisorVetoPower` | Unit Test | Critic trả về `COMPLETE` nhưng bài viết vi phạm $\rightarrow$ Supervisor bác bỏ đề xuất, yêu cầu Writer sửa đổi. |
| **TC-TEST-07** | `testCrashRecoveryWithExistingArtifact` | Integration Test | Tạo task có `status='RUNNING'`, `currentAgent='retriever'`, đã có sẵn `retriever.md` trên đĩa $\rightarrow$ Khởi động phục hồi $\rightarrow$ Supervisor tự động chuyển tiếp sang bước `writer`. |
| **TC-TEST-08** | `testCrashRecoveryWithoutExistingArtifact` | Integration Test | Tạo task có `status='RUNNING'`, `currentAgent='writer'`, chưa có `writer.md` $\rightarrow$ Khởi động phục hồi $\rightarrow$ Tiếp tục chạy lại từ `writer`. |
| **TC-TEST-09** | `testGlobalRetryExceededGracefulDegradation` | Unit Test | Giả lập các tác tử liên tục yêu cầu sửa đổi vượt quá 5 lần $\rightarrow$ Hệ thống dừng lặp an toàn, chuyển trạng thái `COMPLETED_WITH_WARNING`, sinh `WARNING.md`. |
| **TC-TEST-10** | `testPerAgentRetryExceededForceAdvance` | Unit Test | Giả lập Planner liên tục sinh đề cương lỗi 2 lần $\rightarrow$ Hệ thống ép chuyển tiếp sang bước tiếp theo, không kẹt mãi tại Planner. |
| **TC-TEST-11** | `testHeartbeatEmission` | Integration Test | Thực thi tác vụ kéo dài 35 giây $\rightarrow$ Kiểm tra Client nhận được ít nhất 2 sự kiện SSE `heartbeat` (sau 15s và 30s). |
| **TC-TEST-12** | `testSecurityContextPropagation` | Unit Test | Kiểm tra `SecurityContextHolder.getContext()` trong Virtual Thread thực thi tác vụ $\rightarrow$ Đúng thông tin người dùng từ Servlet Thread ban đầu. |
| **TC-TEST-13** | `testZeroDiskReadDuringNormalFlow` | Unit Test | Trong quá trình chuyển tiếp từ Planner sang Retriever $\rightarrow$ Retriever đọc `planner.md` trực tiếp từ RAM Map của `TaskExecutionContext` mà không gọi I/O đọc đĩa. |
| **TC-TEST-14** | `testHallucinationProofAgentKeyValidation` | Unit Test | Giả lập LLM sinh `nextAgent="unknown_bot"` $\rightarrow$ `WorkflowStep.fromAgentKey()` ném `IllegalArgumentException`, Supervisor bắt lỗi và tăng retry an toàn. |
| **TC-TEST-15** | `testStepTimeoutSafeguard` | Unit Test | Giả lập Retriever bị treo quá 60 giây $\rightarrow$ `executeAgentWithTimeout()` ngắt luồng an toàn, ném TimeoutException và chuyển sang xử lý lỗi. |

---

## 10. Kết Luận Thiết Kế Chi Tiết (Detailed Design Summary)

Tài liệu Thiết kế Chi tiết **Tuần 7 (DDD-EAP-W7-001)** đã hoàn thiện việc chuyển giao các nguyên lý kiến trúc sang đặc tả kỹ thuật chi tiết:
1. **Cấu trúc lớp và phân định trách nhiệm C4 Level 3 & 4** rõ ràng, minh định vai trò tối cao của `SupervisorOrchestrator` và sự độc lập của 4 `WorkerAgent`.
2. **Hợp đồng giao diện, dữ liệu và lưu trữ** chuẩn hóa: phân định tường minh giữa bảng cơ sở dữ liệu `task` và thư mục tệp artifacts tự tăng phiên bản `tasks/{taskId}/`.
3. **Các quy trình động và sơ đồ tuần tự** bao phủ trọn vẹn cả trường hợp thuận lợi (Happy Path), trường hợp phản biện quay lui (Backtrack), trường hợp phục hồi sau sự cố (Crash Recovery) và kịch bản thoái lui mềm dẻo (Graceful Degradation).
4. **Hệ thống ghi nhật ký, tracing và quan sát đa tầng** ghi vết toàn diện tư duy nội bộ của các Agent và quá trình ra quyết định của Supervisor vào tệp `audit-trail.jsonl` và luồng SSE trực tiếp.
5. **Đặc tả thuật toán thủ tục, mô hình đa luồng ảo Java 21, bộ phát nhịp tim và ma trận truy vết kiểm thử** cung cấp đầy đủ thông số kỹ thuật chuẩn xác, sẵn sàng phục vụ việc nghiệm thu và triển khai mã nguồn.

