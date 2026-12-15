# TÀI LIỆU YÊU CẦU SẢN PHẨM (PRD)
**Tuần 7: Mạng Lưới Đa Tác Tử Phối Hợp & Bền Vững Trạng Thái (Multi-Agent Persistence & Orchestration)**

---

## 1. Quản Lý Tài Liệu (Document Control)

### 1.1. Thông Tin Tài Liệu
| Trường thông tin | Giá trị |
| :--- | :--- |
| **Tiêu đề Tài liệu** | Tài liệu Yêu cầu Sản phẩm - Phân Hệ Điều Phối Đa Tác Tử & Bền Vững Trạng Thái (PRD-007) |
| **Dự án** | Nền tảng Doanh nghiệp VCC (VCC Enterprise AI Platform - VCC-EAP) |
| **Phân hệ** | Điều phối Đa Tác tử Giám sát & Khôi phục Sau Sự cố (Multi-Agent Supervisor & Crash Recovery) |
| **Phiên bản** | **2.0 (Official Baseline)** |
| **Trạng thái** | **ĐÃ PHÊ DUYỆT (APPROVED)** |
| **Tác giả** | Senior Product Analyst / Product Owner |
| **Ngày phát hành** | 2026-09-24 |
| **Tiêu chuẩn Áp dụng** | **IEEE Std 830-1998** & **ISO/IEC/IEEE 29148:2018** (Kỹ thuật Yêu cầu Phần mềm); Chuẩn hóa Bối cảnh theo **C4 Model (C1 - System Context)**. |

### 1.2. Lịch Sử Thay Đổi (Revision History)
| Phiên bản | Ngày | Tác giả | Mô tả Thay đổi |
| :--- | :--- | :--- | :--- |
| 1.0 | 2026-09-20 | Senior Product Analyst | Dự thảo sơ bộ yêu cầu quy trình phối hợp đa tác tử cho báo cáo chuyên sâu. |
| 1.1 | 2026-09-22 | Senior Product Analyst | Bổ sung cam kết SLA tự động phục hồi sau sự cố sập nguồn và kiểm soát vòng lặp. |
| **2.0** | **2026-09-24** | **Product Owner / Lead Architect** | Chuẩn hóa tài liệu theo chuẩn IEEE 830 & C4 Context; loại bỏ các chi tiết mang tính cài đặt kỹ thuật; chốt tiêu chí nghiệm thu và quy tắc bền vững trạng thái cho môi trường đơn máy chủ. |

---

## 2. Giới Thiệu & Mục Tiêu Sản Phẩm (Introduction & Objectives)

### 2.1. Bối Cảnh Nghiệp Vụ
Trong hoạt động quản trị doanh nghiệp tại VCC, cán bộ nhân viên thường xuyên phải thực hiện các nhiệm vụ nghiên cứu chuyên sâu, tổng hợp thông tin pháp lý và soạn thảo các báo cáo phân tích chính sách phức tạp. Các báo cáo này đòi hỏi sự chính xác tuyệt đối, bám sát các quy chế nội bộ, có căn cứ trích dẫn rõ ràng và tuyệt đối không được có thông tin tự bịa đặt (hallucination).

Quy trình soạn thảo thủ công hoặc sử dụng các mô hình ngôn ngữ đơn lẻ (Single-Agent RAG) thường bộc lộ hai điểm nghẽn nghiêm trọng:
1. **Thiếu tính chuyên môn hóa và kiểm định độc lập**: Một mô hình đơn lẻ vừa phải tìm kiếm tài liệu, vừa tổng hợp, vừa viết bài sẽ dễ bỏ sót thông tin, mất cấu trúc logic hoặc sinh ra các luận điểm không có căn cứ.
2. **Nguy cơ gián đoạn đối với tác vụ dài hơi**: Một chuỗi nghiên cứu và soạn thảo chính sách thường kéo dài nhiều phút. Nếu hạ tầng máy chủ gặp sự cố (mất điện, sập nguồn, khởi động lại dịch vụ) giữa chừng, toàn bộ tiến trình trước đó bị mất trắng, buộc nhân viên phải chờ đợi xử lý lại từ đầu, gây lãng phí tài nguyên và suy giảm hiệu suất công việc.

