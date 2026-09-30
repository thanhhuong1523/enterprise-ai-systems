# TÀI LIỆU THIẾT KẾ KIẾN TRÚC (ADD)
**Tuần 7: Mạng Lưới Đa Tác Tử Phối Hợp & Bền Vững Trạng Thái (Multi-Agent Persistence & Orchestration)**

---

## 1. Kiểm Soát Tài Liệu (Document Control)

### 1.1. Thông Tin Tài Liệu
| Thuộc tính | Giá trị |
| :--- | :--- |
| **Tiêu đề Tài liệu** | Tài liệu Thiết kế Kiến trúc Hệ thống - Tuần 7 (ADD-007) |
| **Dự án** | Nền tảng Doanh nghiệp VCC (VCC Enterprise AI Platform - VCC-EAP) |
| **Phân hệ** | Điều phối Đa Tác tử Phân cấp Giám sát & Bền vững Trạng thái (Hierarchical Multi-Agent Supervisor & State Persistence) |
| **Phiên bản** | **2.0 (Official Baseline)** |
| **Trạng thái** | **ĐÃ PHÊ DUYỆT (APPROVED)** |
| **Tác giả** | Senior Software Architect / Lead Architect |
| **Ngày phát hành** | 2026-09-24 |
| **Khung tham chiếu** | **IEEE Std 42010-2011** (Đặc tả Kiến trúc Hệ thống & Phần mềm); **IEEE Std 1016-2009** (Thiết kế Kiến trúc Phần mềm); **C4 Model** (Context, Container, Component); **Architecture Decision Records (ADRs)**; **Java 21 (Virtual Threads) & Spring Boot 3.x**. |

### 1.2. Lịch Sử Thay Đổi (Revision History)
| Phiên bản | Ngày | Tác giả | Mô tả Thay đổi |
| :--- | :--- | :--- | :--- |
| 1.0 | 2026-09-21 | Senior Software Architect | Dự thảo cấu trúc kiến trúc phân hệ Đa tác tử và mô hình Giám sát trung tâm. |
| 1.1 | 2026-09-23 | Senior Software Architect | Bổ sung thiết kế Lưu trữ kép (Dual Persistence) và quy trình tự phục hồi sau sự cố. |
| **2.0** | **2026-09-24** | **Lead Architect** | Chuẩn hóa tài liệu theo chuẩn IEEE 42010 và C4 Model; chốt các bất biến kiến trúc, sơ đồ luồng phối hợp và ma trận kiểm chứng kiến trúc cho môi trường đơn máy chủ. |

---

## 2. Giới Thiệu & Bối Cảnh Kiến Trúc (Architecture Scope)

### 2.1. Mục Tiêu Kiến Trúc
Tài liệu này xác lập thiết kế kiến trúc hệ thống cấp cao cho phân hệ **Mạng Lưới Đa Tác Tử Phối Hợp & Bền Vững Trạng Thái** trong nền tảng VCC-EAP. Phân hệ được thiết kế nhằm đạt được các mục tiêu kiến trúc trọng yếu:
* **Chuyên môn hóa & Thẩm định Độc lập**: Thiết lập mô hình phối hợp đa tác tử phân cấp (Hierarchical Multi-Agent) gồm 4 tác tử thừa hành chuyên môn hóa cao (Planner, Retriever, Writer, Critic) đặt dưới sự điều phối độc quyền của Tác tử Giám sát (Supervisor) theo mô hình Hub-and-Spoke.
* **Bền vững Trạng thái & Tự Phục hồi Tuyệt đối (Zero-Loss Recovery)**: Hiện thực hóa cơ chế Lưu trữ kép (Dual Persistence), đảm bảo hệ thống có khả năng tự động khôi phục 100% ngữ cảnh và tiếp tục thực thi từ đúng bước bị gián đoạn sau khi máy chủ gặp sự cố sập nguồn hoặc khởi động lại đột ngột.
* **An toàn Vận hành & Phòng chống Treo Hệ thống (Loop Guard & Graceful Degradation)**: Kiểm soát chặt chẽ số vòng lặp tương tác giữa Writer và Critic; chủ động thoái lui mềm dẻo (Hoàn thành kèm Cảnh báo) khi chạm trần thử lại, triệt tiêu hoàn toàn nguy cơ vòng lặp vô hạn.
* **Trải nghiệm Thời gian thực Liên tục (Real-Time SSE & Anti-Timeout Heartbeat)**: Tích hợp trực tiếp vào giao diện khung chat hiện hành, truyền phát liên tục tiến trình xử lý và duy trì nhịp tim định kỳ (Heartbeat 15s) trên luồng ảo độc lập để loại bỏ nguy cơ ngắt kết nối HTTP 504 Gateway Timeout.
* **Bảo tồn và Tích hợp Không Phá vỡ (Non-Breaking Integration)**: Kế thừa toàn bộ nền tảng RAG (Tuần 5) và công cụ MCP (Tuần 6); sử dụng cơ chế phân loại ý định thông minh bằng LLM để định tuyến chính xác giữa các luồng xử lý mà không làm gián đoạn mã nguồn hiện hữu.

### 2.2. Ranh Giới Phạm Vi Kiến Trúc (Architectural Scope)
* **Thuộc phạm vi thiết kế kiến trúc**:
  1. Cấu trúc phân tầng và phân định ranh giới giữa các thành phần theo mô hình C4 (Mức 1 Context, Mức 2 Container, Mức 3 Component).
  2. Nguyên lý điều phối tập trung (Supervisor Pattern) và hợp đồng trao đổi dữ liệu trừu tượng giữa Supervisor và các Worker Agents.
  3. Chiến lược Lưu trữ Kép (Dual Persistence Architecture): Phân định ranh giới giữa trạng thái điều phối trên Cơ sở Dữ liệu quan hệ và không gian lưu trữ artifacts văn bản trên Ổ lưu trữ cục bộ.
  4. Kiến trúc tự động phát hiện và khôi phục tác vụ dở dang khi khởi động ứng dụng (Crash Recovery Architecture).
  5. Cơ chế kiểm soát vòng lặp, hạn mức thử lại và chiến lược thoái lui mềm dẻo (Graceful Degradation).
  6. Kênh truyền thông Server-Sent Events (SSE) tích hợp xung nhịp Heartbeat định kỳ trên Java 21 Virtual Threads.
  7. Hồ sơ các quyết định kiến trúc then chốt (ADRs) và ma trận xác thực kiến trúc.
* **Nằm ngoài phạm vi thiết kế kiến trúc**:
  - Mã nguồn cài đặt cụ thể từng lớp Java, định nghĩa interface, hàm chi tiết hoặc cú pháp Record DTO (thuộc phạm vi Tài liệu Thiết kế Chi tiết - Detailed Design).
  - Cú pháp DDL tạo bảng cơ sở dữ liệu chi tiết, các chỉ mục SQL cụ thể hoặc cấu trúc lớp thực thể ORM.

---

## 3. Mục Tiêu Chất Lượng & Ràng Buộc Kiến Trúc (Quality Attributes & Constraints)

### 3.1. Các Cam Kết Mức Độ Dịch Vụ Kiến Trúc (Architectural SLAs)
1. **SLA Khôi Phục Sau Sự Cố (Reliability / Recovery SLA)**:
   * Tỷ lệ khôi phục thành công luồng xử lý sau sự cố sập nguồn hoặc khởi động lại ứng dụng: **100%**.
   * Hệ thống tự động tiếp tục tác vụ từ đúng tác tử đang xử lý dở dang hoặc chuyển bước kế tiếp nếu sản phẩm của tác tử đó đã được nghiệm thu trước sự cố; không thực thi lại từ đầu các bước đã hoàn tất.
2. **SLA An Toàn Vận Hành & Chống Treo Hệ Thống (Safety / Loop Guard SLA)**:
   * Tỷ lệ rơi vào vòng lặp vô hạn giữa các tác tử: **0%**.
   * Giới hạn thử lại toàn cục: tối đa **5 lần/tác vụ**; giới hạn thử lại cục bộ: tối đa **2 lần/tác tử**.
3. **SLA Giữ Kết Nối & Trải Nghiệm Khách (Connection Availability SLA)**:
   * Tỷ lệ lỗi ngắt kết nối do quá hạn đường truyền (HTTP 504 Gateway Timeout): **0%**.
   * Tần suất gửi tín hiệu nhịp tim giữ kết nối (Heartbeat): **15 giây/lần** trong suốt thời gian thực thi tác vụ nặng.
