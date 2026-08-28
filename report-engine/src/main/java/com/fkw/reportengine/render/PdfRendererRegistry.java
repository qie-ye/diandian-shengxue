package com.fkw.reportengine.render;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * PDF 渲染器注册表 —— 按引擎名配置驱动分发（AGENTS.md 红线：禁止 templateCode 字面量分支）。
 *
 * <p>引擎名来自 {@code t_report_template.pdf_engine}；未知引擎回退默认 openhtmltopdf 并 WARN 日志（禁静默）。
 * 未来接入 chromium 时只需注册 {@code ChromiumPdfRenderer}，无需任何调用方分支。
 */
@Slf4j
@Component
public class PdfRendererRegistry {

    /** 默认引擎（与 t_report_template.pdf_engine 默认值一致） */
    public static final String DEFAULT_ENGINE = OpenHtmlToPdfRenderer.ENGINE_NAME;

    private final Map<String, PdfRenderer> renderers;

    public PdfRendererRegistry(List<PdfRenderer> renderers) {
        this.renderers = renderers.stream()
                .collect(Collectors.toMap(PdfRenderer::engineName, Function.identity()));
        log.info("[PdfRendererRegistry] 已注册 PDF 渲染器: {}", this.renderers.keySet());
        if (!this.renderers.containsKey(DEFAULT_ENGINE)) {
            throw new IllegalStateException("缺少默认 PDF 渲染器: " + DEFAULT_ENGINE);
        }
    }

    /**
     * 按引擎名解析渲染器；未知引擎回退默认并 WARN（禁静默）。
     */
    public PdfRenderer resolve(String engineName) {
        if (engineName == null || engineName.isBlank()) {
            return renderers.get(DEFAULT_ENGINE);
        }
        PdfRenderer renderer = renderers.get(engineName);
        if (renderer == null) {
            log.warn("[PdfRendererRegistry] 未知PDF引擎 '{}'，回退默认 '{}'（当前可用: {}）",
                engineName, DEFAULT_ENGINE, renderers.keySet());
            return renderers.get(DEFAULT_ENGINE);
        }
        return renderer;
    }
}