### 2.2. Mục Đích Sản Phẩm
Phân hệ **Mạng Lưới Đa Tác Tử Phối Hợp & Bền Vững Trạng Thái** ra đời nhằm cung cấp giải pháp tự động hóa toàn diện quy trình nghiên cứu và lập báo cáo chính sách thông qua cơ chế phân công chuyên biệt cho 4 vai trò tác tử chuyên trách dưới sự chỉ đạo của Tác tử Giám sát (Supervisor), kết hợp cùng cơ chế lưu trữ bền vững trạng thái giúp hệ thống có khả năng tự phục hồi 100% từ điểm gián đoạn.

### 2.3. Mục Tiêu Nghiệp Vụ (Business Goals)
* **Nâng cao chất lượng báo cáo**: Tự động hóa việc phân chia công việc cho các bộ phận chuyên môn: Lập đề cương $\rightarrow$ Tra cứu chứng cứ $\rightarrow$ Soạn thảo chi tiết $\rightarrow$ Thẩm định & phản biện độc lập.
* **Bảo toàn công việc (Zero-Loss Recovery)**: Đảm bảo không mất mát kết quả trung gian khi hệ thống xảy ra sự cố đột ngột; tự động phục hồi và tiếp tục thực hiện tác vụ ngay khi máy chủ hoạt động trở lại.
* **Trải nghiệm người dùng xuyên suốt**: Tương tác trực diện ngay trên giao diện chat hiện hữu, nhận thông báo tiến độ từng bước theo thời gian thực và không gặp tình trạng treo kết nối (HTTP Timeout).

### 2.4. Phạm Vi Sản Phẩm (Product Scope)

#### A. Thuộc Phạm Vi (In-Scope)
1. **Phân loại ý định thông minh**: Tự động nhận diện các yêu cầu nghiên cứu, báo cáo phức tạp để kích hoạt mạng lưới đa tác tử chuyên sâu, phân biệt với các câu hỏi tra cứu đơn giản (RAG thông thường).
2. **Quy trình phối hợp 4 vai trò tác tử có giám sát**:
   - **Lập kế hoạch (Planner)**: Xây dựng cấu trúc đề cương nghiên cứu logic và toàn diện.
   - **Thu thập tài liệu (Retriever)**: Khai thác chứng cứ, trích dẫn văn bản và quy định từ cơ sở tri thức doanh nghiệp.
   - **Soạn thảo (Writer)**: Chắp bút nội dung bài phân tích hoàn chỉnh dựa trên đề cương và tài liệu thu thập.
   - **Phản biện độc lập (Critic)**: Soát lỗi, kiểm tra tính xác thực của số liệu, phát hiện thông tin tự suy diễn và đưa ra quyết định thông qua hoặc yêu cầu hoàn thiện lại.
   - **Tác tử Giám sát (Supervisor)**: Điều phối trung tâm, thẩm định chất lượng đầu ra của từng bước, ra quyết định phân công tiếp theo.
3. **Bền vững trạng thái & Khôi phục tự động sau sự cố**:
   - Lưu trữ tức thời trạng thái điều phối và các sản phẩm trung gian (artifacts) ngay khi mỗi tác tử hoàn thành nhiệm vụ.
   - Khi hệ thống khởi động lại sau sự cố, tự động phát hiện các tác vụ đang dở dang và tiếp tục thực thi từ đúng bước bị ngắt.
4. **Cơ chế chống treo hệ thống & Thoái lui an toàn**:
   - Đặt ngưỡng giới hạn vòng lặp phản biện/sửa đổi nhằm ngăn ngừa bế tắc vô hạn.
   - Tự động thoái lui mềm dẻo (bàn giao báo cáo tốt nhất kèm bản cảnh báo lưu ý) khi chạm ngưỡng giới hạn.
5. **Truyền phát tiến trình thời gian thực**: Cung cấp kênh truyền phát liên tục tiến trình xử lý, thông điệp trạng thái và nhịp tim giữ kết nối về giao diện chat.
6. **Kiểm toán và truy vết minh bạch (Audit Trail)**: Lưu giữ đầy đủ lịch sử suy luận, quyết định phê duyệt và các phiên bản tài liệu trung gian của từng tác tử.

#### B. Nằm Ngoài Phạm Vi (Out-of-Scope)
* Không xây dựng giao diện người dùng mới độc lập; tận dụng hoàn toàn khung chat hiện hành của hệ thống VCC-EAP.
* Không hỗ trợ tương tác ngang hàng tự do (Peer-to-Peer) giữa các tác tử mà không qua Giám sát viên.
* Không can thiệp sửa đổi các quy trình tìm kiếm đơn lẻ (RAG) hoặc gọi công cụ đã hoàn thiện ở các giai đoạn trước.