4. **SLA Thời Gian Chờ Từng Bước (Step-Level Timeout SLA)**:
   * Thời gian thực thi tối đa cho một bước tác tử đơn lẻ: **60 giây**. Nếu quá hạn, hệ thống chủ động ngắt an toàn và chuyển sang quy trình xử lý lỗi/thử lại có kiểm soát.

### 3.2. Mười Ràng Buộc Bất Biến Kiến Trúc (Non-Negotiable Invariants)
1. **Điểm Chạm Khung Chat Duy Nhất (Single Chat Touchpoint)**: Người dùng tương tác duy nhất qua giao diện khung chat hiện hành kết nối qua SSE stream; không tạo API batch riêng biệt và không áp dụng cơ chế Polling định kỳ từ phía Client.
2. **Bảo Tồn Nguyên Vẹn Hệ Thống Hiện Hữu (Non-Breaking Integration)**: Bảo lưu hoàn toàn mã nguồn của phân hệ RAG (Tuần 5) và công cụ MCP (Tuần 6); tích hợp phân hệ mới thông qua cơ chế phân tuyến thông minh tại bộ điều phối.
3. **Phân Tuyến Ý Định Bằng Ngữ Nghĩa (Semantic Intent Routing)**: Sử dụng mô hình ngôn ngữ để phân loại ý định người dùng; tuyệt đối không so khớp chuỗi ký tự hoặc từ khóa gán cứng.
4. **Cấm Giao Tiếp Ngang Hàng (No Peer-to-Peer Communication)**: Các tác tử thừa hành bị nghiêm cấm trao đổi trực tiếp với nhau; 100% luồng thông tin và sản phẩm trung gian phải đi qua Tác tử Giám sát.
5. **Không Sử Dụng Tác Tử Kết Thúc Độc Lập (No Finalizer Agent)**: Bản thảo do Writer tạo ra sau khi được Critic thẩm định và Supervisor phê duyệt sẽ trở thành kết quả bàn giao chính thức; không tạo tác tử kết thúc trung gian gây dư thừa.
6. **Thẩm Định Độc Lập Khách Quan (Objective Verification)**: Mọi kết quả do Worker Agent tạo ra đều phải trải qua bước suy luận đánh giá độc lập của Supervisor; cấm tác tử thừa hành tự quyết định bỏ qua bước kiểm định.
7. **Thoái Lui Mềm Dẻo (Graceful Degradation)**: Khi chạm hạn mức thử lại tối đa, hệ thống bàn giao bản thảo tốt nhất hiện có kèm văn bản cảnh báo ghi nhận các điểm tồn đọng; trạng thái Thất bại chỉ áp dụng cho lỗi hạ tầng vật lý.
8. **Quản Lý Phiên Bản Tự Tăng (Auto-Incrementing Versioning)**: Các sản phẩm nháp được đánh số phiên bản độc lập tăng dần; chỉ Supervisor mới có thẩm quyền thăng cấp bản nháp thành tài liệu chính thức của quy trình.
9. **Đường Ống Kháng Lỗi Dữ Liệu AI (In-Memory JSON Resilience)**: Chuỗi dữ liệu phản hồi từ LLM được xử lý chuẩn hóa cú pháp đa tầng trong bộ nhớ RAM trước khi đưa vào logic điều phối.
10. **Bảo Toàn Ngữ Cảnh Bảo Mật Trên Luồng Ảo (Security Context Propagation)**: Tác vụ điều phối chạy trên luồng ảo độc lập phải được sao chép đầy đủ ngữ cảnh xác thực và quyền hạn từ phiên người dùng ban đầu.

---

## 4. Kiến Trúc Hệ Thống Theo Mô Hình C4 (C4 Architectural Views)

### 4.1. C1 — System Context (Ngữ Cảnh Hệ Thống)

Sơ đồ ngữ cảnh hệ thống xác định các tác nhân bên ngoài và các hệ thống phụ trợ tương tác với nền tảng VCC-EAP khi bổ sung phân hệ Điều phối Đa Tác tử.

```mermaid
flowchart TD
    User["Cán bộ / Chuyên viên Nghiệp vụ<br/>[Person: Employee, Dept Manager]"]
    Admin["Quản trị viên Hệ thống<br/>[Person: System Admin]"]
    
    subgraph VCC_EAP_System ["NỀN TẢNG VCC-EAP (ENTERPRISE AI PLATFORM)"]
        CorePlatform["Phân Hệ Xử Lý Yêu Cầu & Điều Phối Đa Tác Tử<br/>[Software System: VCC-EAP]"]
    end

    EnterpriseData[("Cơ Sở Tri Thức & Dữ Liệu Doanh Nghiệp<br/>[External System: Documents, SQL, Vectors]")]
    LLMProvider["Dịch Vụ Mô Hình Ngôn Ngữ Doanh Nghiệp<br/>[External System: Google Gemini / Cloud LLM]"]

    User -->|"1. Gửi yêu cầu soạn báo cáo phức tạp qua Khung Chat (HTTP POST Stream)"| CorePlatform
    CorePlatform -->|"2. Truyền phát tiến trình từng bước, nhịp tim và báo cáo hoàn chỉnh (SSE)"| User
    Admin -->|"Theo dõi hoạt động, trạng thái tác vụ & nhật ký hệ thống"| CorePlatform
    CorePlatform -->|"3. Tra cứu văn bản quy chế, trích dẫn nội bộ"| EnterpriseData
    CorePlatform -->|"4. Gửi Prompt phân tích, soạn thảo, phản biện & giám sát"| LLMProvider
    LLMProvider -->|"5. Phản hồi nội dung đề cương, dữ liệu, bản thảo & phán quyết"| CorePlatform

    style User fill:#E1F5FE,stroke:#0288D1,stroke-width:2px,color:#01579B
    style Admin fill:#ECEFF1,stroke:#607D8B,stroke-width:2px,color:#263238
    style CorePlatform fill:#E8F5E9,stroke:#2E7D32,stroke-width:3px,color:#1B5E20
    style EnterpriseData fill:#FFF8E1,stroke:#FFA000,stroke-width:2px,color:#E65100
    style LLMProvider fill:#F3E5F5,stroke:#7B1FA2,stroke-width:2px,color:#4A148C
    style VCC_EAP_System fill:#FAFAFA,stroke:#9E9E9E,stroke-dasharray: 5 5
```

---

### 4.2. C2 — Container View (Kiến Trúc Container & Phân Định Ranh Giới)

Sơ đồ Container phân rã hệ thống VCC-EAP thành các khối thực thi và vùng lưu trữ vật lý, làm nổi bật chiến lược Lưu trữ Kép (Dual Persistence) và phân bổ tài nguyên.

