package com.fkw.reportengine.render;

import com.fkw.common.ApiException;
import com.fkw.reportengine.config.ReportProperties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("PdfGenerator")
class PdfGeneratorTest {

    private PdfGenerator generator;

    @BeforeEach
    void setUp() throws Exception {
        TemplateRenderer renderer = new TemplateRenderer();
        var props = new ReportProperties();
        props.setDevMode(true);
        var field = TemplateRenderer.class.getDeclaredField("reportProperties");
        field.setAccessible(true);
        field.set(renderer, props);
        renderer.init();
        generator = new PdfGenerator(renderer);
        generator.init();
    }

    @Test
    @DisplayName("字体加载成功 (SimSun 降级)")
    void shouldLoadSimSunFont() {
        byte[] result = generator.generate("<html><body><p>测试</p></body></html>");
        assertNotNull(result);
        assertTrue(result.length > 1000, "PDF 应有一定大小");
    }

    @Test
    @DisplayName("带 wrapper 生成 PDF")
    void shouldGenerateWithWrapper() {
        byte[] result = generator.generateWithWrapper("<p>Hello</p>", "Test");
        assertNotNull(result);
        assertTrue(result.length > 1000);
    }

    @Test
    @DisplayName("空 HTML 抛 ApiException")
    void shouldThrowOnNullHtml() {
        assertThrows(ApiException.class, () -> generator.generate(null));
    }

    @Test
    @DisplayName("HTML 预览返回模板渲染结果")
    void shouldRenderHtmlPreview() {
        String html = "<h1>${title}</h1>";
        String result = generator.generateHtmlPreview(html, Map.of("title", "报告标题"));
        assertTrue(result.contains("报告标题"));
    }

    @Test
    @DisplayName("HTML 预览渲染失败降级返回原 HTML")
    void shouldDegradeOnRenderFailure() {
        String html = "<h1>${undefined.var}</h1>";
        String result = generator.generateHtmlPreview(html, Map.of());
        assertEquals(html, result);
    }
}