---

## 3. Chân Dung Người Dùng & Bối Cảnh Nghiệp Vụ (User Personas & Context)

### 3.1. Chân Dung Người Dùng (User Personas)
| Chân dung | Vai trò nghiệp vụ | Nhu cầu & Kỳ vọng chính |
| :--- | :--- | :--- |
| **Chuyên viên Phân tích / Cán bộ Nghiệp vụ** (`ROLE_EMPLOYEE`) | Soạn thảo tờ trình, đề án, báo cáo đánh giá chính sách | • Ra lệnh nhanh bằng ngôn ngữ tự nhiên.<br/>• Báo cáo chất lượng cao, có cơ sở dữ liệu xác thực, không có thông tin bịa đặt.<br/>• Không phải ngồi chờ lại từ đầu nếu đường truyền hoặc máy chủ bị gián đoạn. |
| **Lãnh đạo Phòng ban / Quản lý** (`ROLE_DEPT_MANAGER`) | Phê duyệt và sử dụng báo cáo chính sách | • Xem xét các báo cáo có độ tin cậy cao, đã qua khâu thẩm định độc lập.<br/>• Nắm bắt được các điểm cảnh báo (nếu có) khi báo cáo chưa đạt độ hoàn hảo tuyệt đối. |
| **Quản trị viên Hệ thống** (`ROLE_SYSTEM_ADMIN`) | Vận hành hạ tầng và theo dõi độ ổn định | • Hệ thống không bị treo hoặc cạn kiệt tài nguyên khi chạy các tác vụ nặng.<br/>• Tự động khôi phục tác vụ sau sự cố bảo trì/sập nguồn mà không cần can thiệp thủ công. |

### 3.2. Sơ Đồ Bối Cảnh Hệ Thống (C4 Model — Level 1: System Context Diagram)

Theo mô hình C4, tài liệu PRD xác định ranh giới hệ thống ở **Mức 1 (System Context)** nhằm minh định mối quan hệ giữa người dùng, hệ thống VCC-EAP (bao gồm Phân hệ Đa tác tử) và các hệ thống bên ngoài:

```mermaid
graph TD
    User["Cán bộ / Chuyên viên Doanh nghiệp<br/>[Person: Nhân viên, Quản lý]"]
    
    subgraph Enterprise_Boundary ["Ranh Giới Doanh Nghiệp VCC"]
        EAP["HỆ THỐNG VCC-EAP<br/>[Software System]<br/>Nền tảng Quản trị Tri thức & AI"]
        KnowledgeBase["Cơ Sở Tri Thức & Dữ Liệu Nội Bộ<br/>[External System: Documents, SQL, Vectors]"]
    end
    
    AIEngine["Dịch Vụ Mô Hình Ngôn Ngữ (LLM Service)<br/>[External System: Cloud/Enterprise AI]"]

    User -->|"1. Gửi yêu cầu soạn báo cáo chính sách & nhận tiến trình/kết quả qua Chat"| EAP
    EAP -->|"2. Truy vấn văn bản, quy chế nội bộ & dữ liệu lịch sử"| KnowledgeBase
    EAP -->|"3. Gửi prompt suy luận cho các vai trò tác tử (Planner, Retriever, Writer, Critic, Supervisor)"| AIEngine
    AIEngine -->|"4. Phản hồi nội dung phân tích, trích dẫn, bản thảo & kết quả thẩm định"| EAP

    style User fill:#E1F5FE,stroke:#0288D1,stroke-width:2px,color:#01579B
    style EAP fill:#E8F5E9,stroke:#2E7D32,stroke-width:3px,color:#1B5E20
    style KnowledgeBase fill:#FFF8E1,stroke:#FFA000,stroke-width:2px,color:#E65100
    style AIEngine fill:#F3E5F5,stroke:#7B1FA2,stroke-width:2px,color:#4A148C
    style Enterprise_Boundary fill:#FAFAFA,stroke:#9E9E9E,stroke-dasharray: 5 5
```

> **Ghi chú về phân định phạm vi tài liệu**: 
> Sơ đồ Mức 1 (System Context) trên đây đặc tả ranh giới nghiệp vụ của sản phẩm. Các mức chi tiết hơn theo mô hình C4 (Mức 2 - Container và Mức 3 - Component) mô tả cấu trúc phần mềm bên trong, cơ chế luồng ảo (Virtual Threads), cấu trúc bảng dữ liệu chi tiết thuộc phạm vi của **Tài liệu Thiết kế Kiến trúc (Architecture Design)** và không nằm trong PRD này.

