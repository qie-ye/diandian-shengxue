package com.fkw.reportengine.render;

/**
 * PDF 渲染器统一入口（设计 B§8）。
 *
 * <p>引擎名与 {@code t_report_template.pdf_engine} 对齐，由
 * {@link PdfRendererRegistry} 按引擎名配置驱动分发 ——
 * AGENTS.md 红线：禁止 templateCode 字面量业务分支。
 */
public interface PdfRenderer {

    /** 引擎名（openhtmltopdf / chromium），与 t_report_template.pdf_engine 对齐 */
    String engineName();

    /**
     * 将完整 HTML 渲染为 PDF 字节。
     *
     * @param html    已渲染的完整 HTML（FreeMarker 输出，含 head/style）
     * @param options 渲染选项（格式/背景/超时/页眉页脚等）
     * @return PDF 字节数组（非空；失败抛异常）
     */
    byte[] render(String html, PdfRenderOptions options);
}
