package com.fkw.reportengine.render;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Chromium 打印协议注入器（通用 @media print 覆盖层，TASK-PDF-02/03 的 chromium 侧）。
 *
 * <p>与 {@link ReportPrintCssInjector} 的差异：后者为 OpenHTMLToPDF 做 var()/grid/flex 兜底
 * （会降级现代 CSS，不适合 chromium）；本类只注入**引擎无关的通用打印协议**：
 * no-print / print-only / print-keep / print-break-before / print-break-after、
 * Collapse 展开、动画关闭、跨页重复表头、卡片防拆。
 *
 * <p>模板特定 Web UI（如 G1 的 top-nav/hero-bg）按拍板 Q2「模板打标」由模板自身加
 * {@code no-print} 类处理；本类仅兜底通用协议。注入幂等（含标记则跳过）。
 */
@Slf4j
@Component
public class ChromiumPrintCssInjector {

    private static final String MARKER = "/* CHROMIUM_PRINT_CSS */";

    private static final String PRINT_MEDIA_CSS =
        "<style>\n" + MARKER + "\n"
        // 布局归一化（非媒体作用域，任何情况都生效；仅命中 .container/.hero-bg，桌面模板零影响）。
        // hero-bg 禁用 left:50%+translateX(-50%) 居中：Chromium 打印 fit-shrink 按未变换盒子
        // 计算溢出（右缘≈1050px），会把整页等比压缩到 2/3（px 版式全部变窄）——改用 left/right+margin 居中。
        + ".container{width:100% !important;max-width:700px !important;margin:0 auto !important;padding:0 !important;}\n"
        + ".hero-bg{position:absolute !important;top:0 !important;left:0 !important;right:0 !important;"
        + "margin-left:auto !important;margin-right:auto !important;width:100% !important;max-width:700px !important;"
        + "height:330px !important;transform:none !important;}\n"
        + "@media print {\n"
        + "  .no-print{display:none !important;}\n"
        + "  .print-only{display:block !important;}\n"
        + "  .print-keep{page-break-inside:avoid;break-inside:avoid;}\n"
        + "  .print-break-before{page-break-before:always;break-before:page;}\n"
        + "  .print-break-after{page-break-after:always;break-after:page;}\n"
        + "  *,*::before,*::after{animation:none !important;transition:none !important;}\n"
        + "  .animate{opacity:1 !important;transform:none !important;}\n"
        + "  .collapse-body{display:block !important;max-height:none !important;height:auto !important;overflow:visible !important;}\n"
        // V107 折叠组件 details 化：chromium 打印对未 [open] details 用 UA content-visibility:hidden 藏内容，作者样式强制展开
        + "  details.collapse:not([open])>.collapse-body{content-visibility:visible !important;display:block !important;}\n"
        + "  details.collapse,summary.collapse-header{display:block !important;}\n"
        + "  .collapse-header{cursor:default;}\n"
        + "  .collapse-header svg{display:none !important;}\n"
        + "  thead{display:table-header-group;}\n"
        + "  tr{page-break-inside:avoid;break-inside:avoid;}\n"
        + "  .card-title,.section-title{page-break-after:avoid;break-after:avoid;}\n"
        + "}\n"
        + "</style>\n";

    /**
     * 向渲染用 HTML 注入通用打印协议（幂等）。
     *
     * @param html 已渲染的完整 HTML（FreeMarker 输出）
     * @return 注入后的 HTML；含标记或输入为空时原样返回
     */
    public String inject(String html) {
        if (html == null || html.isEmpty() || html.contains(MARKER)) {
            return html;
        }
        int headEnd = html.indexOf("</head>");
        if (headEnd >= 0) {
            return html.substring(0, headEnd) + PRINT_MEDIA_CSS + html.substring(headEnd);
        }
        int bodyEnd = html.indexOf("</body>");
        if (bodyEnd >= 0) {
            return html.substring(0, bodyEnd) + PRINT_MEDIA_CSS + html.substring(bodyEnd);
        }
        return html + PRINT_MEDIA_CSS;
    }
}