---

## 4. Yêu Cầu Chức Năng (Functional Requirements)

### FR-7.1: Phân Loại Ý Định Yêu Cầu Chuyên Sâu (Intent Classification)
* **FR-7.1.1**: Hệ thống phải tự động phân tích ngữ nghĩa câu lệnh của người dùng từ khung chat để phân loại thành:
  - **Yêu cầu tra cứu/hành động đơn lẻ (Standard)**: Điều hướng sang luồng RAG hoặc công cụ đơn lẻ (tuân thủ nguyên tắc các giai đoạn trước).
  - **Yêu cầu nghiên cứu và báo cáo phức tạp (Deep Research)**: Tự động khởi tạo phiên làm việc của Phân hệ Đa tác tử Giám sát.
* **FR-7.1.2**: Quá trình phân loại phải dựa trên suy luận ngữ cảnh thông minh, tuyệt đối không phụ thuộc vào việc so khớp từ khóa cứng (hardcoded keywords).

### FR-7.2: Phối Hợp Đa Tác Tử Theo Mô Hình Giám Sát Tập Trung (Supervised Multi-Agent Workflow)
* **FR-7.2.1**: Hệ thống phải tổ chức thực thi công việc theo mô hình Trung tâm Giám sát (Hub-and-Spoke), trong đó Tác tử Giám sát (Supervisor) nắm quyền kiểm soát toàn bộ luồng trao đổi và đánh giá chất lượng.
* **FR-7.2.2**: Nghiêm cấm mọi hình thức giao tiếp ngang hàng trực tiếp (Peer-to-Peer) giữa các tác tử thừa hành. Mọi dữ liệu bàn giao từ tác tử này sang tác tử khác phải được tổng hợp, kiểm duyệt và chuyển tiếp qua Giám sát viên.
* **FR-7.2.3**: Trách nhiệm chuyên môn của các tác tử được xác định rõ ràng:
  - **Tác tử Lập kế hoạch (Planner)**: Tiếp nhận yêu cầu người dùng, phân tích phạm vi vấn đề và xây dựng bản đề cương chi tiết bao gồm các mục tiêu nghiên cứu và cấu trúc báo cáo đề xuất.
  - **Tác tử Thu thập (Retriever)**: Dựa trên đề cương đã duyệt, thực hiện tra cứu các tài liệu, quy định, thông tư nội bộ và trích xuất các căn cứ, số liệu xác thực.
  - **Tác tử Soạn thảo (Writer)**: Tiếp nhận đề cương và nguồn dữ liệu trích dẫn để viết nên bản báo cáo chính sách mạch lạc, chuyên nghiệp, bảo đảm đầy đủ các phần theo kế hoạch.
  - **Tác tử Phản biện (Critic)**: Thẩm định độc lập bản thảo của Writer đối chiếu với dữ liệu thu thập của Retriever và yêu cầu gốc của người dùng.
* **FR-7.2.4**: Tác tử Giám sát đóng vai trò thẩm định tối cao:
  - Sau mỗi bước của Worker Agent, Supervisor thực hiện suy luận độc lập để đánh giá chất lượng sản phẩm trung gian có đạt yêu cầu chuyển tiếp sang bước tiếp theo hay không.
  - Khi Critic đánh giá đạt chuẩn và Supervisor đồng thuận, sản phẩm của Writer được chính thức nghiệm thu làm kết quả cuối cùng giao nộp cho người dùng.

### FR-7.3: Cơ Chế Thẩm Định Độc Lập & Phòng Chống Bịa Đặt (Anti-Hallucination Gate)
* **FR-7.3.1**: Tác tử Phản biện (Critic) phải hoạt động hoàn toàn độc lập, có thẩm quyền đưa ra phán quyết:
  - **Chấp thuận (APPROVED)**: Nội dung chính xác, đủ căn cứ, không có chi tiết mâu thuẫn hoặc tự bịa.
  - **Yêu cầu chỉnh sửa (REVISE)**: Chỉ rõ các luận điểm thiếu căn cứ, các số liệu mâu thuẫn hoặc các nội dung suy diễn vô căn cứ cần Writer viết lại hoặc Retriever bổ sung tài liệu.
