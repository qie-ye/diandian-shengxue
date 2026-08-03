package com.fkw.reportengine.render;

import com.fkw.common.ErrorCode;
import com.fkw.common.ApiException;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.openhtmltopdf.svgsupport.BatikSVGDrawer;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;

/**
 * PDF生成器
 *
 * 基于 OpenHTMLToPDF 实现 HTML → PDF 转换。
 * 支持中文字体（思源黑体优先，降级为SimSun），A4页面输出。
 *
 * 注意事项:
 * - 自闭合标签需修复（br/hr/img → 自闭合）兼容严格XML解析
 * - 裸&需转义为&amp;（保护已有实体）
 * - 字体文件从classpath加载，写入临时文件后注册
 */
@Slf4j
@Component
public class PdfGenerator {

    private final TemplateRenderer templateRenderer;

    /** 主字体文件（优先思源黑体，降级SimSun） */
    private File fontFile;
    /** 常规字重 */
    private File fontRegular;
    /** 粗体字重 */
    private File fontBold;
    /** 中等字重 */
    private File fontMedium;

    public PdfGenerator(TemplateRenderer templateRenderer) {
        this.templateRenderer = templateRenderer;
    }

    /**
     * 初始化字体
     *
     * 优先加载思源黑体（Regular/Bold/Medium），不可用时降级为SimSun。
     */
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

    /**
     * 从classpath加载字体文件到临时目录
     *
     * @param classpath classpath路径（如"fonts/SourceHanSansSC-Regular.otf"）
     * @return 临时字体文件，加载失败返回null
     */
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

    /**
     * 生成PDF字节数组
     *
     * 自动修复HTML兼容性问题（自闭合标签、裸&转义），
     * 使用OpenHTMLToPDF渲染为A4 PDF。
     *
     * @param html HTML内容字符串
     * @return PDF字节数组
     * @throws ApiException 生成失败时抛出 PDF_GENERATE_FAILED
     */
    public byte[] generate(String html) {
        long start = System.currentTimeMillis();
        log.info("[PdfGenerator] 开始生成PDF, HTML长度={} chars", html != null ? html.length() : 0);
        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {

            // Jsoup XHTML 规范化清洗（自闭合标签、属性引号、&实体）
            if (html != null) {
                org.jsoup.nodes.Document doc = Jsoup.parse(html);
                doc.outputSettings().syntax(org.jsoup.nodes.Document.OutputSettings.Syntax.xml);
                html = doc.html();
            }

            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.withHtmlContent(html, ".");
            builder.useFastMode();

            // SVG 矢量图渲染（openhtmltopdf-svg-support，BatikSVGDrawer）
            // 不加这行 SVG 会被当作未知元素静默忽略 → 图表塌陷
            builder.useSVGDrawer(new BatikSVGDrawer());

            if (fontRegular != null && fontBold != null) {
                builder.useFont(fontRegular, "Source Han Sans SC");
                builder.useFont(fontBold, "Source Han Sans SC");
                // 字体别名覆盖 CSS 字体栈，确保 SVG 内文字也能渲染
                builder.useFont(fontRegular, "PingFang SC");
                builder.useFont(fontRegular, "Microsoft YaHei");
                builder.useFont(fontRegular, "SimSun");
                log.info("[PdfGenerator] 使用思源黑体 + SVG矢量图");
            } else if (fontFile != null && fontFile.exists()) {
                builder.useFont(fontFile, "SimSun");
                builder.useFont(fontFile, "PingFang SC");
                builder.useFont(fontFile, "Microsoft YaHei");
                log.info("[PdfGenerator] 降级为SimSun + SVG矢量图");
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

    /**
     * 生成带页面包装的PDF
     *
     * 自动包裹HTML标签（DOCTYPE/html/head/body），添加CSS样式后生成PDF。
     *
     * @param html  body中的HTML内容
     * @param title PDF标题（显示在title标签中）
     * @return PDF字节数组
     */
    public byte[] generateWithWrapper(String html, String title) {
        return generate(wrapHtml(html, title));
    }

    /**
     * 使用FreeMarker渲染模板生成HTML预览
     *
     * @param templateHtml FreeMarker模板源码
     * @param dataContext  数据上下文
     * @return 渲染后的HTML字符串，渲染失败时返回原始模板
     */
    public String generateHtmlPreview(String templateHtml, Map<String, Object> dataContext) {
        try {
            return templateRenderer.render("preview", templateHtml, dataContext);
        } catch (Exception e) {
            log.warn("[PdfGenerator] FreeMarker预览渲染失败: {}", e.getMessage());
            return templateHtml;
        }
    }

    /**
     * 将body HTML包裹为完整的HTML文档
     *
     * 添加DOCTYPE声明、meta标签、A4页面样式、基础字体/表格样式。
     *
     * @param bodyHtml body内的HTML内容
     * @param title    页面标题
     * @return 完整的HTML文档字符串
     */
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
