package com.fkw.reportengine.render;

import com.fkw.common.TemplateNotFoundException;
import com.fkw.common.VariableMissingException;
import com.fkw.reportengine.config.ReportProperties;
import freemarker.cache.StringTemplateLoader;
import freemarker.core.TemplateClassResolver;
import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.core.InvalidReferenceException;
import freemarker.template.TemplateException;
import freemarker.template.TemplateExceptionHandler;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.StringWriter;
import java.util.Map;

/**
 * FreeMarker模板渲染器
 * 
 * 安全配置（借鉴文档§6.1）:
 * - StrictUndefined: 变量缺失抛异常（非静默）
 * - SAFER_RESOLVER: 禁止 ?api 和 ?eval
 * - API_BUILTIN_ENABLED=false: 禁止访问Java API
 * - RETHROW_HANDLER: 异常向上传播
 * 
 * 开发模式: dev profile关闭模板缓存
 */
@Slf4j
@Component
public class TemplateRenderer {

    @Autowired
    private ReportProperties reportProperties;

    /** FreeMarker配置实例 */
    private Configuration freemarkerConfig;
    /** 字符串模板加载器（从数据库加载模板，非文件系统） */
    private StringTemplateLoader templateLoader;

    /**
     * 初始化FreeMarker配置
     *
     * 设置StringTemplateLoader、缓存策略（dev模式关闭缓存）、
     * 安全限制（SAFER_RESOLVER、禁用API内置函数）、异常处理等。
     */
    @PostConstruct
    public void init() {
        freemarkerConfig = new Configuration(Configuration.VERSION_2_3_34);
        
        // 使用StringTemplateLoader（从数据库加载模板）
        templateLoader = new StringTemplateLoader();
        freemarkerConfig.setTemplateLoader(templateLoader);
        
        // 开发模式关闭缓存
        boolean devMode = reportProperties.isDevMode();
        freemarkerConfig.setCacheStorage(devMode 
            ? new freemarker.cache.NullCacheStorage() 
            : new freemarker.cache.MruCacheStorage(20, 100));
        
        // 安全配置 - 严格模式
        freemarkerConfig.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        freemarkerConfig.setLogTemplateExceptions(true);
        freemarkerConfig.setWrapUncheckedExceptions(true);
        freemarkerConfig.setNewBuiltinClassResolver(TemplateClassResolver.SAFER_RESOLVER);
        freemarkerConfig.setAPIBuiltinEnabled(false);
        
        // 数值格式（避免千分位逗号）
        freemarkerConfig.setNumberFormat("computer");

        // 标签语法自动检测（官方推荐 2.3.x 也使用）：
        // 按模板第一个指令标签决定 <#...> 或 [#...]，新旧模板可共存
        freemarkerConfig.setTagSyntax(Configuration.AUTO_DETECT_TAG_SYNTAX);

        log.info("[TemplateRenderer] FreeMarker初始化完成, devMode={}", devMode);
    }

    /**
     * 渲染模板
     * 
     * @param templateName 模板名称（唯一标识）
     * @param templateSource FreeMarker模板源代码
     * @param dataModel 数据模型
     * @return 渲染后的HTML字符串
     * @throws VariableMissingException 变量缺失时
     * @throws TemplateException 模板解析/渲染错误
     */
    public String render(String templateName, String templateSource, Map<String, Object> dataModel) 
            throws IOException, TemplateException {
        
        long start = System.currentTimeMillis();
        
        try {
            // 加载模板到缓存
            templateLoader.putTemplate(templateName, templateSource);
            Template template = freemarkerConfig.getTemplate(templateName);
            
            // 渲染
            StringWriter writer = new StringWriter();
            template.process(dataModel, writer);
            
            String result = writer.toString();
            long cost = System.currentTimeMillis() - start;
            log.debug("[TemplateRenderer] 渲染完成: template={}, cost={}ms", templateName, cost);
            
            return result;
            
        } catch (TemplateException e) {
            log.error("[TemplateRenderer] FreeMarker error details: msg={}, type={}",
                e.getMessage(), e.getClass().getSimpleName());
            if (e instanceof InvalidReferenceException) {
                InvalidReferenceException ire = (InvalidReferenceException) e;
                String varName = extractMissingVariable(e.getMessage());
                String detail = "line " + ire.getLineNumber() + ", column " + ire.getColumnNumber();
                throw new VariableMissingException(varName, detail);
            }
            if (e.getMessage() != null && e.getMessage().contains("undefined")) {
                String varName = extractMissingVariable(e.getMessage());
                throw new VariableMissingException(varName);
            }
            log.error("[TemplateRenderer] 模板渲染失败: template={}, error={}", templateName, e.getMessage());
            throw e;
        }
    }

    /**
     * 渲染模板（带缓存检查）
     * 
     * @param templateId 模板ID
     * @param version 模板版本
     * @param templateSource 模板源码
     * @param dataModel 数据模型
     */
    public String renderWithCache(Long templateId, String version, String templateSource, 
            Map<String, Object> dataModel) throws IOException, TemplateException {
        String cacheKey = "template_" + templateId + "_v" + version;
        return render(cacheKey, templateSource, dataModel);
    }

    /**
     * 验证模板语法（保存时调用）
     * 注意：FreeMarker 解析失败抛 ParseException（非 IOException），必须 catch Exception
     */
    public boolean validateSyntax(String templateName, String templateSource) {
        try {
            templateLoader.putTemplate(templateName, templateSource);
            freemarkerConfig.getTemplate(templateName);
            return true;
        } catch (Exception e) {
            log.warn("[TemplateRenderer] 模板语法校验失败: {}", e.getMessage());
            return false;
        }
    }

    /**
     * 从异常消息中提取缺失的变量名（兼容中文/英文错误消息格式）
     */
    private String extractMissingVariable(String errorMessage) {
        if (errorMessage == null) return "unknown";
        // FreeMarker 英文格式: "The following has evaluated to null or missing:\n==> varName"
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("==>\\s*(\\S+)").matcher(errorMessage);
        if (m.find()) return m.group(1);
        // 兼容旧格式: "???variableName???"
        int start = errorMessage.indexOf("???");
        int end = errorMessage.indexOf("???", start + 3);
        if (start >= 0 && end > start) {
            return errorMessage.substring(start + 3, end);
        }
        return "unknown";
    }
}