* **FR-7.3.2**: Worker Agent tuyệt đối không có quyền tự quyết định bỏ qua bước kiểm tra thẩm định (No Fast-Path).

### FR-7.4: Bền Vững Trạng Thái & Tự Phục Hồi Sau Sự Cố (Persistence & Zero-Loss Crash Recovery)
* **FR-7.4.1 (Ghi vết tức thời)**: Ngay khi bắt đầu một tác vụ và sau mỗi bước chuyển tiếp thành công của từng tác tử, hệ thống phải lưu vết bền vững:
  - Thông tin định danh tác vụ, trạng thái hiện tại, và tác tử đang phụ trách vào cơ sở dữ liệu.
  - Nội dung sản phẩm văn bản trung gian (đề cương, dữ liệu tra cứu, bản thảo, báo cáo phản biện) vào không gian lưu trữ tài liệu bền vững.
* **FR-7.4.2 (Phục hồi tự động khi khởi động lại)**: Khi hệ thống được khởi động lại sau sự cố mất điện đột ngột hoặc dừng dịch vụ bất thường:
  - Hệ thống phải tự động quét và nhận diện toàn bộ các tác vụ chưa hoàn thành (trạng thái đang chạy hoặc đang chờ xử lý).
  - Tự động nạp lại các sản phẩm trung gian đã được xác nhận trước đó vào phiên làm việc.
  - Tiếp tục thực thi quy trình từ đúng bước bị gián đoạn mà không yêu cầu người dùng phải thao tác lại và không bắt đầu lại từ bước đầu tiên.

### FR-7.5: Kiểm Soát Vòng Lặp & Thoái Lui Mềm Dẻo (Loop Guard & Graceful Degradation)
* **FR-7.5.1 (Giới hạn vòng lặp)**: Hệ thống phải thiết lập trần giới hạn số lần sửa đổi/thử lại tối đa (cả mức toàn cục cho toàn bộ tác vụ và mức cục bộ cho từng tác tử) để triệt tiêu hoàn toàn nguy cơ vòng lặp vô hạn giữa Writer và Critic.
* **FR-7.5.2 (Thoái lui mềm dẻo)**: Khi chuỗi sửa đổi chạm ngưỡng giới hạn tối đa mà Critic vẫn chưa hoàn toàn đồng thuận:
  - Hệ thống không được đánh dấu thất bại làm mất dữ liệu của người dùng.
  - Hệ thống tự động chuyển sang trạng thái **Hoàn thành có kèm cảnh báo (Completed with Warning)**, tổng hợp bản báo cáo tốt nhất hiện có của Writer kèm theo một văn bản giải trình cảnh báo chi tiết các điểm phản biện chưa được giải quyết trọn vẹn để người dùng nắm rõ.
  - Trạng thái Thất bại (Failed) chỉ được sử dụng trong trường hợp lỗi hạ tầng vật lý nghiêm trọng không thể khắc phục.

### FR-7.6: Truyền Phát Tiến Trình Thời Gian Thực & Duy Trì Kết Nối (Real-Time SSE & Heartbeat)
* **FR-7.6.1**: Toàn bộ quá trình làm việc của mạng lưới đa tác tử phải được truyền phát trực tiếp tới khung chat của người dùng thông qua kết nối truyền phát sự kiện thời gian thực (Server-Sent Events - SSE).
* **FR-7.6.2**: Các sự kiện truyền phát phải bao gồm:
  - Thông báo thay đổi trạng thái tác tử đang làm việc (ví dụ: *"Đang lập đề cương"*, *"Đang tra cứu dữ liệu"*, *"Đang thẩm định phản biện"*).
  - Tín hiệu duy trì kết nối định kỳ (Heartbeat) được gửi liên tục trong suốt thời gian các tác tử xử lý tác vụ nặng, nhằm ngăn chặn triệt để tình trạng thiết bị mạng hoặc trình duyệt ngắt kết nối do quá thời gian chờ (Timeout).
  - Kết quả báo cáo chính thức hoàn chỉnh khi hoàn tất quy trình.

### FR-7.7: Quản Lý Phiên Bản Sản Phẩm Trung Gian & Truy Vết Kiểm Toán (Artifact Versioning & Audit Trail)
* **FR-7.7.1**: Các sản phẩm văn bản do từng tác tử tạo ra trong từng vòng lặp phải được lưu trữ dưới các phiên bản riêng biệt tăng dần, không được ghi đè làm mất lịch sử các lần chỉnh sửa trước.
* **FR-7.7.2**: Chỉ Tác tử Giám sát mới có thẩm quyền phê duyệt và thăng cấp một bản nháp trung gian thành tài liệu chính thức của quy trình.
* **FR-7.7.3**: Hệ thống phải bảo toàn đầy đủ lịch sử đánh giá của Supervisor và Critic phục vụ công tác kiểm toán chất lượng và giải trình chuyên môn.

