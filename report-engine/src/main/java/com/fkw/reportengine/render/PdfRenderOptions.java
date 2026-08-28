package com.fkw.reportengine.render;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * PDF 渲染选项（对应设计 B§10）。
 *
 * <p>与引擎无关：openhtmltopdf / chromium 两路渲染器均消费此对象。
 * headerText/footerText 由 TASK-PDF-06 启用（页眉/页脚/页码），当前默认不渲染。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PdfRenderOptions {

    /** PDF 页面格式，默认 A4 */
    @Builder.Default
    private String format = "A4";

    /** 是否打印背景，默认 true */
    @Builder.Default
    private boolean printBackground = true;

    /** 是否横向，默认 false */
    @Builder.Default
    private boolean landscape = false;

    /** 渲染超时（秒），默认 30（与现有生成链路 30s 超时一致） */
    @Builder.Default
    private int timeoutSeconds = 30;

    /** 最大页数（PDF 质量检测上限），默认 60（压测后调整） */
    @Builder.Default
    private int maxPages = 60;

    /** 页眉文本（TASK-PDF-06 启用；空 = 不渲染页眉） */
    private String headerText;

    /** 页脚文本（TASK-PDF-06 启用；空 = 不渲染页脚） */
    private String footerText;

    public static PdfRenderOptions defaults() {
        return PdfRenderOptions.builder().build();
    }
}
