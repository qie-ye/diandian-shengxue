package com.fkw.reportengine.atb.render;

import com.fkw.reportengine.render.PdfGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * ATB 域 PDF 导出器（G14 低成本方案 — 复用现有 PdfGenerator，拍板：基于复用正式接入）。
 *
 * <p>链路：ATB 树 → {@link BuilderRenderService#render} 得完整 HTML 文档
 * （已含 ATB_BASE_CSS 与主题 CSS 变量，服务端单一真相）→ {@link PdfGenerator#generate}
 * （OpenHTMLToPDF + 中文字体 + SVG 矢量图）→ PDF 字节。
 *
 * <p>说明：无需 wrapper/补 CSS（html 已是完整文档）；组件 FAIL 由 render 降级占位兜底，
 * 此处打 WARN 不阻断（与渲染语义一致，PDF 含降级板块提示）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AtbPdfExporter {

    private final BuilderRenderService renderService;
    private final PdfGenerator pdfGenerator;

    /**
     * 渲染 ATB 树为 PDF 字节。
     *
     * @param contentTree Component Tree JSON（page 根）
     * @param ctx         渲染上下文（data + ai）
     * @return PDF 字节数组
     */
    public byte[] exportPdf(String contentTree, RenderContext ctx) {
        BuilderRenderService.RenderResult result = renderService.render(contentTree, ctx);
        long failCount = result.components().stream().filter(d -> "FAIL".equals(d.status())).count();
        if (failCount > 0) {
            log.warn("[AtbPdfExporter] 渲染含 {} 个 FAIL 组件（PDF 以降级占位输出），tree={} chars",
                    failCount, contentTree == null ? 0 : contentTree.length());
        }
        return pdfGenerator.generate(result.html());
    }

    /**
     * 从已渲染的完整 HTML 文档生成 PDF 字节（供双端验收导出接口复用，避免二次渲染）。
     *
     * @param html BuilderRenderService.render() 产出的完整 HTML 文档
     * @return PDF 字节数组
     */
    public byte[] exportPdf(String html) {
        return pdfGenerator.generate(html);
    }
}