---

## 5. Yêu Cầu Phi Chức Năng & Cam Kết Mức Độ Dịch Vụ (NFRs & SLAs)

| Mã Yêu Cầu | Tiêu Chí Chất Lượng | Cam Kết Vận Hành Bắt Buộc (SLA) | Cơ Chế Đo Lường & Đảm Bảo |
| :--- | :--- | :--- | :--- |
| **NFR-7.1** | **Khả Năng Khôi Phục Sau Sự Cố (Reliability / Recovery)** | Tỷ lệ tự động phục hồi thành công sau sập nguồn = **100%**. Không làm mất dữ liệu trung gian đã được phê duyệt. | Kiểm tra cơ chế tự khởi động khi khởi chạy hệ thống, nạp lại trạng thái từ cơ sở dữ liệu và nạp văn bản trung gian từ ổ lưu trữ. |
| **NFR-7.2** | **Tránh Treo Hệ Thống & Kiểm Soát Vòng Lặp (Safety / Loop Guard)** | Tỷ lệ rơi vào vòng lặp vô hạn = **0%**.<br/>Tối đa **5 lượt sửa đổi toàn cục** và **2 lượt thử lại cho từng tác tử**. | Cơ chế đếm bước thử lại tập trung tại Tác tử Giám sát; tự động kích hoạt chế độ thoái lui mềm dẻo khi chạm trần. |
| **NFR-7.3** | **Độ Sẵn Sàng Kết Nối (Connection Availability)** | Tỷ lệ ngắt kết nối do Timeout (HTTP 504 Gateway Timeout) = **0%**. | Kênh truyền Server-Sent Events (SSE) mở liên tục; cơ chế gửi nhịp tim giữ kết nối (Heartbeat) định kỳ tối đa mỗi 15 giây. |
| **NFR-7.4** | **Thời Gian Chờ Từng Bước (Step Timeout)** | Thời gian phản hồi của mỗi tác tử đơn lẻ không vượt quá **60 giây/bước**. | Ngắt an toàn và chuyển sang quy trình xử lý lỗi/thử lại nếu một tác tử đơn lẻ bị quá hạn thời gian xử lý. |
| **NFR-7.5** | **Bảo Toàn Danh Tính & Ngữ Cảnh Bảo Mật (Security & Context)** | **100%** tác vụ chạy ngầm kế thừa chính xác danh tính và thẩm quyền (RBAC) của người dùng ban đầu. | Cơ chế truyền lan ngữ cảnh bảo mật từ phiên đăng nhập của người dùng sang tác vụ xử lý đa tác tử; cấm nhận diện người thao tác qua nội dung chat. |
| **NFR-7.6** | **Tính Kháng Lỗi Dữ Liệu AI (Data Resilience)** | Tỷ lệ gián đoạn hệ thống do lỗi cú pháp cấu trúc từ LLM = **0%**. | Áp dụng đường ống lọc và tự cân bằng cú pháp dữ liệu trong bộ nhớ trước khi xử lý nghiệp vụ. |

---

## 6. Quy Tắc Nghiệp Vụ (Business Rules)

* **BR-7.1 (Bình Đẳng Thẩm Quyền)**: Các tác tử thừa hành (Worker Agents) chỉ được phép khai thác thông tin và thực thi các thao tác trong phạm vi quyền hạn của người dùng đã đăng nhập yêu cầu. AI không có đặc quyền vượt quyền người dùng.
* **BR-7.2 (Nguyên Tắc Giám Sát Tối Cao)**: Không có bất kỳ tác tử nào được tự ý tuyên bố hoàn thành quy trình hoặc tự ý bàn giao trực tiếp cho người dùng. Mọi kết quả nghiệm thu cuối cùng bắt buộc phải có sự phê duyệt đồng thuận của Tác tử Giám sát.
* **BR-7.3 (Nguyên Tắc Bàn Giao Tốt Nhất - Best-Effort Delivery)**: Khi quy trình gặp khó khăn trong việc đạt tới sự đồng thuận tuyệt đối giữa Writer và Critic nhưng đã sử dụng hết hạn mức thử lại, hệ thống ưu tiên giá trị sử dụng cho người dùng bằng cách bàn giao tài liệu tốt nhất hiện có kèm chú thích rõ ràng, thay vì hủy bỏ toàn bộ công việc.
* **BR-7.4 (Nguyên Tắc Bất Biến Lịch Sử Kiểm Toán)**: Các tệp nháp trung gian của từng phiên bản không bao giờ bị xóa bỏ hoặc ghi đè trong suốt vòng đời của tác vụ để đảm bảo khả năng tra cứu nguồn gốc và phục vụ việc khôi phục chính xác sau sự cố.

