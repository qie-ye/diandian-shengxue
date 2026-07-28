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
    private File fontRegular;
    private File fontBold;
    private File fontMedium;

    public PdfGenerator(TemplateRenderer templateRenderer) {
        this.templateRenderer = templateRenderer;
    }

    @PostConstruct
    public void init() {
        fontRegular = loadFont("fonts/SourceHanSansSC-Regular.otf");
        fontBold    = loadFont("fonts/SourceHanSansSC-Bold.otf");
        fontMedium  = loadFont("fonts/SourceHanSansSC-Medium.otf");
        if (fontRegular == null) {
            fontRegular = loadFont("fonts/simsun.ttc");
            log.warn("[PdfGenerator] 思源黑体不可用, 降级为SimSun");
        }
        if (fontRegular != null) {
            fontFile = fontRegular;
        }
    }

    private File loadFont(String classpath) {
        try {
            ClassPathResource r = new ClassPathResource(classpath);
            if (!r.exists()) return null;
            String ext = classpath.substring(classpath.lastIndexOf('.'));
            File f = File.createTempFile("font_", ext);
            f.deleteOnExit();
            try (InputStream in = r.getInputStream()) {
                Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            log.info("[PdfGenerator] 字体已注册: {}", classpath);
            return f;
        } catch (Exception e) {
            log.warn("[PdfGenerator] 字体{}加载失败: {}", classpath, e.getMessage());
            return null;
        }
    }

    public byte[] generate(String html) {
        long start = System.currentTimeMillis();
        log.info("[PdfGenerator] 开始生成PDF, HTML长度={} chars", html != null ? html.length() : 0);
        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {

            // 修复非自闭合标签，兼容 OpenHTMLToPDF 严格 XML 解析
            if (html != null) {
                html = html.replaceAll("<br\\s*>", "<br/>")
                           .replaceAll("<hr\\s*>", "<hr/>")
                           .replaceAll("<img\\s+([^>]*[^/])>", "<img $1/>");
                // 转义裸 & (先保护已有实体, 再转义剩余 &)
                html = html.replace("&amp;", "##AMP##");
                html = html.replace("&lt;", "##LT##");
                html = html.replace("&gt;", "##GT##");
                html = html.replace("&", "&amp;");
                html = html.replace("##AMP##", "&amp;");
                html = html.replace("##LT##", "&lt;");
                html = html.replace("##GT##", "&gt;");
            }

            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.withHtmlContent(html, ".");
            builder.useFastMode();
            if (fontRegular != null && fontBold != null) {
                builder.useFont(fontRegular, "Source Han Sans SC");
                builder.useFont(fontBold, "Source Han Sans SC");
                log.info("[PdfGenerator] 使用思源黑体");
            } else if (fontFile != null && fontFile.exists()) {
                builder.useFont(fontFile, "SimSun");
                log.info("[PdfGenerator] 降级为SimSun");
            } else {
                log.warn("[PdfGenerator] 无可用中文字体");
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