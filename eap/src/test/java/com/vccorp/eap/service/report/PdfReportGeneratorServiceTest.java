package com.vccorp.eap.service.report;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PdfReportGeneratorServiceTest {

    private PdfReportGeneratorService pdfReportGeneratorService;
    private Path tempOutputDir;

    @BeforeEach
    void setUp() throws IOException {
        pdfReportGeneratorService = new PdfReportGeneratorService();
        tempOutputDir = Files.createTempDirectory("eap-pdf-test-");
    }

    @AfterEach
    void tearDown() throws IOException {
        if (tempOutputDir != null && Files.exists(tempOutputDir)) {
            try (var stream = Files.walk(tempOutputDir)) {
                stream.sorted((a, b) -> b.compareTo(a))
                        .forEach(p -> {
                            try {
                                Files.deleteIfExists(p);
                            } catch (IOException ignored) {
                            }
                        });
            }
        }
    }

    @Test
    @DisplayName("Biên dịch báo cáo Markdown tiếng Việt sang PDF A4 chuẩn xác")
    void testGeneratePdfReport_VietnameseContent_Success() throws IOException {
        String taskId = "task-test-pdf-01";
        String title = "Báo Cáo Nghiên Cứu Chiến Lược Ninh Bình";
        String markdown = """
                # BÁO CÁO PHÂN TÍCH VÀ ĐÁNH GIÁ CHIẾN LƯỢC NINH BÌNH
                
                ## Tóm Lược Điều Hành
                Ninh Bình sở hữu tiềm năng di sản thiên nhiên và văn hóa đặc sắc, tiêu biểu là Quần thể di sản thế giới Tràng An.
                
                ---
                
                ## 1. Vị Thế Địa Lý & Điều Kiện Tự Nhiên
                - Diện tích tự nhiên khoảng 1.400 km².
                - Địa hình 3 vùng rõ rệt: đồi núi bán sơn địa, đồng bằng trung tâm và ven biển bồi tụ.
                - Hệ thống sông ngòi phong phú: sông Đáy, sông Hoàng Long, sông Bôi, sông Vân Sàng.
                
                ## 2. Định Hướng Phát Triển Bền Vững
                1. Chuyển dịch cơ cấu từ kinh tế nâu sang kinh tế xanh và tuần hoàn.
                2. Khai thác các mùa du lịch đặc trưng (tháng 5-6 mùa lúa chín, mùa hoa sen, hoa súng).
                3. Xây dựng thương hiệu Đô thị di sản thiên niên kỷ trực thuộc Trung ương.
                """;

        Path targetPdf = tempOutputDir.resolve("writer.pdf");
        Path generatedPath = pdfReportGeneratorService.generatePdfReport(taskId, title, markdown, targetPdf);

        assertNotNull(generatedPath);
        assertTrue(Files.exists(generatedPath));
        assertTrue(Files.size(generatedPath) > 1000, "File PDF phải có kích thước lớn hơn 1KB");

        // Đọc lại file PDF bằng PDFBox để đảm bảo tài liệu hợp lệ
        try (PDDocument doc = PDDocument.load(generatedPath.toFile())) {
            assertEquals(1, doc.getNumberOfPages(), "Nội dung ngắn phải vừa trong 1 trang A4");
        }
    }

    @Test
    @DisplayName("Biên dịch báo cáo dài sang PDF tự động ngắt trang (Pagination)")
    void testGeneratePdfReport_MultiPage_Success() throws IOException {
        String taskId = "task-test-multipage";
        StringBuilder longMarkdown = new StringBuilder();
        longMarkdown.append("# BÁO CÁO CHI TIẾT TỔNG THỂ DÀI HẠN\n\n");

        for (int section = 1; section <= 8; section++) {
            longMarkdown.append("## Phần ").append(section).append(": Khảo sát chuyên sâu lĩnh vực ").append(section).append("\n\n");
            for (int p = 1; p <= 5; p++) {
                longMarkdown.append("- Tiểu mục ").append(section).append(".").append(p)
                        .append(": Phân tích chi tiết các chỉ số tăng trưởng kinh tế, bảo tồn di sản và quy hoạch đô thị thông minh tại địa phương.\n");
            }
            longMarkdown.append("\nĐoạn văn thuyết minh bổ sung về các giải pháp đồng bộ nhằm đảm bảo an sinh xã hội, giải quyết việc làm và thúc đẩy chuyển đổi số toàn diện trong toàn tập đoàn.\n\n");
        }

        Path targetPdf = tempOutputDir.resolve("multipage.pdf");
        Path generatedPath = pdfReportGeneratorService.generatePdfReport(taskId, "Báo Cáo Dài", longMarkdown.toString(), targetPdf);

        assertTrue(Files.exists(generatedPath));
        try (PDDocument doc = PDDocument.load(generatedPath.toFile())) {
            assertTrue(doc.getNumberOfPages() > 1, "Báo cáo dài phải tự động ngắt thành nhiều hơn 1 trang");
        }
    }
}