---

## 7. Kịch Bản Nghiệm Thu Đại Diện (User Acceptance Scenarios)

### TC-7.1: Tạo Báo Cáo Phân Tích Chính Sách Hoàn Chỉnh (Happy Path)
* **GIVEN**: Chuyên viên nghiệp vụ đã đăng nhập vào hệ thống với tài khoản hợp lệ.
* **WHEN**: Chuyên viên gửi yêu cầu trong khung chat: *"Hãy nghiên cứu và lập báo cáo chi tiết về quy chế đào tạo nhân sự mới năm 2026, đối chiếu với các quy định cũ và nêu rõ các điểm thay đổi quan trọng kèm trích dẫn."*
* **THEN**:
  1. Hệ thống tự động phân loại đây là yêu cầu nghiên cứu chuyên sâu và khởi tạo luồng đa tác tử.
  2. Giao diện chat nhận được luồng sự kiện thời gian thực hiển thị tiến trình: Planner lập đề cương $\rightarrow$ Retriever tra cứu quy chế $\rightarrow$ Writer soạn thảo báo cáo $\rightarrow$ Critic thẩm định tính chính xác.
  3. Critic đánh giá nội dung chính xác, đủ trích dẫn và Supervisor phê duyệt nghiệm thu.
  4. Người dùng nhận được bản báo cáo hoàn chỉnh có cấu trúc rõ ràng, trích dẫn đầy đủ và không bị gián đoạn kết nối.

### TC-7.2: Tự Động Phục Hồi Trạng Thái Sau Sự Cố Sập Nguồn (Crash Recovery)
* **GIVEN**: Một tác vụ phân tích chính sách đang được thực hiện và đã hoàn thành xong bước Planner (đã có đề cương) và Retriever (đã thu thập tài liệu). Tác tử Writer đang soạn thảo bản thảo.
* **WHEN**: Máy chủ gặp sự cố sập nguồn đột ngột hoặc tiến trình ứng dụng bị dừng khẩn cấp; sau đó hạ tầng máy chủ được bật lại.
* **THEN**:
  1. Khi ứng dụng khởi động lại, dịch vụ phục hồi tự động nhận diện tác vụ chưa hoàn thành.
  2. Hệ thống khôi phục toàn bộ ngữ cảnh, đề cương và dữ liệu tra cứu đã lưu trữ từ trước sự cố.
  3. Hệ thống tiếp tục điều phối tác tử thực hiện từ đúng bước bị gián đoạn (tiếp tục Writer/Critic), không chạy lại bước Planner và Retriever.
  4. Quy trình đi tới kết quả hoàn tất với tỷ lệ khôi phục thành công đạt 100%.

### TC-7.3: Phản Biện Phát Hiện Sai Sót & Yêu Cầu Chỉnh Sửa Có Kiểm Soát
* **GIVEN**: Writer hoàn thành bản thảo đầu tiên nhưng có chứa nhận định không khớp với dữ liệu quy định do Retriever cung cấp.
* **WHEN**: Bản thảo được chuyển tới Tác tử Phản biện (Critic).
* **THEN**:
  1. Critic phát hiện điểm không chính xác, từ chối nghiệm thu và đưa ra phản hồi chỉ rõ phần sai lệch.
  2. Supervisor tiếp nhận phản hồi, tăng chỉ số thử lại và điều phối Writer soạn thảo lại bản thảo phiên bản tiếp theo để khắc phục lỗi.
  3. Writer hoàn thiện bản thảo mới; Critic thẩm định lại đạt chuẩn và Supervisor phê duyệt hoàn thành.

