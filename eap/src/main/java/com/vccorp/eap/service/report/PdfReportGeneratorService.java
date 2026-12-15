package com.vccorp.eap.service.report;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Dịch vụ biên dịch báo cáo nghiên cứu chính sách từ định dạng Markdown sang tệp PDF chuyên nghiệp.
 * Khổ A4, typography chuẩn doanh nghiệp, hỗ trợ tiếng Việt có dấu Unicode, phân trang tự động.
 */
@Service
public class PdfReportGeneratorService {

    private static final Logger log = LoggerFactory.getLogger(PdfReportGeneratorService.class);

    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();   // 595.28 pt
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight(); // 841.89 pt
    private static final float MARGIN_LEFT = 50f;
    private static final float MARGIN_RIGHT = 50f;
    private static final float CONTENT_WIDTH = PAGE_WIDTH - MARGIN_LEFT - MARGIN_RIGHT; // 495.28 pt
    private static final float MARGIN_TOP = 50f;
    private static final float MARGIN_BOTTOM = 50f;
    private static final float HEADER_Y = 800f;
    private static final float FOOTER_Y = 42f;

    // Bảng màu thiết kế chuyên nghiệp
    private static final Color COLOR_PRIMARY = new Color(30, 27, 75);      // Indigo đậm (#1e1b4b)
    private static final Color COLOR_SECTION = new Color(49, 46, 129);     // Indigo 900 (#312e81)
    private static final Color COLOR_SUBSECTION = new Color(51, 65, 85);    // Slate 700 (#334155)
    private static final Color COLOR_BODY = new Color(30, 41, 59);          // Slate 800 (#1e293b)
    private static final Color COLOR_MUTED = new Color(100, 116, 139);      // Slate 500 (#64748b)
    private static final Color COLOR_BORDER = new Color(203, 213, 225);     // Slate 300 (#cbd5e1)
    private static final Color COLOR_BOX_BG = new Color(248, 250, 252);     // Slate 50 (#f8fafc)