```mermaid
flowchart TB
    subgraph ClientLayer ["Tầng Giao Diện Người Dùng (Client Container)"]
        SPA["Ứng Dụng Khung Chat (Single Page Application)<br/>[React 18, TypeScript, ChatWidget]<br/>Gửi yêu cầu và tiếp nhận SSE Stream trực tiếp"]
    end

    subgraph AppServerContainer ["Máy Chủ Ứng Dụng (Spring Boot 3.x / Java 21)"]
        StreamGateway["Cổng Tiếp Nhận & Phân Tuyến Luồng<br/>[REST / SSE Controller & Intent Classifier]<br/>Định tuyến yêu cầu thường sang RAG, yêu cầu sâu sang Supervisor"]
        
        SupervisorCore["Bộ Điều Phối Đa Tác Tử Trung Tâm<br/>[Supervisor Orchestration Engine]<br/>Quản trị State Machine, điều phối Worker Agents & nhịp tim"]
        
        WorkerAgentsPool["Nhóm Tác Tử Chuyên Môn (Worker Agents Pool)<br/>[Planner, Retriever, Writer, Critic]<br/>Xử lý nghiệp vụ theo phân công độc quyền"]
        
        ResilienceSubsystem["Đường Ống Tự Kháng Lỗi Dữ Liệu (In-RAM)<br/>[Resilience Engine Facade]<br/>Làm sạch và cân bằng cú pháp phản hồi từ LLM"]
        
        RecoveryManager["Bộ Quản Trị Khôi Phục Sau Sự Cố<br/>[Crash Recovery Manager]<br/>Quét và tái tục các tác vụ dở dang khi ứng dụng khởi động"]
    end

    subgraph DualPersistenceStorage ["Tầng Lưu Trữ Kép (Dual Persistence Storage Container)"]
        RelationalDB[("Cơ Sở Dữ Liệu Quan Hệ (PostgreSQL)<br/>[Bảng tbl_tasks]<br/>Chỉ lưu trữ Metadata, trạng thái điều phối & chỉ số retry")]
        LocalDiskStorage[("Ổ Lưu Trữ Tệp Bền Vững (Local File Storage)<br/>[Thư mục tasks/{taskId}/]<br/>Lưu trữ toàn bộ Artifacts văn bản (.md) và lịch sử phiên bản")]
    end

    subgraph ExternalServices ["Dịch Vụ Bên Ngoài"]
        EnterpriseLLM["Dịch Vụ Trí Tuệ Nhân Tạo (Google Gemini Cloud API)"]
    end

    SPA -->|"POST /api/v1/ai/assistant/chat/stream (SSE Stream)"| StreamGateway
    StreamGateway -->|"Kích hoạt luồng nghiên cứu sâu trên Virtual Thread"| SupervisorCore
    SupervisorCore -->|"Khởi tạo & cập nhật trạng thái tác vụ"| RelationalDB
    SupervisorCore -->|"Phân công bước làm việc (AgentRequest)"| WorkerAgentsPool
    WorkerAgentsPool -->|"Gửi Prompt & nhận phản hồi"| EnterpriseLLM
    EnterpriseLLM -.->|"Chuỗi phản hồi thô"| ResilienceSubsystem
    ResilienceSubsystem -->|"Dữ liệu cấu trúc sạch"| WorkerAgentsPool
    WorkerAgentsPool -->|"Ghi tệp nháp tự tăng phiên bản (-tmp-vN.md)"| LocalDiskStorage
    WorkerAgentsPool -->|"Báo cáo kết quả bước (AgentResult)"| SupervisorCore
    SupervisorCore -->|"Thăng cấp tệp chính thức (*.md)"| LocalDiskStorage
    SupervisorCore -->|"Truyền sự kiện tiến trình & Heartbeat"| SPA
    RecoveryManager -->|"Quét tác vụ RUNNING khi khởi động"| RelationalDB
    RecoveryManager -->|"Nạp artifacts đã có vào RAM Context"| LocalDiskStorage
    RecoveryManager -->|"Kích hoạt tiếp tục chu trình"| SupervisorCore

    style ClientLayer fill:#E3F2FD,stroke:#1565C0,stroke-width:1px
    style AppServerContainer fill:#F1F8E9,stroke:#33691E,stroke-width:2px
    style DualPersistenceStorage fill:#FFF3E0,stroke:#E65100,stroke-width:1px
    style ExternalServices fill:#F3E5F5,stroke:#4A148C,stroke-width:1px
```

---

### 4.3. C3 — Component View (Kiến Trúc Thành Phần Phân Hệ Đa Tác Tử)

Sơ đồ Thành phần mô tả chi tiết các khối chức năng bên trong Máy chủ ứng dụng phục vụ trực tiếp cho phân hệ Đa tác tử và Bền vững trạng thái.

```mermaid
flowchart TD
    subgraph AssistantSubsystem ["Phân Hệ Trợ Lý & Điều Phối Đa Tác Tử"]
        
        subgraph IngressRouting ["Tầng Tiếp Nhận & Phân Tuyến Ý Định"]
            ChatController["Assistant Stream Controller<br/>Tiếp nhận HTTP POST Stream"]
            IntentClassifier["Multi-Agent Intent Classifier<br/>Phân loại yêu cầu qua LLM siêu nhẹ"]
            ExistingOrchestrator["Legacy Agent Orchestrator<br/>Điều hướng RAG & MCP Tools"]
        end

        subgraph SupervisorEngine ["Tầng Đầu Não Giám Sát (Supervisor Core Engine)"]
            SupervisorOrchestrator["Supervisor Orchestrator<br/>Quản trị vòng lặp điều phối chính"]
            ReasoningEngine["Supervisor Reasoning Engine<br/>Thẩm định chất lượng đầu ra của từng bước"]
            HeartbeatEmitter["Heartbeat Virtual Thread Emitter<br/>Bắn nhịp tim 15s giữ kết nối"]
            LoopGuard["Loop Guard & Degradation Manager<br/>Kiểm soát số lần retry & tạo cảnh báo"]
        end

        subgraph WorkerAgentsGroup ["Tầng Tác Tử Thừa Hành Chuyên Môn (Worker Agents)"]
            PlannerAgent["Planner Agent<br/>Xây dựng đề cương nghiên cứu"]
            RetrieverAgent["Retriever Agent<br/>Tra cứu tri thức & trích dẫn văn bản"]
            WriterAgent["Writer Agent<br/>Soạn thảo báo cáo chính sách hoàn chỉnh"]
            CriticAgent["Critic Agent<br/>Phản biện độc lập & chống bịa đặt"]
        end

        subgraph ResilienceModule ["Tầng Kháng Lỗi Dữ Liệu (Resilience)"]
            JsonResilienceFacade["Resilience Engine Facade<br/>Bộ lọc Regex L1 & Cân bằng Stack L2 in-RAM"]
        end

        subgraph PersistenceRecoveryModule ["Tầng Bền Vững & Phục Hồi (Persistence & Recovery)"]
            StatePersistenceAdapter["Task State Persistence Adapter<br/>Cập nhật trạng thái vào DB"]
            ArtifactStorageAdapter["Artifact Storage File Adapter<br/>Quản lý tệp nháp & thăng cấp file chính thức"]
            CrashRecoveryService["Crash Recovery Service<br/>Lắng nghe ApplicationReadyEvent để phục hồi"]
        end
    end

    ChatController --> IntentClassifier
    IntentClassifier -->|"Yêu cầu RAG / Công cụ đơn"| ExistingOrchestrator
    IntentClassifier -->|"Yêu cầu Nghiên cứu sâu"| SupervisorOrchestrator

    SupervisorOrchestrator --> HeartbeatEmitter
    SupervisorOrchestrator --> StatePersistenceAdapter
    SupervisorOrchestrator --> ArtifactStorageAdapter
    SupervisorOrchestrator --> LoopGuard

    SupervisorOrchestrator --> PlannerAgent
    SupervisorOrchestrator --> RetrieverAgent
    SupervisorOrchestrator --> WriterAgent
    SupervisorOrchestrator --> CriticAgent

    PlannerAgent -.-> JsonResilienceFacade
    RetrieverAgent -.-> JsonResilienceFacade
    WriterAgent -.-> JsonResilienceFacade
    CriticAgent -.-> JsonResilienceFacade

    PlannerAgent --> ArtifactStorageAdapter
    RetrieverAgent --> ArtifactStorageAdapter
    WriterAgent --> ArtifactStorageAdapter
    CriticAgent --> ArtifactStorageAdapter

    SupervisorOrchestrator --> ReasoningEngine
    CrashRecoveryService --> StatePersistenceAdapter
    CrashRecoveryService --> ArtifactStorageAdapter
    CrashRecoveryService --> SupervisorOrchestrator

    style IngressRouting fill:#E8EAF6,stroke:#3F51B5,stroke-width:1px
    style SupervisorEngine fill:#E8F5E9,stroke:#2E7D32,stroke-width:2px
    style WorkerAgentsGroup fill:#FFF9C4,stroke:#FBC02D,stroke-width:1px
    style ResilienceModule fill:#FCE4EC,stroke:#C2185B,stroke-width:1px
    style PersistenceRecoveryModule fill:#FFF3E0,stroke:#FF9800,stroke-width:1px
```

---

## 5. Các Cơ Chế Kiến Trúc Cốt Lõi (Core Architectural Mechanisms)

### 5.1. Cơ Chế Điều Phối Đa Tác Tử Toàn Diện (Multi-Agent Coordination & Orchestration Engine)

Phân hệ điều phối đa tác tử giải quyết bài toán phức tạp về phân rã nhiệm vụ, trao đổi dữ liệu và kiểm soát chất lượng đầu ra thông qua mô hình Giám sát Phân cấp (Hierarchical Supervisor Hub-and-Spoke Pattern). Cơ chế này định hình cách thức các tác tử cộng tác, chuyển giao trạng thái và xử lý tình huống bất thường.