### TC-7.4: Kiểm Soát Chạm Trần Giới Hạn Thử Lại & Thoái Lui Mềm Dẻo (Graceful Degradation)
* **GIVEN**: Bản thảo báo cáo trải qua nhiều lần chỉnh sửa nhưng vẫn còn điểm tranh luận mà Critic chưa đánh giá đạt tuyệt đối.
* **WHEN**: Số lần thử lại đạt ngưỡng giới hạn tối đa cho phép (ví dụ: đạt trần toàn cục 5 lần).
* **THEN**:
  1. Bộ kiểm soát vòng lặp ngắt chuỗi chỉnh sửa để tránh treo hệ thống.
  2. Hệ thống tự động chuyển trạng thái sang `Hoàn thành có cảnh báo`.
  3. Hệ thống tự động tạo một phần cảnh báo nêu rõ các điểm chưa đồng thuận và bàn giao bản thảo hoàn thiện nhất của Writer về cho người dùng.
  4. Người dùng nhận được báo cáo kèm cảnh báo minh bạch, không gặp lỗi hệ thống.

### TC-7.5: Duy Trì Nhịp Tim Không Gián Đoạn Kết Nối (Heartbeat Stability)
* **GIVEN**: Tác tử Retriever hoặc Writer đang xử lý một lượng tài liệu quy chuẩn rất lớn, thời gian thực thi kéo dài trên 45 giây.
* **WHEN**: Người dùng đang mở khung chat theo dõi tiến trình.
* **THEN**:
  1. Hệ thống liên tục gửi các tín hiệu nhịp tim (Heartbeat) định kỳ về trình duyệt mỗi 15 giây.
  2. Kết nối mạng được giữ mở liên tục, trình duyệt và thiết bị cân bằng tải không sinh lỗi ngắt kết nối (HTTP 504 Gateway Timeout).
  3. Ngay khi có kết quả, dữ liệu được truyền phát tức thời về giao diện người dùng.

---

## 8. Chú Giải Thuật Ngữ & Tài Liệu Tham Chiếu (Glossary & References)

### 8.1. Chú Giải Thuật Ngữ
* **Multi-Agent System (Hệ Đa Tác Tử)**: Kiến trúc phần mềm trong đó nhiều thực thể AI tự chủ với các vai trò chuyên biệt phối hợp cùng nhau để giải quyết một mục tiêu chung phức tạp.
* **Supervisor Pattern (Mô hình Giám sát Trung tâm)**: Mô hình điều phối dạng hình sao (Hub-and-Spoke), trong đó một tác tử đầu não giữ vai trò chỉ huy, phân bổ công việc và đánh giá chất lượng sản phẩm của các tác tử cấp dưới.
* **Persistence (Tính Bền Vững)**: Khả năng ghi nhận và bảo toàn trạng thái vận hành cùng các tài liệu trung gian xuống các thiết bị lưu trữ phi biến động (cơ sở dữ liệu và hệ thống tệp).
* **Crash Recovery (Khôi Phục Sau Sự Cố)**: Cơ chế phần mềm tự phát hiện trạng thái dở dang của tác vụ sau khi hệ thống khởi động lại và tái thiết lập luồng xử lý từ điểm ngắt quãng gần nhất mà không làm thất thoát dữ liệu.
* **Server-Sent Events (SSE)**: Giao thức truyền thông một chiều cho phép máy chủ chủ động đẩy các sự kiện dữ liệu thời gian thực tới trình duyệt qua kết nối HTTP chuẩn.
* **Graceful Degradation (Thoái Lui Mềm Dẻo)**: Nguyên lý thiết kế cho phép hệ thống duy trì việc cung cấp giá trị sử dụng tối đa có thể cho người dùng khi gặp điều kiện biên bất lợi hoặc chạm giới hạn tài nguyên, thay vì dừng đột ngột hoặc báo lỗi hoàn toàn.

### 8.2. Tài Liệu Tham Chiếu
* **IEEE Std 830-1998**: *IEEE Recommended Practice for Software Requirements Specifications*.
* **ISO/IEC/IEEE 29148:2018**: *Systems and software engineering — Life cycle processes — Requirements engineering*.
* **C4 Model for Visualizing Software Architecture**: *Context, Containers, Components, and Code* (Simon Brown).
* **VCC-EAP Core Architecture Documents**:
  - `eap/docs/week5/PRD.md`: *Đặc tả Yêu cầu Bảo mật Tìm kiếm & Trích dẫn Nguồn*.
  - `eap/docs/week6/PRD.md`: *Đặc tả Yêu cầu Trợ lý AI Tự Thực Thi Tác Vụ Nghiệp Vụ*.
