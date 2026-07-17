package com.fkw.reportengine.render;

import com.fkw.common.ErrorCode;
import com.fkw.common.ApiException;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;

@Slf4j
@Component
public class PdfGenerator {

    private final TemplateRenderer templateRenderer;
    private File fontFile;

    public PdfGenerator(TemplateRenderer templateRenderer) {
        this.templateRenderer = templateRenderer;
    }

    @PostConstruct
    public void init() {
        try {
            ClassPathResource resource = new ClassPathResource("fonts/simsun.ttc");
            if (resource.exists()) {
                try (InputStream in = resource.getInputStream()) {
                    fontFile = File.createTempFile("simsun", ".ttc");
                    fontFile.deleteOnExit();
                    Files.copy(in, fontFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    log.info("[PdfGenerator] 字体已注册: {}", fontFile.getAbsolutePath());
                }
                return;
            }
        } catch (Exception e) {
            log.warn("[PdfGenerator] classpath字体加载失败: {}", e.getMessage());
        }
        log.warn("[PdfGenerator] 未找到中文字体, PDF中文可能渲染异常");
    }

    public byte[] generate(String html) {
        long start = System.currentTimeMillis();
        log.info("[PdfGenerator] 开始生成PDF, HTML长度={} chars", html != null ? html.length() : 0);
        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.withHtmlContent(html, ".");
            builder.useFastMode();
            if (fontFile != null && fontFile.exists()) {
                log.info("[PdfGenerator] 使用字体: {}", fontFile.getAbsolutePath());
                builder.useFont(fontFile, "SimSun");
            } else {
                log.warn("[PdfGenerator] 字体文件不可用: fontFile={}", fontFile);
            }
            builder.toStream(outputStream);
            builder.run();
            byte[] pdfBytes = outputStream.toByteArray();
            log.info("[PdfGenerator] PDF生成完成: size={}KB, cost={}ms", pdfBytes.length / 1024, System.currentTimeMillis() - start);
            return pdfBytes;
        } catch (Exception e) {
            log.error("[PdfGenerator] PDF生成失败: {}", e.getMessage(), e);
            throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(), "PDF生成失败: " + e.getMessage());
        }
    }

    public byte[] generateWithWrapper(String html, String title) {
        return generate(wrapHtml(html, title));
    }

    public String generateHtmlPreview(String templateHtml, Map<String, Object> dataContext) {
        try {
            return templateRenderer.render("preview", templateHtml, dataContext);
        } catch (Exception e) {
            log.warn("[PdfGenerator] FreeMarker预览渲染失败: {}", e.getMessage());
            return templateHtml;
        }
    }

    private String wrapHtml(String bodyHtml, String title) {
        return """
            <!DOCTYPE html>
            <html>
            <head>
                <meta charset="UTF-8"/>
                <title>%s</title>
                <style>
                    @page { size: A4; margin: 20mm; }
                    body { font-family: 'SimSun', serif; font-size: 14px; line-height: 1.6; color: #1e293b; }
                    h1 { font-size: 22px; color: #1a1a2e; }
                    h2 { font-size: 18px; color: #334155; border-bottom: 1px solid #e2e8f0; padding-bottom: 8px; }
                    table { width: 100%%; border-collapse: collapse; margin: 15px 0; }
                    th, td { padding: 8px 12px; text-align: left; border-bottom: 1px solid #e2e8f0; }
                    th { background: #f1f5f9; font-weight: bold; }
                </style>
            </head>
            <body>%s</body>
            </html>
            """.formatted(title, bodyHtml);
    }
}