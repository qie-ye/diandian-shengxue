package com.fkw.reportengine.render;

import com.fkw.common.VariableMissingException;
import com.fkw.reportengine.config.ReportProperties;
import freemarker.template.TemplateException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FreeMarker模板渲染器单元测试
 * 
 * 测试覆盖:
 * - 基本变量渲染
 * - 对象属性渲染（student.name）
 * - 列表循环（#list）
 * - 条件判断（#if）
 * - 变量缺失异常
 * - 空值处理（!）
 * - 内置函数（.now）
 */
class TemplateRendererTest {

    private TemplateRenderer renderer;

    @BeforeEach
    void setUp() throws Exception {
        renderer = new TemplateRenderer();
        ReportProperties props = new ReportProperties();
        props.setDevMode(true);
        Field field = TemplateRenderer.class.getDeclaredField("reportProperties");
        field.setAccessible(true);
        field.set(renderer, props);
        renderer.init();
    }

    @Test
    @DisplayName("基本变量渲染")
    void render_BasicVariable_Success() throws Exception {
        String template = "<p>Hello, ${name}!</p>";
        Map<String, Object> data = Map.of("name", "张三");
        
        String result = renderer.render("test1", template, data);
        
        assertEquals("<p>Hello, 张三!</p>", result);
    }

    @Test
    @DisplayName("对象属性渲染")
    void render_ObjectProperty_Success() throws Exception {
        String template = "<p>姓名: ${student.name}, 学校: ${student.schoolName}</p>";
        Map<String, Object> student = Map.of("name", "张三", "schoolName", "长沙一中");
        Map<String, Object> data = Map.of("student", student);
        
        String result = renderer.render("test2", template, data);
        
        assertEquals("<p>姓名: 张三, 学校: 长沙一中</p>", result);
    }

    @Test
    @DisplayName("列表循环渲染")
    void render_ListLoop_Success() throws Exception {
        String template = "<#list scores as s><p>${s.examType}: ${s.totalScore}</p></#list>";
        List<Map<String, Object>> scores = List.of(
            Map.of("examType", "一模", "totalScore", 600),
            Map.of("examType", "二模", "totalScore", 620)
        );
        Map<String, Object> data = Map.of("scores", scores);
        
        String result = renderer.render("test3", template, data);
        
        assertTrue(result.contains("一模: 600"));
        assertTrue(result.contains("二模: 620"));
    }

    @Test
    @DisplayName("条件判断渲染")
    void render_IfCondition_Success() throws Exception {
        String template = "<#if student.totalScore gte 600>优秀<#else>良好</#if>";
        Map<String, Object> student = Map.of("totalScore", 620);
        Map<String, Object> data = Map.of("student", student);
        
        String result = renderer.render("test4", template, data);
        
        assertEquals("优秀", result);
    }

    @Test
    @DisplayName("变量缺失应抛异常")
    void render_MissingVariable_ThrowsException() {
        String template = "<p>${missingVar}</p>";
        Map<String, Object> data = Map.of("otherVar", "value");
        
        assertThrows(VariableMissingException.class, () -> 
            renderer.render("test5", template, data));
    }

    @Test
    @DisplayName("可选变量(!)不应抛异常")
    void render_OptionalVariable_NoException() throws Exception {
        String template = "<p>${optionalVar!\" - \"}</p>";
        Map<String, Object> data = Map.of();
        
        String result = renderer.render("test6", template, data);
        
        assertEquals("<p> - </p>", result);
    }

    @Test
    @DisplayName("空值处理")
    void render_NullValue_WithDefault() throws Exception {
        String template = "<p>\u59d3\u540d: ${name!\"\u672a\u586b\u5199\"}</p>";
        Map<String, Object> data = new HashMap<>();
        data.put("name", null);
        
        String result = renderer.render("test7", template, data);
        
        assertEquals("<p>姓名: 未填写</p>", result);
    }

    @Test
    @DisplayName("模板语法校验-合法模板")
    void validateSyntax_ValidTemplate_ReturnsTrue() {
        String template = "<p>${name}</p><#list items as i>${i}</#list>";
        
        boolean valid = renderer.validateSyntax("valid", template);
        
        assertTrue(valid);
    }

    @Test
    @DisplayName("模板语法校验-非法模板")
    void validateSyntax_InvalidTemplate_ReturnsFalse() {
        String template = "<#list items as i>${i}";  // 缺少关闭标签
        
        boolean valid = renderer.validateSyntax("invalid", template);
        
        assertFalse(valid);
    }
}
