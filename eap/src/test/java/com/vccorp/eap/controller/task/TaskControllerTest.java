package com.vccorp.eap.controller.task;

import com.vccorp.eap.service.report.PdfReportGeneratorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaskControllerTest {

    @TempDir
    Path tempDir;

    private TaskController taskController;
    private PdfReportGeneratorService pdfReportGeneratorService;

    @BeforeEach
    void setUp() {
        pdfReportGeneratorService = new PdfReportGeneratorService();
        taskController = new TaskController(tempDir.toString(), pdfReportGeneratorService);
    }

    @Test
    @DisplayName("Tải file báo cáo PDF mặc định (tự động sinh từ writer.md) thành công")
    void testDownloadReportPdfDefault() throws IOException {
        String taskId = "task-dl-01";
        Path taskDir = tempDir.resolve(taskId);
        Files.createDirectories(taskDir);
        Files.writeString(taskDir.resolve("writer.md"), "# Báo cáo chính thức bằng tiếng Việt có dấu");

        ResponseEntity<Resource> response = taskController.downloadReport(taskId, "pdf");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(response.getHeaders().getFirst("Content-Disposition")).contains("Bao_cao_" + taskId + ".pdf");
        assertThat(response.getBody()).isNotNull();
        // File PDF phải được sinh ra trên đĩa
        assertThat(Files.exists(taskDir.resolve("writer.pdf"))).isTrue();
    }

    @Test
    @DisplayName("Tải file báo cáo Markdown khi yêu cầu format=md thành công")
    void testDownloadReportMarkdown() throws IOException {
        String taskId = "task-dl-02";
        Path taskDir = tempDir.resolve(taskId);
        Files.createDirectories(taskDir);
        Files.writeString(taskDir.resolve("writer.md"), "# Báo cáo chính thức");

        ResponseEntity<Resource> response = taskController.downloadReport(taskId, "md");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getFirst("Content-Disposition")).contains("Bao_cao_" + taskId + ".md");
        assertThat(response.getBody()).isNotNull();
    }

    @Test
    @DisplayName("Ném 404 khi không tìm thấy file báo cáo")
    void testDownloadReportNotFound() {
        assertThatThrownBy(() -> taskController.downloadReport("non-existent-task", "pdf"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
    }

    @Test
    @DisplayName("Chống tấn công Path Traversal khi tải artifact")
    void testDownloadArtifactPathTraversalBlocked() {
        assertThatThrownBy(() -> taskController.downloadArtifact("task-01", "../secret.txt"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("400");
    }
}
