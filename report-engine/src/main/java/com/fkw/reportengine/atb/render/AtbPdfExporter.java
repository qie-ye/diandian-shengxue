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
     * ATB PDF 专用 print CSS（G14 优化：缩小 HTML/PDF 展示差距）。
     * <p>openhtmltopdf 用 print 媒体渲染，但不认 CSS var()/grid（flex 部分支持）——
     * ATB 基础 CSS 的 var(--t-*) 被跳过导致 PDF 颜色丢失、grid 布局塌陷。
     * 此 print 媒体覆盖：① 色值展开为具体值；② grid→block/table、flex→inline 兜底。
     * H5 渲染（screen 媒体）不受影响（BuilderRenderService ATB_BASE_CSS 保持）。
     */
    private static final String ATB_PDF_CSS = """
            <style>
            @media print {
              /* ---- 色值展开（openhtmltopdf 不认 var()） ---- */
              .atb-page{color:#1e293b;font-family:'PingFang SC','Microsoft YaHei','Source Han Sans SC',sans-serif;font-size:14px;line-height:1.6;}
              .atb-tone--default{border-left-color:#94a3b8;}
              .atb-tone--primary{border-left-color:#2563eb;}
              .atb-tone--warn{border-left-color:#d97706;}
              .atb-tone--success{border-left-color:#16a34a;}
              .atb-section{border:1px solid #e5e9f0;border-left:4px solid #2563eb;border-radius:10px;padding:12px 14px;margin:14px 0;background:#fff;}
              .atb-section__title{margin:0 0 10px;font-size:16px;font-weight:600;color:#1f3d7a;}
              .atb-card{border:1px solid #e5e9f0;border-left:4px solid #94a3b8;border-radius:10px;padding:12px 14px;margin:12px 0;background:#fff;}
              .atb-card--agent{background:#f8fafc;}
              .atb-card__title{margin:0 0 8px;font-size:15px;font-weight:600;color:#1f3d7a;}
              .atb-card__body{color:#334155;}
              .atb-header{background:#1f3d7a;color:#fff;border-radius:12px;padding:18px 20px;margin-bottom:14px;}
              .atb-header__title{font-size:20px;font-weight:700;color:#fff;}
              .atb-header__sub{font-size:12px;color:#b9c8e8;}
              .atb-footer{text-align:center;color:#9ca3af;font-size:11px;border-top:1px solid #eef1f6;padding-top:12px;margin-top:26px;}
              .atb-table{width:100%;border-collapse:collapse;margin:8px 0;}
              .atb-table th{background:#f1f5f9;font-weight:600;text-align:left;}
              .atb-table th,.atb-table td{padding:7px 10px;border-bottom:1px solid #e2e8f0;font-size:13px;}
              .atb-list{margin:4px 0;padding-left:20px;color:#334155;}
              .atb-list li{margin:3px 0;}
              /* ---- 布局兜底：grid→block（不塌陷） ---- */
              .atb-kv{display:block;margin:0;}
              .atb-kv dt,.atb-kv__key{display:inline-block;min-width:5em;color:#64748b;font-weight:500;}
              .atb-kv dd,.atb-kv__val{display:inline;margin:0;color:#1e293b;}
              .atb-grid-2col{display:block;}
              .atb-pyramid{display:block;margin:8px 0;}
              .atb-pyramid__level{display:block;width:100%;border:1px solid #e5e9f0;border-left:4px solid #94a3b8;border-radius:6px;padding:7px 10px;margin:3px 0;background:#fff;}
              .atb-pyramid__level.target{border-left:4px solid #2563eb;background:#eff6ff;}
              .atb-pyramid__level.current{border-left:4px solid #d97706;background:#fffbeb;}
              .atb-pyramid__level.safe{border-left:4px solid #16a34a;background:#f0fdf4;}
              .atb-pyramid__badge{display:inline-block;min-width:28px;text-align:center;font-size:11px;font-weight:700;color:#1f3d7a;background:#f1f5f9;border-radius:4px;padding:2px 5px;margin-right:8px;}
              .atb-pyramid__name{font-weight:600;font-size:13px;color:#1e293b;}
              .atb-pyramid__schools,.atb-pyramid__job{font-size:11px;color:#64748b;}
              .atb-pill{display:inline-block;background:#eef2ff;color:#4a6fd4;border-radius:4px;padding:1px 7px;font-size:11px;}
              .atb-degraded{border:1px dashed #cbd5e1;border-radius:8px;padding:18px;text-align:center;color:#94a3b8;background:#f8fafc;margin:10px 0;}
              .atb-warning{color:#b91c1c;}
              .atb-ratio__value{font-size:24px;font-weight:700;color:#1e293b;}
              .atb-ratio__label{font-size:12px;color:#64748b;}
              .atb-ratio__target{font-size:13px;color:#334155;margin-top:4px;}
            }
            </style>
            """;

    /** 注入 PDF print CSS（幂等：含标记则跳过） */
    private String injectPdfCss(String html) {
        if (html == null || html.isEmpty() || html.contains("ATB_PDF_CSS")) {
            return html;
        }
        String marker = "/* ATB_PDF_CSS */";
        String css = ATB_PDF_CSS.replace("</style>", marker + "</style>");
        int headEnd = html.indexOf("</head>");
        if (headEnd >= 0) {
            return html.substring(0, headEnd) + css + html.substring(headEnd);
        }
        return html;
    }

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
        return pdfGenerator.generate(injectPdfCss(result.html()));
    }

    /**
     * 从已渲染的完整 HTML 文档生成 PDF 字节（供双端验收导出接口复用，避免二次渲染）。
     *
     * @param html BuilderRenderService.render() 产出的完整 HTML 文档
     * @return PDF 字节数组
     */
    public byte[] exportPdf(String html) {
        return pdfGenerator.generate(injectPdfCss(html));
    }
}