#### 5.1.1. Mô Hình Phân Cấp Giám Sát (Hub-and-Spoke Architecture) & Cô Lập Ngang Hàng
* **Cấu trúc hình sao tập trung**: Tác tử Giám sát (Supervisor) đóng vai trò là "Tổng công trình sư" duy nhất đứng ở vị trí trung tâm, chịu trách nhiệm quản lý vòng đời tác vụ, tiếp nhận yêu cầu từ người dùng, phân bổ nhiệm vụ cho từng tác tử chuyên trách và nghiệm thu sản phẩm cuối cùng.
* **Cấm tuyệt đối giao tiếp ngang hàng (No Peer-to-Peer Communication)**:
  - Các tác tử thừa hành (Planner, Retriever, Writer, Critic) hoàn toàn không biết về sự tồn tại của nhau, không có kênh truyền thông trực tiếp và không thể gọi phương thức của nhau.
  - Mọi dữ liệu bàn giao từ tác tử này sang tác tử khác (ví dụ: đề cương từ Planner sang Retriever, tài liệu từ Retriever sang Writer) đều bắt buộc phải đi qua Supervisor.
  - Thiết kế này loại bỏ hoàn toàn các rủi ro kinh điển của mạng tác tử tự do: hiện tượng phân mảnh trạng thái (State Fragmentation), tranh chấp tài nguyên (Resource Contention), và mất khả năng kiểm toán nguồn gốc dữ liệu.

#### 5.1.2. Máy Trạng Thái Điều Phối (Finite State Machine) & Bốn Quyết Định Chuyển Tuyến
Chu trình xử lý của một tác vụ được quản lý như một Máy trạng thái hữu hạn (FSM) vận hành trong luồng điều phối của Supervisor. Sau khi một Worker Agent hoàn thành bước xử lý của mình, Supervisor kích hoạt động cơ suy luận để đưa ra một trong bốn quyết định chuyển tuyến:

1. **Chuyển Tiếp Hợp Chuẩn (`PASS`)**:
   - *Điều kiện kích hoạt*: Kết quả bước đạt chuẩn chất lượng theo tiêu chí nghiệp vụ.
   - *Hành vi*: Supervisor thăng cấp bản nháp thành tài liệu chính thức (`*.md`), làm sạch các phản hồi nhắc nhở cũ, và chuyển quyền xử lý sang tác tử kế tiếp theo chuỗi nghiệp vụ chuẩn:
     $$\text{Planner} \xrightarrow{\text{PASS}} \text{Retriever} \xrightarrow{\text{PASS}} \text{Writer} \xrightarrow{\text{PASS}} \text{Critic}$$
2. **Yêu Cầu Làm Lại Tại Chỗ (`RETRY_CURRENT`)**:
   - *Điều kiện kích hoạt*: Sản phẩm của tác tử hiện tại chưa đạt yêu cầu do chính tác tử đó thực hiện chưa đầy đủ (ví dụ: Planner lập đề cương sơ sài thiếu các mục trọng yếu, Retriever tìm thiếu thông tin, Writer viết văn phong chưa phù hợp).
   - *Hành vi*: Supervisor tăng chỉ số đếm thử lại (`retryCount`), đính kèm lời chỉ đạo/nhận xét cụ thể (`feedback`) vào ngữ cảnh, và yêu cầu chính tác tử đó sinh ra bản nháp phiên bản tiếp theo (`tmp-v{n+1}.md`).
3. **Quay Lui Về Bước Tiền Đề (`BACKTRACK`)**:
   - *Điều kiện kích hoạt*: Phát hiện lỗi hoặc thiếu sót bắt nguồn từ khâu tiền đề của bước trước đó.
     - *Ví dụ 1*: Writer khi đang viết phát hiện tài liệu do Retriever thu thập bị thiếu hẳn số liệu của một điều khoản quan trọng trong đề cương $\rightarrow$ Supervisor chỉ đạo quay lui về Retriever để tra cứu bổ sung.
     - *Ví dụ 2*: Critic phát hiện cấu trúc đề cương ban đầu của Planner có thiếu sót căn bản dẫn đến bài viết bị chệch hướng $\rightarrow$ Supervisor chỉ đạo quay lui về Planner để tái cấu trúc đề cương.
   - *Hành vi*: Supervisor tăng chỉ số thử lại, thiết lập phản hồi nguyên nhân, và điều phối quay lại tác tử tiền đề xử lý lại từ điểm sai lệch.
4. **Nghiệm Thu Toàn Phần (`COMPLETE`)**:
   - *Điều kiện kích hoạt*: Tác tử Phản biện (Critic) đưa ra phán quyết phê duyệt (`APPROVED`), bài viết bám sát 100% dữ liệu tra cứu và không có chi tiết tự suy diễn, đồng thời Supervisor độc lập đồng thuận với kết quả.
   - *Hành vi*: Supervisor thăng cấp bản thảo cuối cùng của Writer thành sản phẩm bàn giao chính thức, cập nhật trạng thái tác vụ thành `COMPLETED`, và truyền phát toàn bộ nội dung báo cáo về khung chat người dùng.

```mermaid
stateDiagram-v2
    [*] --> PENDING: Khởi tạo Task
    PENDING --> RUNNING_PLANNER: Supervisor kích hoạt Planner

    state "Bước 1: Lập Đề Cương" as S1 {
        RUNNING_PLANNER --> EVAL_PLANNER: Planner trả về đề cương
        EVAL_PLANNER --> RUNNING_PLANNER: RETRY_CURRENT (Lập lại đề cương)
    }

    EVAL_PLANNER --> RUNNING_RETRIEVER: PASS (Đề cương đạt chuẩn)

    state "Bước 2: Thu Thập Dữ Liệu" as S2 {
        RUNNING_RETRIEVER --> EVAL_RETRIEVER: Retriever trả về tài liệu
        EVAL_RETRIEVER --> RUNNING_RETRIEVER: RETRY_CURRENT (Tra cứu lại)
        EVAL_RETRIEVER --> RUNNING_PLANNER: BACKTRACK (Sửa đề cương)
    }

    EVAL_RETRIEVER --> RUNNING_WRITER: PASS (Đủ tài liệu & căn cứ)

    state "Bước 3: Soạn Thảo Báo Cáo" as S3 {
        RUNNING_WRITER --> EVAL_WRITER: Writer trả về bản thảo
        EVAL_WRITER --> RUNNING_WRITER: RETRY_CURRENT (Viết lại bản thảo)
        EVAL_WRITER --> RUNNING_RETRIEVER: BACKTRACK (Thiếu dữ liệu gốc)
    }

    EVAL_WRITER --> RUNNING_CRITIC: PASS (Bản thảo hoàn chỉnh)

    state "Bước 4: Thẩm Định Độc Lập" as S4 {
        RUNNING_CRITIC --> EVAL_CRITIC: Critic thẩm định đối chiếu
        EVAL_CRITIC --> RUNNING_WRITER: BACKTRACK (Yêu cầu Writer sửa lỗi)
        EVAL_CRITIC --> RUNNING_RETRIEVER: BACKTRACK (Yêu cầu tìm thêm bằng chứng)
    }

    EVAL_CRITIC --> COMPLETED: COMPLETE (Critic APPROVED & Supervisor đồng thuận)

    %% Nhánh thoái lui an toàn
    EVAL_PLANNER --> COMPLETED_WITH_WARNING: Chạm trần Retry (Max = 5)
    EVAL_RETRIEVER --> COMPLETED_WITH_WARNING: Chạm trần Retry (Max = 5)
    EVAL_WRITER --> COMPLETED_WITH_WARNING: Chạm trần Retry (Max = 5)
    EVAL_CRITIC --> COMPLETED_WITH_WARNING: Chạm trần Retry (Max = 5)

    COMPLETED --> [*]: Bàn giao báo cáo chính thức
    COMPLETED_WITH_WARNING --> [*]: Bàn giao báo cáo tốt nhất kèm WARNING.md
```

#### 5.1.3. Đường Ống Tổng Hợp Ngữ Cảnh Dữ Liệu Theo Bước (Step Context Resolution Pipeline)
Để đảm bảo các tác tử chuyên môn nhận đúng và đủ thông tin cần thiết mà không vi phạm nguyên tắc cô lập và không làm nghẽn bộ nhớ, Supervisor đóng vai trò là bộ lọc và tổng hợp ngữ cảnh (Context Resolver) trực tiếp trong RAM:

