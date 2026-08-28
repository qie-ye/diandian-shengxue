package com.fkw.reportengine.render;

import com.fkw.reportengine.config.ReportProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * OpenHTMLToPDF 渲染器（引擎名 openhtmltopdf，默认引擎）。
 *
 * <p>与改造前 {@code ReportGenerationService.generatePdf} 行为完全一致：
 * 先注入 {@link ReportPrintCssInjector}（收敛旧域移动端模板 HTML↔PDF 差距，
 * 受 {@code reportProperties.pdfPrintCssEnabled} 控制），再走 {@link PdfGenerator}
 * （OpenHTMLToPDF + 思源黑体 + SVG）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OpenHtmlToPdfRenderer implements PdfRenderer {

    public static final String ENGINE_NAME = "openhtmltopdf";

    private final PdfGenerator pdfGenerator;
    private final ReportProperties reportProperties;
    private final ReportPrintCssInjector reportPrintCssInjector;

    @Override
    public String engineName() {
        return ENGINE_NAME;
    }

    @Override
    public byte[] render(String html, PdfRenderOptions options) {
        // PDF print 覆盖层：OpenHTMLToPDF 不认 CSS var()/grid，需展开/兜底；Web 预览(screen)不受影响
        String pdfHtml = html;
        if (reportProperties.isPdfPrintCssEnabled() && reportPrintCssInjector != null) {
            pdfHtml = reportPrintCssInjector.inject(html);
        }
        return pdfGenerator.generate(pdfHtml);
    }
}
