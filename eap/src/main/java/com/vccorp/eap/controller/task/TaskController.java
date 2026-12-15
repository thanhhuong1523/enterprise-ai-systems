package com.vccorp.eap.controller.task;

import com.vccorp.eap.service.report.PdfReportGeneratorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Controller cung cấp API tải file báo cáo (PDF / Markdown) và các tài liệu artifacts của quy trình Đa tác tử.
 */
@RestController
@RequestMapping("/api/v1/tasks")
@CrossOrigin
public class TaskController {

    private static final Logger log = LoggerFactory.getLogger(TaskController.class);

    private final Path storageBasePath;
    private final PdfReportGeneratorService pdfReportGeneratorService;

    public TaskController(
            @Value("${eap.multiagent.storage-base-dir:./eap-storage/tasks}") String storageBasePath,
            PdfReportGeneratorService pdfReportGeneratorService) {
        this.storageBasePath = Paths.get(storageBasePath);
        this.pdfReportGeneratorService = pdfReportGeneratorService;
    }

    /**
     * Tải file báo cáo chính thức hoàn chỉnh dưới dạng tệp đính kèm.
     * Mặc định trả về PDF (format=pdf), hỗ trợ format=md để tải bản thảo markdown thô.
     */
    @GetMapping("/{taskId}/download")
    public ResponseEntity<Resource> downloadReport(
            @PathVariable String taskId,
            @RequestParam(value = "format", defaultValue = "pdf") String format) {

        Path taskDir = storageBasePath.resolve(taskId);
        if (!Files.exists(taskDir)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy thư mục lưu trữ cho tác vụ: " + taskId);
        }

        if ("md".equalsIgnoreCase(format)) {
            Path mdPath = taskDir.resolve("writer.md");
            if (!Files.exists(mdPath)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy file báo cáo markdown: " + taskId);
            }
            Resource resource = new FileSystemResource(mdPath);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("text/markdown; charset=UTF-8"))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Bao_cao_" + taskId + ".md\"")
                    .body(resource);
        }

        // Mặc định trả về PDF
        Path pdfPath = taskDir.resolve("writer.pdf");
        if (!Files.exists(pdfPath)) {
            // Tự động biên dịch sang PDF nếu đã có writer.md nhưng chưa có writer.pdf
            Path mdPath = taskDir.resolve("writer.md");
            if (Files.exists(mdPath)) {
                try {
                    String mdContent = Files.readString(mdPath);
                    pdfReportGeneratorService.generatePdfReport(taskId, "Báo Cáo Nghiên Cứu Chuyên Sâu", mdContent, pdfPath);
                    log.info("[DYNAMIC PDF GENERATE] Đã tự động sinh writer.pdf theo yêu cầu tải cho task: {}", taskId);
                } catch (Exception e) {
                    log.error("Không thể tự động sinh file PDF cho task {}: {}", taskId, e.getMessage(), e);
                    throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi khi biên dịch báo cáo sang PDF: " + e.getMessage());
                }
            } else {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy báo cáo cho tác vụ: " + taskId);
            }
        }

        Resource resource = new FileSystemResource(pdfPath);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Bao_cao_" + taskId + ".pdf\"")
                .body(resource);
    }

    /**
     * Tải một artifact cụ thể trong thư mục task (writer.pdf, planner.md, retriever.md, critic.md, audit-trail.jsonl...).
     */
    @GetMapping("/{taskId}/artifacts/{fileName}")
    public ResponseEntity<Resource> downloadArtifact(@PathVariable String taskId, @PathVariable String fileName) {
        // Chống lỗ hổng Path Traversal
        if (fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên tệp không hợp lệ");
        }

        Path filePath = storageBasePath.resolve(taskId).resolve(fileName);
        if (!Files.exists(filePath)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tệp: " + fileName);
        }

        Resource resource = new FileSystemResource(filePath);
        String contentType;
        if (fileName.endsWith(".pdf")) {
            contentType = "application/pdf";
        } else if (fileName.endsWith(".jsonl")) {
            contentType = "application/x-ndjson";
        } else {
            contentType = "text/markdown; charset=UTF-8";
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(resource);
    }
}