* **Ngữ cảnh cho Planner**:
  - *Dữ liệu đầu vào*: Câu lệnh yêu cầu nguyên bản của người dùng (`userRequest`).
  - *Dữ liệu bổ trợ*: Chỉ đạo chỉnh sửa từ Supervisor (`lastFeedback`) nếu bước này được kích hoạt do quay lui.
  - *Mục tiêu*: Tập trung tối đa vào cấu trúc logic, không bị phân tâm bởi dữ liệu tài liệu thô.
* **Ngữ cảnh cho Retriever**:
  - *Dữ liệu đầu vào*: Đề cương chính thức đã được Supervisor duyệt (`planner.md`).
  - *Dữ liệu bổ trợ*: Chỉ đạo tra cứu bổ sung (`lastFeedback`) ghi rõ mục nào trong đề cương đang thiếu căn cứ hoặc cần đào sâu thêm số liệu.
  - *Mục tiêu*: Thu hẹp phạm vi tìm kiếm theo đúng khung đề cương đã định.
* **Ngữ cảnh cho Writer**:
  - *Dữ liệu đầu vào*: Đề cương chuẩn (`planner.md`) kết hợp với toàn bộ dữ liệu văn bản trích dẫn (`retriever.md`).
  - *Dữ liệu bổ trợ*: Văn bản phản biện của Critic (`critic.md`) từ vòng lặp trước đó (nếu có) và chỉ đạo cụ thể của Supervisor.
  - *Mục tiêu*: Viết bài báo cáo hoàn chỉnh bám sát đề cương, trích dẫn chuẩn xác từ tài liệu thu thập và khắc phục triệt để các cảnh báo của Critic.
* **Ngữ cảnh cho Critic**:
  - *Dữ liệu đầu vào*: Bộ ba dữ liệu đối soát độc lập (Triangulation Context):
    1. Đề cương ban đầu (`planner.md`) để kiểm tra mức độ đáp ứng cấu trúc;
    2. Nguồn dữ liệu tra cứu (`retriever.md`) làm thước đo chân lý (Ground Truth);
    3. Bản thảo bài viết hoàn chỉnh (`writer.md`) của Writer.
  - *Mục tiêu*: Đối soát chéo từng câu, từng số liệu; phát hiện ngay lập tức các nhận định suy diễn, các thông tin không có trong tài liệu gốc để ngăn chặn triệt để hiện tượng bịa đặt (hallucination).

#### 5.1.4. Động Cơ Phán Quyết Giám Sát (Supervisor Reasoning Engine & Verification Gate)
Supervisor không đơn thuần chuyển tiếp dữ liệu theo kiểu máy móc (Pipeline mù), mà sở hữu một "Bộ não suy luận" (Reasoning Engine) độc lập để kiểm chứng chất lượng ở từng chặng:
* **Tiêu chí đánh giá độc lập (Objective Verification Criteria)**:
  - *Với Planner*: Đề cương có logic, khả thi, bao quát đủ các khía cạnh của yêu cầu gốc hay không?
  - *Với Retriever*: Các tài liệu thu thập có thực sự trả lời cho các mục trong đề cương không? Có đính kèm nguồn trích dẫn rõ ràng không?
  - *Với Writer*: Báo cáo có bám sát đề cương không? Các con số, nhận định có lấy từ tài liệu do Retriever cung cấp hay tự ý suy diễn?
  - *Với Critic*: Phán quyết của Critic có công tâm, có chỉ ra bằng chứng cụ thể hay chỉ nhận xét chung chung?
* **Thẩm quyền tối cao & Kháng đường tắt (No Worker Fast-Path)**:
  - Kể cả khi Critic đề xuất `COMPLETE`, nếu Supervisor phát hiện bài viết vẫn còn điểm chưa thỏa đáng, Supervisor có toàn quyền phủ quyết (Veto) và yêu cầu Writer tiếp tục sửa đổi.
  - Worker Agent hoàn toàn không có quyền tự quyết định bỏ qua bước kiểm duyệt của Supervisor.
* **Phòng ngừa định danh lạ (Hallucination-Proof Routing)**:
  - Tên tác tử tiếp theo (`nextAgent`) do bộ não Supervisor sinh ra bắt buộc phải được kiểm định hợp lệ trong danh mục quy chuẩn (`planner`, `retriever`, `writer`, `critic`, `completed`).
  - Nếu mô hình sinh ra tên tác tử không xác định, hệ thống chặn đứng lỗi ngay tại bộ điều phối, ghi nhận phản hồi cảnh báo và không để luồng rơi vào trạng thái không xác định.

* **Quản trị Ngữ cảnh Bộ nhớ Tối ưu (In-RAM Context Lifecycle)**: Trong quá trình xử lý bình thường, ngữ cảnh văn bản được tích lũy và luân chuyển trực tiếp trong bộ nhớ RAM của luồng điều phối, hạn chế tối đa việc đọc lại tệp từ đĩa cứng (Zero-Disk-Read between steps).
* **Độc quyền thẩm định và thăng cấp (Promote)**: Worker Agents chỉ có quyền tạo ra các tệp nháp tạm thời (`tmp-vN.md`). Chỉ khi Supervisor đánh giá kết quả đạt tiêu chuẩn nghiệp vụ, Supervisor mới thực hiện thăng cấp tệp nháp thành tài liệu chính thức (`*.md`).



### 5.2. Chiến Lược Lưu Trữ Kép (Dual Persistence Strategy)
Để đảm bảo sự cân bằng giữa hiệu năng truy vấn điều phối và tính toàn vẹn của các tài liệu dung lượng lớn, kiến trúc phân định ranh giới lưu trữ thành hai vùng độc lập:
1. **Trạng thái Điều phối trong Cơ sở Dữ liệu Quan hệ (Relational DB State)**:
   - Cơ sở dữ liệu quan hệ (PostgreSQL) chỉ lưu trữ các thông tin điều phối siêu nhẹ: Mã định danh tác vụ, câu lệnh gốc của người dùng, trạng thái quy trình (`PENDING`, `RUNNING`, `RETRYING`, `COMPLETED`, `COMPLETED_WITH_WARNING`, `FAILED`), tên tác tử hiện tại đang xử lý, chỉ số đếm lần thử lại, và thông điệp lỗi gần nhất.
   - Tuyệt đối không lưu nội dung văn bản báo cáo hoặc đề cương trong cơ sở dữ liệu nhằm tránh phình to kích thước bảng và khóa bản ghi kéo dài.
2. **Không Gian Lưu Trữ Sản Phẩm Bền Vững Trên Ổ Đĩa (Storage Artifact Space)**:
   - Mỗi tác vụ được cấp phát một thư mục lưu trữ riêng biệt theo mã định danh tác vụ.
   - Thư mục này lưu trữ toàn bộ các tệp nháp đánh số phiên bản tự tăng của từng tác tử, các tệp chính thức sau khi thăng cấp và tệp cảnh báo (nếu có).

### 5.3. Cơ Chế Khôi Phục Tự Động Sau Sự Cố (Zero-Loss Crash Recovery Architecture)
* **Kích hoạt tự động khi khởi động (Event-Driven Startup)**: Khi ứng dụng Spring Boot khởi động lại sau sự cố mất điện hoặc crash, dịch vụ phục hồi sự cố tự động lắng nghe sự kiện sẵn sàng của ứng dụng (`ApplicationReadyEvent`) để quét toàn bộ các tác vụ có trạng thái dở dang (`RUNNING` hoặc `RETRYING`) trong cơ sở dữ liệu.
* **Tái nạp Ngữ cảnh Hai Pha (Two-Phase Context Rehydration)**:
  1. *Pha 1 (Nạp Artifacts)*: Nạp toàn bộ các tệp tài liệu chính thức đã được thăng cấp trước sự cố từ thư mục tác vụ vào bộ nhớ RAM.
  2. *Pha 2 (Đánh giá Vị trí Gián đoạn)*: Nếu sản phẩm của tác tử hiện tại đã có tệp chính thức trên đĩa, Supervisor kích hoạt bộ não suy luận để phán quyết chuyển tiếp sang bước tiếp theo; nếu chưa có tệp chính thức, hệ thống tiếp tục điều phối lại đúng tác tử bị gián đoạn.
* **Đảm bảo không thất thoát công việc**: Nhờ cơ chế này, người dùng không cần phải gửi lại yêu cầu, và hệ thống không phải tốn tài nguyên chạy lại các bước Planner hay Retriever đã hoàn tất thành công.

