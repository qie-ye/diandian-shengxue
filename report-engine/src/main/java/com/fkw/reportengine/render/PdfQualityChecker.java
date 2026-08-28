package com.fkw.reportengine.render;

import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.springframework.stereotype.Component;

/**
 * PDF 质量检测（设计 B§58 / 拍板 P3）。
 *
 * <p>校验项：非空、页数>0、页数≤{@link PdfRenderOptions#getMaxPages()}、首页面尺寸≈A4（兼容横向）。
 *
 * <p>失败策略（P3：降级 HTML + 结构化日志，不硬失败）：抛
 * {@code ApiException(PDF_GENERATE_FAILED)} 并记录结构化 WARN（含 reportId/templateCode/
 * templateVersion/duration/errorCode）；上层 {@code ReportGenerationService.generatePdf}
 * 捕获后走降级 HTML（SUCCESS_HTML_ONLY）。**禁止静默返回空 PDF。**
 */
@Slf4j
@Component
public class PdfQualityChecker {

    /** A4 页面尺寸（pt，72dpi）：595.28 x 841.89 */
    private static final float A4_W = 595.28f;
    private static final float A4_H = 841.89f;
    private static final float TOLERANCE = 2.0f;

    /**
     * 质量检测上下文（结构化日志用）。
     *
     * @param reportId        报告/任务 ID（可空）
     * @param templateCode    模板编码（可空）
     * @param templateVersion 模板版本（可空）
     */
    public record QualityContext(String reportId, String templateCode, String templateVersion) {
    }

    public void validate(byte[] pdf, PdfRenderOptions options, QualityContext ctx) {
        long start = System.currentTimeMillis();
        if (pdf == null || pdf.length == 0) {
            fail(ctx, "EMPTY_PDF", "PDF 内容为空", start);
        }
        try (PDDocument doc = PDDocument.load(pdf)) {
            int pages = doc.getNumberOfPages();
            if (pages <= 0) {
                fail(ctx, "ZERO_PAGE", "PDF 页数为 0", start);
            }
            if (options.getMaxPages() > 0 && pages > options.getMaxPages()) {
                fail(ctx, "TOO_MANY_PAGES", "PDF 页数 " + pages + " 超过上限 " + options.getMaxPages(), start);
            }
            PDRectangle box = doc.getPage(0).getMediaBox();
            if (!isA4(box)) {
                fail(ctx, "WRONG_SIZE", "PDF 首页面尺寸 " + box + " 非 A4", start);
            }
            log.info("[PdfQualityChecker] PASS pages={} size={} cost={}ms context={}",
                pages, box, System.currentTimeMillis() - start, ctx);
        } catch (ApiException e) {
            // 检测失败已记录并抛出的 ApiException 直接上抛，避免被下方通用 catch 二次包装（防重复日志）
            throw e;
        } catch (Exception e) {
            fail(ctx, "PARSE_ERROR", "PDF 解析失败: " + e.getMessage(), start);
        }
    }

    private boolean isA4(PDRectangle box) {
        if (box == null) {
            return false;
        }
        float w = box.getWidth();
        float h = box.getHeight();
        // 兼容横向（宽高互换）
        return (Math.abs(w - A4_W) <= TOLERANCE && Math.abs(h - A4_H) <= TOLERANCE)
            || (Math.abs(w - A4_H) <= TOLERANCE && Math.abs(h - A4_W) <= TOLERANCE);
    }

    private void fail(QualityContext ctx, String errorCode, String reason, long start) {
        long cost = System.currentTimeMillis() - start;
        log.warn("[PdfQualityChecker] FAIL phase=PDF_QC errorCode={} reason={} cost={}ms context={}",
            errorCode, reason, cost, ctx);
        throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(),
            "PDF 质量检测失败[" + errorCode + "]: " + reason);
    }
}