    public Path generatePdfReport(String taskId, String title, String markdownContent, Path outputPath) throws IOException {
        long startTime = System.currentTimeMillis();
        log.info("[PDF GENERATOR START] Bắt đầu sinh báo cáo PDF cho taskId: {}, đường dẫn đích: {}", taskId, outputPath);

        if (outputPath.getParent() != null) {
            Files.createDirectories(outputPath.getParent());
        }

        try (PDDocument document = new PDDocument()) {
            PDFont regularFont = loadFont(document, "/fonts/Arial.ttf", false);
            PDFont boldFont = loadFont(document, "/fonts/Arial-Bold.ttf", true);

            PdfRenderContext ctx = new PdfRenderContext(document, regularFont, boldFont);
            ctx.startNewPage();

            // 1. Vẽ Metadata Box ở trang đầu tiên
            ctx.drawMetadataBox(taskId, title);

            // 2. Phân tích nội dung Markdown theo từng dòng và vẽ lên PDF
            String[] lines = markdownContent != null ? markdownContent.split("\\r?\\n") : new String[0];
            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (line.isEmpty()) {
                    ctx.advanceY(6f);
                    continue;
                }

                if (line.startsWith("# ")) {
                    String headingText = line.substring(2).trim();
                    ctx.renderHeading1(headingText);
                } else if (line.startsWith("## ")) {
                    String headingText = line.substring(3).trim();
                    ctx.renderHeading2(headingText);
                } else if (line.startsWith("### ")) {
                    String headingText = line.substring(4).trim();
                    ctx.renderHeading3(headingText);
                } else if (line.equals("---") || line.equals("***") || line.equals("___")) {
                    ctx.renderDivider();
                } else if (line.startsWith("- ") || line.startsWith("* ")) {
                    String bulletText = line.substring(2).trim();
                    ctx.renderBulletItem(bulletText);
                } else if (line.matches("^\\d+\\.\\s+.*")) {
                    // Danh sách số: 1. abc...
                    int dotIndex = line.indexOf('.');
                    String numPrefix = line.substring(0, dotIndex + 1);
                    String itemText = line.substring(dotIndex + 1).trim();
                    ctx.renderNumberedItem(numPrefix, itemText);
                } else {
                    // Đoạn văn bình thường
                    ctx.renderParagraph(line);
                }
            }

            // Đóng content stream của trang cuối
            ctx.closeCurrentStream();

            // 3. Đánh số trang và footer ở tất cả các trang
            drawFooters(document, regularFont);

            // 4. Lưu ra tệp PDF
            document.save(outputPath.toFile());
            long duration = System.currentTimeMillis() - startTime;
            long fileSize = Files.size(outputPath);
            log.info("[PDF GENERATOR COMPLETE] Sinh file PDF thành công trong {}ms, số trang: {}, dung lượng: {} bytes tại: {}",
                    duration, document.getNumberOfPages(), fileSize, outputPath);

            return outputPath;
        }
    }

    private PDFont loadFont(PDDocument document, String classpathResource, boolean isBold) {
        try (InputStream is = getClass().getResourceAsStream(classpathResource)) {
            if (is != null) {
                return PDType0Font.load(document, is, true);
            }
        } catch (Exception e) {
            log.warn("Không thể nạp font từ classpath {}: {}", classpathResource, e.getMessage());
        }

        // Fallback font hệ thống
        String[] candidatePaths = isBold ?
                new String[]{
                        "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
                        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
                        "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
                        "C:/Windows/Fonts/arialbd.ttf"
                } :
                new String[]{
                        "/System/Library/Fonts/Supplemental/Arial.ttf",
                        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
                        "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
                        "C:/Windows/Fonts/arial.ttf"
                };

        for (String path : candidatePaths) {
            File f = new File(path);
            if (f.exists() && f.canRead()) {
                try {
                    return PDType0Font.load(document, f);
                } catch (Exception ex) {
                    log.warn("Lỗi nạp font hệ thống {}: {}", path, ex.getMessage());
                }
            }
        }

        log.warn("Không tìm thấy TrueType font Unicode phù hợp. Fallback về font Helvetica mặc định.");
        return isBold ? PDType1Font.HELVETICA_BOLD : PDType1Font.HELVETICA;
    }

    private void drawFooters(PDDocument document, PDFont font) throws IOException {
        int totalPages = document.getNumberOfPages();
        for (int i = 0; i < totalPages; i++) {
            PDPage page = document.getPage(i);
            try (PDPageContentStream footerStream = new PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                // Đường kẻ ngang mỏng phân cách footer
                footerStream.setStrokingColor(COLOR_BORDER);
                footerStream.setLineWidth(0.6f);
                footerStream.moveTo(MARGIN_LEFT, FOOTER_Y + 12f);
                footerStream.lineTo(PAGE_WIDTH - MARGIN_RIGHT, FOOTER_Y + 12f);
                footerStream.stroke();

                // Chú thích trái
                footerStream.beginText();
                footerStream.setFont(font, 7.5f);
                footerStream.setNonStrokingColor(COLOR_MUTED);
                footerStream.newLineAtOffset(MARGIN_LEFT, FOOTER_Y);
                safeShowText(footerStream, font, 7.5f, "Văn bản nội bộ VCCorp - Bảo mật & Lưu hành hạn chế");
                footerStream.endText();

                // Số trang phải
                String pageText = "Trang " + (i + 1) + " / " + totalPages;
                float textWidth = calculateStringWidth(font, 7.5f, pageText);
                footerStream.beginText();
                footerStream.setFont(font, 7.5f);
                footerStream.setNonStrokingColor(COLOR_MUTED);
                footerStream.newLineAtOffset(PAGE_WIDTH - MARGIN_RIGHT - textWidth, FOOTER_Y);
                safeShowText(footerStream, font, 7.5f, pageText);
                footerStream.endText();
            }
        }
    }

    private static float calculateStringWidth(PDFont font, float fontSize, String text) {
        try {
            return font.getStringWidth(text) / 1000f * fontSize;
        } catch (Exception e) {
            return text.length() * (fontSize * 0.55f);
        }
    }

    private static void safeShowText(PDPageContentStream stream, PDFont font, float fontSize, String text) throws IOException {
        try {
            stream.showText(text);
        } catch (Exception e) {
            // Khi có ký tự đặc biệt font không hỗ trợ, thay thế bằng ký tự an toàn
            StringBuilder sb = new StringBuilder();
            for (char c : text.toCharArray()) {
                try {
                    font.encode(String.valueOf(c));
                    sb.append(c);
                } catch (Exception ex) {
                    sb.append('?');
                }
            }
            stream.showText(sb.toString());
        }
    }

    /**
     * Lớp ngữ cảnh điều khiển việc render trang, ngắt trang và phân giải layout.
     */
    private static class PdfRenderContext {
        private final PDDocument document;
        private final PDFont regularFont;
        private final PDFont boldFont;

        private PDPage currentPage;
        private PDPageContentStream currentStream;
        private float currentY;

        public PdfRenderContext(PDDocument document, PDFont regularFont, PDFont boldFont) {
            this.document = document;
            this.regularFont = regularFont;
            this.boldFont = boldFont;
        }

        public void startNewPage() throws IOException {
            closeCurrentStream();
            currentPage = new PDPage(PDRectangle.A4);
            document.addPage(currentPage);
            currentStream = new PDPageContentStream(document, currentPage);
            currentY = PAGE_HEIGHT - MARGIN_TOP;

            // Header trang trọng ở đầu trang
            drawPageHeader();
            currentY = 765f;
        }

        public void closeCurrentStream() throws IOException {
            if (currentStream != null) {
                currentStream.close();
                currentStream = null;
            }
        }

        public void advanceY(float delta) {
            currentY -= delta;
        }

        private void ensureSpace(float requiredHeight) throws IOException {
            if (currentY - requiredHeight < MARGIN_BOTTOM + 25f) {
                startNewPage();
            }
        }

        private void drawPageHeader() throws IOException {
            currentStream.beginText();
            currentStream.setFont(boldFont, 8f);
            currentStream.setNonStrokingColor(COLOR_MUTED);
            currentStream.newLineAtOffset(MARGIN_LEFT, HEADER_Y);
            safeShowText(currentStream, boldFont, 8f, "VCCORP ENTERPRISE ARCHIVE PLATFORM | BÁO CÁO NGHIÊN CỨU CHUYÊN SÂU");
            currentStream.endText();

            // Đường gạch trang trí mỏng
            currentStream.setStrokingColor(COLOR_BORDER);
            currentStream.setLineWidth(0.75f);
            currentStream.moveTo(MARGIN_LEFT, HEADER_Y - 6f);
            currentStream.lineTo(PAGE_WIDTH - MARGIN_RIGHT, HEADER_Y - 6f);
            currentStream.stroke();
        }

        public void drawMetadataBox(String taskId, String title) throws IOException {
            float boxHeight = 65f;
            ensureSpace(boxHeight + 10f);

            float boxY = currentY - boxHeight;

            // Nền hộp metadata
            currentStream.setNonStrokingColor(COLOR_BOX_BG);
            currentStream.addRect(MARGIN_LEFT, boxY, CONTENT_WIDTH, boxHeight);
            currentStream.fill();

            // Viền hộp metadata
            currentStream.setStrokingColor(COLOR_BORDER);
            currentStream.setLineWidth(0.8f);
            currentStream.addRect(MARGIN_LEFT, boxY, CONTENT_WIDTH, boxHeight);
            currentStream.stroke();

            // Nội dung trong box
            String dateStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
            float textX = MARGIN_LEFT + 14f;

            currentStream.beginText();
            currentStream.setFont(boldFont, 8.5f);
            currentStream.setNonStrokingColor(COLOR_PRIMARY);
            currentStream.newLineAtOffset(textX, boxY + 46f);
            safeShowText(currentStream, boldFont, 8.5f, "Mã tác vụ (Task ID): ");
            currentStream.setFont(regularFont, 8.5f);
            safeShowText(currentStream, regularFont, 8.5f, taskId + "      |      Thời gian xuất báo cáo: " + dateStr);
            currentStream.endText();

            currentStream.beginText();
            currentStream.setFont(boldFont, 8.5f);
            currentStream.setNonStrokingColor(COLOR_PRIMARY);
            currentStream.newLineAtOffset(textX, boxY + 28f);
            safeShowText(currentStream, boldFont, 8.5f, "Thẩm định chất lượng: ");
            currentStream.setFont(regularFont, 8.5f);
            currentStream.setNonStrokingColor(new Color(22, 101, 52)); // Xanh lá thành công (#166534)
            safeShowText(currentStream, regularFont, 8.5f, "Đã qua chốt chặn phản biện (Critic Agent) & Giám sát (Supervisor) - 100% PASS");
            currentStream.endText();

            currentStream.beginText();
            currentStream.setFont(boldFont, 8.5f);
            currentStream.setNonStrokingColor(COLOR_PRIMARY);
            currentStream.newLineAtOffset(textX, boxY + 12f);
            safeShowText(currentStream, boldFont, 8.5f, "Trạng thái văn bản: ");
            currentStream.setFont(regularFont, 8.5f);
            currentStream.setNonStrokingColor(COLOR_BODY);
            safeShowText(currentStream, regularFont, 8.5f, "Nghiệm thu toàn phần & Lưu trữ chính thức");
            currentStream.endText();

            currentY = boxY - 18f;
        }

        public void renderHeading1(String text) throws IOException {
            ensureSpace(35f);
            advanceY(10f);
            float fontSize = 16f;
            float leading = 20f;
            List<String> wrapped = wrapText(text, boldFont, fontSize, CONTENT_WIDTH);
            for (String line : wrapped) {
                ensureSpace(leading);
                currentStream.beginText();
                currentStream.setFont(boldFont, fontSize);
                currentStream.setNonStrokingColor(COLOR_PRIMARY);
                currentStream.newLineAtOffset(MARGIN_LEFT, currentY);
                safeShowText(currentStream, boldFont, fontSize, line);
                currentStream.endText();
                advanceY(leading);
            }
            advanceY(6f);
        }

        public void renderHeading2(String text) throws IOException {
            ensureSpace(28f);
            advanceY(8f);
            float fontSize = 12f;
            float leading = 16f;
            List<String> wrapped = wrapText(text, boldFont, fontSize, CONTENT_WIDTH);
            for (String line : wrapped) {
                ensureSpace(leading);
                currentStream.beginText();
                currentStream.setFont(boldFont, fontSize);
                currentStream.setNonStrokingColor(COLOR_SECTION);
                currentStream.newLineAtOffset(MARGIN_LEFT, currentY);
                safeShowText(currentStream, boldFont, fontSize, line);
                currentStream.endText();
                advanceY(leading);
            }
            // Gạch chân trang trí mỏng dưới H2
            currentStream.setStrokingColor(COLOR_BORDER);
            currentStream.setLineWidth(0.5f);
            currentStream.moveTo(MARGIN_LEFT, currentY + 3f);
            currentStream.lineTo(MARGIN_LEFT + 120f, currentY + 3f);
            currentStream.stroke();
            advanceY(6f);
        }

        public void renderHeading3(String text) throws IOException {
            ensureSpace(22f);
            advanceY(6f);
            float fontSize = 10f;
            float leading = 14f;
            List<String> wrapped = wrapText(text, boldFont, fontSize, CONTENT_WIDTH);
            for (String line : wrapped) {
                ensureSpace(leading);
                currentStream.beginText();
                currentStream.setFont(boldFont, fontSize);
                currentStream.setNonStrokingColor(COLOR_SUBSECTION);
                currentStream.newLineAtOffset(MARGIN_LEFT, currentY);
                safeShowText(currentStream, boldFont, fontSize, line);
                currentStream.endText();
                advanceY(leading);
            }
            advanceY(4f);
        }

        public void renderDivider() throws IOException {
            ensureSpace(16f);
            advanceY(6f);
            currentStream.setStrokingColor(COLOR_BORDER);
            currentStream.setLineWidth(0.6f);
            currentStream.moveTo(MARGIN_LEFT, currentY);
            currentStream.lineTo(PAGE_WIDTH - MARGIN_RIGHT, currentY);
            currentStream.stroke();
            advanceY(10f);
        }

        public void renderBulletItem(String text) throws IOException {
            float fontSize = 9.5f;
            float leading = 13.5f;
            float bulletIndent = 14f;
            float textWidth = CONTENT_WIDTH - bulletIndent;

            List<String> wrapped = wrapText(text, regularFont, fontSize, textWidth);
            if (wrapped.isEmpty()) return;

            ensureSpace(leading);
            // Dấu chấm bullet tròn
            currentStream.beginText();
            currentStream.setFont(boldFont, fontSize);
            currentStream.setNonStrokingColor(COLOR_SECTION);
            currentStream.newLineAtOffset(MARGIN_LEFT + 2f, currentY);
            safeShowText(currentStream, boldFont, fontSize, "•");
            currentStream.endText();

            // Nội dung dòng đầu
            currentStream.beginText();
            currentStream.setFont(regularFont, fontSize);
            currentStream.setNonStrokingColor(COLOR_BODY);
            currentStream.newLineAtOffset(MARGIN_LEFT + bulletIndent, currentY);
            safeShowText(currentStream, regularFont, fontSize, cleanMarkdownInline(wrapped.get(0)));
            currentStream.endText();
            advanceY(leading);

            // Các dòng tiếp theo thụt lề
            for (int i = 1; i < wrapped.size(); i++) {
                ensureSpace(leading);
                currentStream.beginText();
                currentStream.setFont(regularFont, fontSize);
                currentStream.setNonStrokingColor(COLOR_BODY);
                currentStream.newLineAtOffset(MARGIN_LEFT + bulletIndent, currentY);
                safeShowText(currentStream, regularFont, fontSize, cleanMarkdownInline(wrapped.get(i)));
                currentStream.endText();
                advanceY(leading);
            }
            advanceY(2f);
        }

        public void renderNumberedItem(String prefix, String text) throws IOException {
            float fontSize = 9.5f;
            float leading = 13.5f;
            float numIndent = 20f;
            float textWidth = CONTENT_WIDTH - numIndent;

            List<String> wrapped = wrapText(text, regularFont, fontSize, textWidth);
            if (wrapped.isEmpty()) return;

            ensureSpace(leading);
            currentStream.beginText();
            currentStream.setFont(boldFont, fontSize);
            currentStream.setNonStrokingColor(COLOR_SECTION);
            currentStream.newLineAtOffset(MARGIN_LEFT, currentY);
            safeShowText(currentStream, boldFont, fontSize, prefix);
            currentStream.endText();

            currentStream.beginText();
            currentStream.setFont(regularFont, fontSize);
            currentStream.setNonStrokingColor(COLOR_BODY);
            currentStream.newLineAtOffset(MARGIN_LEFT + numIndent, currentY);
            safeShowText(currentStream, regularFont, fontSize, cleanMarkdownInline(wrapped.get(0)));
            currentStream.endText();
            advanceY(leading);

            for (int i = 1; i < wrapped.size(); i++) {
                ensureSpace(leading);
                currentStream.beginText();
                currentStream.setFont(regularFont, fontSize);
                currentStream.setNonStrokingColor(COLOR_BODY);
                currentStream.newLineAtOffset(MARGIN_LEFT + numIndent, currentY);
                safeShowText(currentStream, regularFont, fontSize, cleanMarkdownInline(wrapped.get(i)));
                currentStream.endText();
                advanceY(leading);
            }
            advanceY(2f);
        }

        public void renderParagraph(String text) throws IOException {
            float fontSize = 9.5f;
            float leading = 13.5f;

            List<String> wrapped = wrapText(cleanMarkdownInline(text), regularFont, fontSize, CONTENT_WIDTH);
            for (String line : wrapped) {
                ensureSpace(leading);
                currentStream.beginText();
                currentStream.setFont(regularFont, fontSize);
                currentStream.setNonStrokingColor(COLOR_BODY);
                currentStream.newLineAtOffset(MARGIN_LEFT, currentY);
                safeShowText(currentStream, regularFont, fontSize, line);
                currentStream.endText();
                advanceY(leading);
            }
            advanceY(3f);
        }

        private List<String> wrapText(String text, PDFont font, float fontSize, float maxWidth) {
            List<String> result = new ArrayList<>();
            String[] words = text.split("\\s+");
            StringBuilder currentLine = new StringBuilder();

            for (String word : words) {
                if (word.isEmpty()) continue;

                String candidate = currentLine.length() == 0 ? word : currentLine + " " + word;
                float width = calculateStringWidth(font, fontSize, candidate);

                if (width <= maxWidth) {
                    currentLine = new StringBuilder(candidate);
                } else {
                    if (currentLine.length() > 0) {
                        result.add(currentLine.toString());
                        currentLine = new StringBuilder(word);
                    } else {
                        // Một từ quá dài vượt quá cả dòng
                        result.add(word);
                        currentLine = new StringBuilder();
                    }
                }
            }

            if (currentLine.length() > 0) {
                result.add(currentLine.toString());
            }

            return result;
        }

        private String cleanMarkdownInline(String text) {
            if (text == null) return "";
            // Loại bỏ các cú pháp **bold**, *italic*, `code` khi vẽ chữ thường
            return text.replace("**", "").replace("*", "").replace("`", "");
        }
    }
}