### 5.4. Cơ Chế Chống Treo, Kiểm Soát Vòng Lặp & Thoái Lui Mềm Dẻo (Loop Guard & Graceful Degradation)
* **Hạn mức thử lại phân cấp**:
  - Hạn mức thử lại toàn cục: Tối đa 5 lần cho toàn bộ chu trình xử lý của tác vụ.
  - Hạn mức thử lại cục bộ: Tối đa 2 lần cho từng tác tử đơn lẻ nhằm ngăn chặn tình huống một tác tử liên tục sinh nội dung lỗi.
* **Thoái lui mềm dẻo (Graceful Degradation)**: Khi đạt trần giới hạn lặp mà sự đồng thuận giữa Writer và Critic chưa đạt tuyệt đối:
  - Hệ thống ngắt chuỗi lặp an toàn, không để rơi vào tình trạng cạn kiệt tài nguyên hoặc treo luồng.
  - Chuyển trạng thái sang `COMPLETED_WITH_WARNING`, tự động tạo văn bản cảnh báo ghi nhận chi tiết các điểm chưa hoàn thiện.
  - Bàn giao bản thảo tốt nhất hiện có của Writer kèm cảnh báo tới người dùng qua SSE.

### 5.5. Kiến Trúc Truyền Phát Sự Kiện & Tín Hiệu Nhịp Tim (SSE Streaming & Anti-Timeout Heartbeat)
* **Kênh truyền Server-Sent Events qua HTTP POST**: Tận dụng kết nối stream liên tục để cập nhật trạng thái làm việc của từng tác tử về giao diện người dùng.
* **Xung nhịp Heartbeat chuyên trách**:
  - Với các bước xử lý kéo dài (tra cứu khối lượng lớn tài liệu, viết báo cáo dài), hệ thống khởi chạy một luồng ảo chuyên trách phát tín hiệu nhịp tim định kỳ 15 giây/lần.
  - Cơ chế này đảm bảo đường truyền giữa Client, Reverse Proxy (Nginx) và Máy chủ không bị đóng bởi các chính sách timeout mạng (chặn đứng lỗi HTTP 504).
* **Đóng luồng an toàn (Graceful Emitter Completion)**: Kênh truyền SSE chỉ được đóng sau khi sự kiện kết quả cuối cùng hoặc cảnh báo lỗi đã được gửi đi thành công.

### 5.6. Phân Tuyến Ý Định Bằng Ngữ Nghĩa & Tích Hợp Không Phá Vỡ (Semantic Routing)
* **Tích hợp phân tầng (Layered Facade)**: Bộ điều phối hiện hành đóng vai trò cổng tiếp nhận; khi có yêu cầu mới, bộ phân loại ý định sử dụng mô hình LLM nhỏ gọn để đánh giá câu lệnh người dùng.
* **Phân định rõ ranh giới**:
  - Yêu cầu tra cứu/hành động đơn giản $\rightarrow$ Chuyển tiếp sang luồng RAG hoặc công cụ MCP của Tuần 5-6.
  - Yêu cầu phân tích, tổng hợp sâu, soạn báo cáo chính sách $\rightarrow$ Chuyển quyền điều khiển cho `SupervisorOrchestrator`.
* Mã nguồn nghiệp vụ của các tuần trước được bảo toàn nguyên vẹn, tuân thủ nguyên lý Mở/Đóng (Open-Closed Principle).

### 5.7. Mô Hình Đa Luồng Ảo & Bảo Toàn Ngữ Cảnh Bảo Mật (Virtual Threads & Security Propagation)
* **Khả năng mở rộng vượt trội**: Mỗi tác vụ điều phối đa tác tử chạy trên một Java 21 Virtual Thread độc lập, cho phép hệ thống đồng thời điều phối nhiều quy trình nặng mà không chiếm dụng tài nguyên hệ điều hành.
* **Sao chép và Dọn dẹp Ngữ cảnh Xác thực**: Ngữ cảnh bảo mật (`SecurityContext`) của người dùng từ luồng Servlet tiếp nhận được sao chép tường minh sang Virtual Thread, đảm bảo các tác tử khi truy vấn dữ liệu nội bộ luôn tuân thủ đúng phân quyền của người dùng đó. Ngữ cảnh được dọn dẹp sạch sẽ trong khối `finally` khi tác vụ kết thúc.

### 5.8. Kiến Trúc Giám Sát, Tracing & Ghi Vết Kiểm Toán Đa Tầng (Multi-Tier Observability & Audit Trail)
Để phục vụ việc giám sát hoạt động thời gian thực và kiểm toán quy trình suy luận của mạng lưới đa tác tử, kiến trúc thiết lập giải pháp quan sát 4 tầng:
1. **Tầng Nhật Ký Ứng Dụng Có Cấu Trúc (Structured MDC Logging)**: Bổ sung ngữ cảnh chẩn đoán (`traceId`, `taskId`, `currentAgent`, `retryCount`, `stepPhase`) vào từng dòng log của máy chủ, cho phép truy vết chính xác theo từng phiên tác vụ.
2. **Tầng Vết Kiểm Toán Bất Biến Theo Tác Vụ (Task Audit Trail)**: Mỗi tác vụ duy trì tệp `tasks/{taskId}/audit-trail.jsonl` theo cơ chế chỉ ghi tiếp (append-only), lưu lại toàn bộ các sự kiện dòng tư duy (`thought`), kết quả bước, quyết định của Supervisor và các lần thăng cấp tài liệu.
3. **Tầng Truyền Phát Trạng Thái Thời Gian Thực (Live SSE Tracing Stream)**: Bắn trực tiếp các sự kiện trạng thái (`agent_status`, `agent_thought`, `agent_feedback`) về khung chat, cho phép người dùng quan sát sống động từng nhịp suy nghĩ và chuyển giao giữa các tác tử.
4. **Tầng Đồng Bộ Trạng Thái Cơ Sở Dữ Liệu (DB State Tracking)**: Cập nhật liên tục trạng thái tiến trình và chỉ số thử lại vào bảng `tbl_tasks`, phục vụ việc tái tục sau sự cố và lập báo cáo quản trị vận hành.

---

## 6. Sơ Đồ Tuần Tự Tương Tác Kiến Trúc (Architectural Sequence Flows)

### 6.1. Luồng Phối Hợp Đa Tác Tử Qua Khung Chat (Happy Path Workflow)

Sơ đồ thể hiện chu trình điều phối chuẩn mực từ khi người dùng gửi yêu cầu tới khi nhận được báo cáo hoàn chỉnh.

