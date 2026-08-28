package com.fkw.reportengine.render;

import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.reportengine.config.ReportProperties;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.Margin;
import com.microsoft.playwright.options.Media;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Chromium PDF 渲染器（引擎名 chromium，服务 shengxue_G1，TASK-PDF-11）。
 *
 * <p>流程（设计 §9/§64，经 Spike-A 实测）：create → launch(headless) → newPage →
 * {@code setContent(自包含 HTML)} → {@code waitForLoadState(NETWORKIDLE)} →
 * {@code emulateMedia(PRINT)} → {@code page.pdf(A4, printBackground)} → 关闭 Page。
 *
 * <p>安全：{@link ChromiumSecurityGuard} 阻断一切外部请求（模板受控执行环境）。
 * 失败：抛 PDF_GENERATE_FAILED，调用方（ReportGenerationService.generatePdf）捕获后降级 HTML（P3）。
 * 引擎由 {@code t_report_template.pdf_engine=chromium} 配置驱动（AGENTS.md 红线：禁 templateCode 分支）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChromiumPdfRenderer implements PdfRenderer {

    public static final String ENGINE_NAME = "chromium";

    private final ReportProperties reportProperties;
    private final ChromiumBrowserManager browserManager;
    private final ChromiumPrintCssInjector chromiumPrintCssInjector;

    @Override
    public String engineName() {
        return ENGINE_NAME;
    }

    @Override
    public byte[] render(String html, PdfRenderOptions options) {
        long start = System.currentTimeMillis();
        browserManager.acquire();
        try {
            Browser browser = browserManager.browser();
            try (Page page = browser.newPage()) {
                ChromiumSecurityGuard.apply(page);
                page.setDefaultTimeout(Duration.ofSeconds(options.getTimeoutSeconds()).toMillis());
                // 注入通用打印协议（no-print/折叠展开/动画关闭等；模板特定 Web UI 由模板打标处理）
                String htmlToRender = chromiumPrintCssInjector.inject(html);
                page.setContent(htmlToRender);
                page.waitForLoadState(LoadState.NETWORKIDLE);
                page.emulateMedia(new Page.EmulateMediaOptions().setMedia(Media.PRINT));

                boolean headerFooter = !isBlank(options.getHeaderText()) || !isBlank(options.getFooterText());
                Page.PdfOptions pdfOptions = new Page.PdfOptions()
                    .setFormat(options.getFormat())
                    .setPrintBackground(options.isPrintBackground())
                    .setLandscape(options.isLandscape())
                    .setDisplayHeaderFooter(headerFooter)
                    .setHeaderTemplate(headerTemplate(options))
                    .setFooterTemplate(footerTemplate(options));
                if (headerFooter) {
                    // 页眉页脚渲染在 margin 区域；预留顶部/底部空间避免与正文重叠
                    pdfOptions.setMargin(new Margin()
                        .setTop("12mm").setBottom("14mm").setLeft("0mm").setRight("0mm"));
                }
                byte[] pdf = page.pdf(pdfOptions);
                log.info("[ChromiumPdfRenderer] render ok: cost={}ms, {}KB, headerFooter={}",
                    System.currentTimeMillis() - start, pdf.length / 1024, headerFooter);
                return pdf;
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            // 渲染失败：可能是浏览器崩溃，标记重建（设计 §45）
            browserManager.invalidate();
            log.error("[ChromiumPdfRenderer] render failed: {}", e.getMessage(), e);
            throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(), "Chromium 渲染失败: " + e.getMessage());
        } finally {
            browserManager.release();
        }
    }

    private static String headerTemplate(PdfRenderOptions options) {
        if (isBlank(options.getHeaderText())) {
            return "";
        }
        return "<div style=\"font-size:9px;width:100%;text-align:center;color:#64748B;\">"
            + escapeHtml(options.getHeaderText()) + "</div>";
    }

    private static String footerTemplate(PdfRenderOptions options) {
        if (isBlank(options.getFooterText())) {
            return "";
        }
        // 占位符 {page}/{total} → Chromium footerTemplate 页码元素
        String text = options.getFooterText()
            .replace("{page}", "<span class=\"pageNumber\"></span>")
            .replace("{total}", "<span class=\"totalPages\"></span>");
        return "<div style=\"font-size:9px;width:100%;text-align:center;color:#64748B;\">"
            + escapeHtml(text) + "</div>";
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;");
    }
}