```mermaid
sequenceDiagram
    autonumber
    actor User as Người dùng (Khung Chat SPA)
    participant Ctrl as Assistant Stream Controller
    participant Orch as Agent Orchestrator (Router)
    participant Clf as Multi-Agent Intent Classifier
    participant SV as Supervisor Core (Virtual Thread)
    participant DB as Relational DB (tbl_tasks table)
    participant FS as Local Storage (tasks/{id})
    participant PL as Planner Agent
    participant RT as Retriever Agent
    participant WR as Writer Agent
    participant CR as Critic Agent

    User->>Ctrl: POST /api/v1/ai/assistant/chat/stream
    Ctrl->>Orch: streamChat(userPrompt)
    Orch->>Clf: Phân loại ý định (LLM siêu nhẹ)
    Clf-->>Orch: DEEP_RESEARCH (Nghiên cứu chuyên sâu)
    
    Orch->>SV: Khởi chạy điều phối đa tác tử (Virtual Thread)
    Ctrl-->>User: HTTP 200 OK (Mở kết nối SSE Stream)

    activate SV
    Note over SV: Kích hoạt luồng Heartbeat định kỳ 15s
    SV->>DB: Ghi nhận task mới (status=RUNNING, currentAgent=planner)
    SV->>FS: Khởi tạo thư mục tasks/{taskId}/

    %% Bước 1: Planner
    SV-->>User: SSE event: agent_status ["🧭 Đang lập đề cương nghiên cứu..."]
    SV->>PL: execute(AgentRequest) [Timeout 60s]
    PL->>FS: Ghi tệp nháp planner-tmp-v1.md
    PL-->>SV: AgentResult (Đề cương nghiên cứu)
    SV->>SV: Supervisor suy luận đánh giá: Đạt chuẩn (PASS)
    SV->>FS: Thăng cấp tệp chính thức: planner.md
    SV->>DB: Cập nhật task (currentAgent=retriever)

    %% Bước 2: Retriever
    SV-->>User: SSE event: agent_status ["🔍 Đang tra cứu tài liệu & trích dẫn..."]
    SV->>RT: execute(AgentRequest) [Timeout 60s]
    RT->>FS: Ghi tệp nháp retriever-tmp-v1.md
    RT-->>SV: AgentResult (Dữ liệu & Căn cứ trích dẫn)
    SV->>SV: Supervisor suy luận đánh giá: Đủ căn cứ (PASS)
    SV->>FS: Thăng cấp tệp chính thức: retriever.md
    SV->>DB: Cập nhật task (currentAgent=writer)

    %% Bước 3: Writer
    SV-->>User: SSE event: agent_status ["✍️ Đang soạn thảo báo cáo chính sách..."]
    SV->>WR: execute(AgentRequest) [Timeout 60s]
    WR->>FS: Ghi tệp nháp writer-tmp-v1.md
    WR-->>SV: AgentResult (Bản thảo báo cáo)
    SV->>SV: Supervisor suy luận đánh giá: Đầy đủ cấu trúc (PASS)
    SV->>FS: Thăng cấp tệp chính thức: writer.md
    SV->>DB: Cập nhật task (currentAgent=critic)

    %% Bước 4: Critic
    SV-->>User: SSE event: agent_status ["🧐 Đang thẩm định & phản biện độc lập..."]
    SV->>CR: execute(AgentRequest) [Timeout 60s]
    CR->>FS: Ghi tệp nháp critic-tmp-v1.md
    CR-->>SV: AgentResult (Phán quyết: APPROVED, nextAction=COMPLETE)

    %% Bước 5: Nghiệm thu & Bàn giao
    SV->>SV: Supervisor suy luận đánh giá: Đồng thuận nghiệm thu
    SV->>FS: Thăng cấp tệp chính thức: critic.md
    SV->>DB: Cập nhật task (status=COMPLETED)
    SV-->>User: SSE event: final_result [Toàn bộ nội dung writer.md]
    SV-->>User: SSE event: done
    deactivate SV
```

---

### 6.2. Luồng Khôi Phục Tự Động Sau Sự Cố (Crash Recovery Workflow)

Sơ đồ thể hiện tiến trình tự phục hồi và tiếp tục thực thi từ điểm gián đoạn sau khi máy chủ khởi động lại.

```mermaid
sequenceDiagram
    autonumber
    actor Boot as Ứng Dụng Khởi Động (Spring Boot Startup)
    participant Rec as Crash Recovery Service
    participant DB as Relational DB (tbl_tasks table)
    participant FS as Local Storage (tasks/{id})
    participant Orch as Supervisor Orchestrator
    participant Brain as Supervisor Reasoning Engine

    Boot->>Rec: Bắt sự kiện ApplicationReadyEvent
    Rec->>DB: Truy vấn các task dở dang (status IN ['RUNNING', 'RETRYING'])
    
    loop Xử lý từng tác vụ dở dang
        Rec->>FS: Nạp toàn bộ tệp chính thức (*.md) vào RAM Context
        Rec->>DB: Cập nhật chỉ số retry++, ghi nhận nhật ký phục hồi
        Rec->>Orch: Yêu cầu tái tục tác vụ (taskId, currentAgent, context)
        
        alt Sản phẩm chính thức của currentAgent đã tồn tại trên đĩa
            Note over Orch: Tạo kết quả giả định từ tệp đã có
            Orch->>Brain: Đánh giá kết quả để quyết định bước tiếp theo
            Brain-->>Orch: Quyết định: Chuyển tiếp tác tử kế tiếp (PASS)
            Orch->>Orch: Tiếp tục vòng lặp điều phối từ tác tử kế tiếp
        else Chưa có sản phẩm chính thức của currentAgent
            Note over Orch: Tác tử bị gián đoạn giữa chừng khi đang chạy
            Orch->>Orch: Tiếp tục thực thi lại từ chính currentAgent
        end
    end
```

---

## 7. Hồ Sơ Quyết Định Kiến Trúc (Architecture Decision Records - ADRs)

### ADR-007.1: Áp Dụng Mô Hình Giám Sát Tập Trung (Supervisor Hub-and-Spoke Pattern)
* **Bối cảnh**: Hệ thống cần phối hợp 4 tác tử chuyên môn để hoàn thành một bản báo cáo phức tạp. Các mô hình mạng tác tử tự do (Multi-Agent Swarm / P2P) cho phép các tác tử trao đổi ngang hàng dễ dẫn đến việc mất kiểm soát luồng dữ liệu, khó kiểm soát vòng lặp và không đảm bảo tính nhất quán của trạng thái hệ thống.
* **Quyết định**: Sử dụng mô hình Điều phối Giám sát Phân cấp (Supervisor Pattern). Một thực thể Giám sát viên duy nhất nắm quyền kiểm soát trạng thái, chỉ đạo từng tác tử và thẩm định độc lập chất lượng đầu ra.
* **Hệ quả & Đánh đổi**:
  - *Ưu điểm*: Luồng điều phối minh bạch, dễ dàng kiểm soát vòng lặp, dễ lưu vết kiểm toán và đảm bảo an toàn tuyệt đối.
  - *Đánh đổi*: Supervisor trở thành điểm nghẽn logic điều phối, đòi hỏi thiết kế động cơ suy luận (Reasoning Engine) vững chắc và xử lý biệt lập trên luồng ảo.

### ADR-007.2: Chiến Lược Lưu Trữ Kép (Dual Persistence Architecture)
* **Bối cảnh**: Báo cáo chính sách và tài liệu trích dẫn có kích thước rất lớn. Nếu lưu trữ toàn bộ nội dung văn bản này vào các cột dữ liệu trong cơ sở dữ liệu quan hệ sẽ làm phình to dung lượng DB, ảnh hưởng tiêu cực đến hiệu năng truy vấn và cơ chế khóa bản ghi. Ngược lại, nếu chỉ lưu trữ trên hệ thống tệp sẽ rất khó để truy vấn trạng thái điều phối và khôi phục sự cố nhanh chóng.
* **Quyết định**: Phân định ranh giới Lưu trữ Kép:
  1. *Cơ sở dữ liệu quan hệ (PostgreSQL)*: Chỉ lưu trạng thái điều phối siêu nhẹ, mã tác vụ, trạng thái quy trình và tác tử hiện hành.
  2. *Ổ lưu trữ cục bộ (Local File Storage)*: Lưu trữ toàn bộ các tệp văn bản nháp và chính thức theo thư mục tác vụ riêng biệt.
* **Hệ quả & Đánh đổi**: Tối ưu hóa tuyệt đối tốc độ truy vấn trạng thái của DB; bảo toàn 100% tài liệu trung gian; đòi hỏi cơ chế quản lý tệp đồng bộ với trạng thái DB khi thực hiện thăng cấp.

### ADR-007.3: Cơ Chế Khôi Phục Tự Động Hướng Sự Kiện Khởi Động (Event-Driven Crash Recovery)
* **Bối cảnh**: Khách hàng yêu cầu cam kết tỷ lệ phục hồi 100% sau sự cố sập nguồn mà không bắt nhân viên phải gửi lại yêu cầu từ đầu.
* **Quyết định**: Triển khai `Crash Recovery Service` gắn với sự kiện vòng đời sẵn sàng của ứng dụng (`ApplicationReadyEvent`). Khi máy chủ khởi động xong, tiến trình này tự động quét và nạp lại trạng thái dở dang từ DB và đĩa cứng để chạy tiếp.
* **Hệ quả & Đánh đổi**: Hoàn thành cam kết SLA không mất mát dữ liệu; khôi phục hoàn toàn tự động; cần đảm bảo ngữ cảnh thực thi sau khi nạp lại không bị thiếu sót thông tin phụ thuộc.

### ADR-007.4: Cơ Chế Thoái Lui Mềm Dẻo (Graceful Degradation) & Cảnh Báo
* **Bối cảnh**: Trong các nghiệp vụ phân tích chính sách phức tạp, Writer và Critic có thể rơi vào bất đồng quan điểm kéo dài dẫn đến vòng lặp vô hạn. Nếu hủy bỏ toàn bộ tác vụ và báo lỗi thất bại sẽ gây lãng phí toàn bộ tài nguyên nghiên cứu đã thực hiện.
* **Quyết định**: Thiết lập chốt chặn Loop Guard với hạn mức thử lại tối đa. Khi chạm trần, hệ thống chuyển sang trạng thái `COMPLETED_WITH_WARNING`, tự động sinh văn bản cảnh báo ghi nhận các điểm tồn đọng và bàn giao bản thảo tốt nhất hiện có của Writer cho người dùng.
* **Hệ quả & Đánh đổi**: Triệt tiêu nguy cơ treo hệ thống; tối đa hóa giá trị bàn giao cho người dùng; người dùng được thông báo minh bạch về những điểm cần lưu ý thêm trong báo cáo.

### ADR-007.5: Tích Hợp Kênh Chat SSE Đơn Nhất Kèm Nhịp Tim (Heartbeat) Chống Timeout
* **Bối cảnh**: Quy trình phối hợp đa tác tử chạy qua nhiều bước suy luận nặng, thường kéo dài từ 1 đến 3 phút. Nếu sử dụng HTTP REST thông thường sẽ bị lỗi HTTP 504 Gateway Timeout từ reverse proxy hoặc trình duyệt.
* **Quyết định**: Tích hợp trực tiếp vào khung chat qua giao thức Server-Sent Events (SSE). Song song với luồng điều phối, kích hoạt một luồng ảo chuyên trách gửi tín hiệu Heartbeat định kỳ 15 giây/lần.
* **Hệ quả & Đánh đổi**: Tránh được tình trạng timeout mạng; người dùng nắm bắt được tiến độ từng bước theo thời gian thực; không làm phát sinh thêm các cổng API task riêng biệt.

### ADR-007.6: Cơ Chế Tệp Nháp Tự Tăng Phiên Bản & Độc Quyền Thăng Cấp
* **Bối cảnh**: Trong quá trình phản biện và sửa đổi, các tác tử cần viết lại nhiều lần. Nếu các tác tử tự ý ghi đè lên file chính thức hoặc lẫn lộn phiên bản sẽ làm mất dấu vết kiểm toán và gây lỗi khi khôi phục sự cố.
* **Quyết định**: Các tác tử thừa hành chỉ được phép quét tìm phiên bản lớn nhất hiện có trên đĩa để ghi ra tệp nháp mới có số phiên bản tăng dần (`{agent}-tmp-v{n}.md`). Quyền thăng cấp tệp nháp thành tệp chính thức (`{agent}.md`) thuộc về thẩm quyền độc quyền của Tác tử Giám sát.
* **Hệ quả & Đánh đổi**: Bảo toàn trọn vẹn lịch sử phiên bản của từng tác tử phục vụ kiểm toán; ngăn chặn hoàn toàn rủi ro ghi đè dữ liệu sai thời điểm.

---

## 8. Kế Hoạch Xác Thực Kiến Trúc (Architecture Verification Matrix)

Bảng ma trận ánh xạ các yêu cầu chất lượng, cam kết SLA và cơ chế xác thực kiểm chứng trên góc độ kiến trúc hệ thống:

| Mã Kiểm Chứng | Mục Tiêu Xác Thực | Kịch Bản Kích Hoạt | Tiêu Chuẩn Đạt Kỳ Vọng (Architecture Criteria) |
| :--- | :--- | :--- | :--- |
| **VER-ARCH-01** | **Khả Năng Tự Phục Hồi Sau Sập Nguồn (Zero-Loss Recovery)** | Giả lập sập tiến trình đột ngột (`kill -9`) khi Writer đang soạn thảo; khởi động lại ứng dụng. | `CrashRecoveryService` tự động nhận diện tác vụ, nạp lại `planner.md` và `retriever.md` từ đĩa, tiếp tục điều phối thành công mà không chạy lại từ đầu; tỷ lệ phục hồi đạt **100%**. |
| **VER-ARCH-02** | **Chống Treo Hệ Thống & Thoái Lui Mềm Dẻo** | Cấu hình cho Critic liên tục từ chối bản thảo để kích hoạt vòng lặp thử lại vượt quá 5 lần. | Hệ thống ngắt lặp an toàn, không bị treo luồng; chuyển trạng thái sang `COMPLETED_WITH_WARNING`; sinh tệp `WARNING.md` và bàn giao bản thảo `writer.md` tốt nhất. |
| **VER-ARCH-03** | **Chống Timeout Đường Truyền (Anti-Timeout Heartbeat)** | Chạy một quy trình nghiên cứu tài liệu quy chuẩn lớn kéo dài liên tục trên 60 giây. | Luồng ảo Heartbeat gửi tín hiệu định kỳ mỗi 15 giây; kết nối SSE duy trì thông suốt; không xuất hiện lỗi HTTP 504 Gateway Timeout. |
| **VER-ARCH-04** | **Phân Định Ranh Giới Lưu Trữ Kép (Dual Persistence Boundary)** | Kiểm tra nội dung lưu trữ trong Cơ sở dữ liệu PostgreSQL và thư mục `tasks/{taskId}/`. | Bảng `tbl_tasks` trong DB tuyệt đối không chứa văn bản báo cáo; thư mục đĩa lưu trữ đầy đủ các tệp nháp đánh số phiên bản và tệp chính thức đã được thăng cấp. |
| **VER-ARCH-05** | **Độc Quyền Thăng Cấp & Cấm Giao Tiếp P2P** | Kiểm tra luồng gọi phương thức và quyền ghi tệp giữa các Worker Agents. | 100% giao tiếp đi qua Supervisor; Worker Agents chỉ ghi tệp nháp; chỉ Supervisor thực hiện thao tác thăng cấp tệp chính thức. |
| **VER-ARCH-06** | **Tích Hợp Không Phá Vỡ (Non-Breaking Integration)** | Gửi đồng thời yêu cầu tra cứu đơn giản (RAG) và yêu cầu nghiên cứu phức tạp qua cùng khung chat. | Bộ phân loại ý định định tuyến chính xác câu hỏi tra cứu về phân hệ Tuần 5-6 và câu hỏi phức tạp về phân hệ Đa tác tử; không có xung đột mã nguồn. |
| **VER-ARCH-07** | **Bảo Toàn Ngữ Cảnh Bảo Mật (Security Propagation)** | Gửi yêu cầu nghiên cứu với tài khoản thuộc phòng ban bị giới hạn quyền truy cập tài liệu mật. | Virtual Thread kế thừa đầy đủ thông tin phân quyền; Retriever Agent bị chặn không thể đọc các tài liệu ngoài phạm vi cho phép của người dùng ban đầu. |
| **VER-ARCH-08** | **Kháng Lỗi Cú Pháp Dữ Liệu AI (In-RAM JSON Resilience)** | Mô hình LLM trả về kết quả bước chứa lỗi cú pháp markdown fence hoặc cắt cụt ngoặc nhọn. | Đường ống phục hồi xử lý thành công trong RAM < 5ms; chuyển đổi thành công sang DTO mà không gây lỗi dừng tiến trình JVM (Crash Rate = 0%). |

---

## 9. Kết Luận Kiến Trúc (Architecture Summary)

Tài liệu Thiết kế Kiến trúc **Tuần 7 (ADD-007)** xác lập nền tảng kỹ thuật vững chắc cho phân hệ Điều phối Đa Tác tử Giám sát và Bền vững Trạng thái. Bằng việc kết hợp hài hòa giữa:
1. **Mô hình Giám sát Phân cấp (Supervisor Hub-and-Spoke)** bảo đảm sự chuyên môn hóa và thẩm định độc lập;
2. **Chiến lược Lưu trữ Kép (Dual Persistence)** tối ưu hóa giữa tốc độ truy vấn điều phối và tính toàn vẹn tài liệu lớn;
3. **Cơ chế Khôi phục Sau Sự cố (Crash Recovery)** bảo toàn 100% kết quả công việc khi gặp sự cố vật lý;
4. **Cơ chế Chống Treo & Thoái lui Mềm dẻo (Loop Guard & Graceful Degradation)** bảo đảm độ an toàn và ổn định của toàn hệ thống;

Kiến trúc phân hệ đáp ứng trọn vẹn mọi yêu cầu chức năng, cam kết SLA chất lượng và các ràng buộc cốt lõi đã đề ra trong tài liệu PRD, đồng thời sẵn sàng làm căn cứ vững chắc cho giai đoạn Thiết kế Chi tiết và Triển khai Mã nguồn.
