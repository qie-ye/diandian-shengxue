package com.fkw.reportengine.theme;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.repository.TemplateRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 主题CSS变量注入服务
 *
 * 渲染时将t_report_theme.css_variables的键值对注入模板HTML:
 * - 替换 <!-- THEME_CSS --> 占位符
 * - 或内联到style标签中
 *
 * 支持5套预定义主题: fresh_blue / deep_navy / golden_luxury / warm_academic / minimal_white
 */
@Slf4j
@Service
public class ThemeService {

    private static final String THEME_CACHE_PREFIX = "theme:";

    private final TemplateRepository templateRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public ThemeService(TemplateRepository templateRepository,
                       StringRedisTemplate redisTemplate,
                       ObjectMapper objectMapper) {
        this.templateRepository = templateRepository;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 获取主题的CSS变量Map
     */
    @SuppressWarnings("unchecked")
    public Map<String, String> getThemeVariables(Long themeId) {
        if (themeId == null) {
            return getDefaultThemeVariables();
        }

        String cacheKey = THEME_CACHE_PREFIX + themeId;
        try {
            // L1: Redis缓存
            String cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                return objectMapper.readValue(cached, new TypeReference<Map<String, String>>() {});
            }

            // L2: 查询数据库 (简化实现，实际应查t_report_theme表)
            // 这里返回默认主题，实际生产环境应查表
            Map<String, String> vars = getDefaultThemeVariables();

            // 回写缓存
            redisTemplate.opsForValue().set(cacheKey,
                objectMapper.writeValueAsString(vars), 1, TimeUnit.HOURS);

            return vars;
        } catch (Exception e) {
            log.warn("[ThemeService] 获取主题变量失败, 使用默认: themeId={}, error={}", themeId, e.getMessage());
            return getDefaultThemeVariables();
        }
    }

    /**
     * 注入CSS变量到HTML
     *
     * @param html 原始HTML
     * @param themeId 主题ID
     * @return 注入CSS变量后的HTML
     */
    public String injectThemeCss(String html, Long themeId) {
        Map<String, String> cssVars = getThemeVariables(themeId);
        return injectThemeCss(html, cssVars);
    }

    /**
     * 注入CSS变量到HTML
     */
    public String injectThemeCss(String html, Map<String, String> cssVars) {
        if (html == null || cssVars == null || cssVars.isEmpty()) {
            return html;
        }

        // 构建CSS变量声明
        StringBuilder cssBuilder = new StringBuilder("<style>:root {");
        cssVars.forEach((key, value) -> {
            cssBuilder.append("--").append(key).append(": ").append(value).append("; ");
        });
        cssBuilder.append("}</style>");

        String themeCss = cssBuilder.toString();

        // 替换占位符或插入到<head>前
        if (html.contains("<!-- THEME_CSS -->")) {
            return html.replace("<!-- THEME_CSS -->", themeCss);
        }

        // 插入到<head>标签内
        if (html.contains("</head>")) {
            return html.replace("</head>", themeCss + "\n</head>");
        }

        // 插入到<body>前
        if (html.contains("<body>")) {
            return html.replace("<body>", themeCss + "\n<body>");
        }

        // 兜底: 插入开头
        return themeCss + "\n" + html;
    }

    /**
     * 生成默认主题CSS变量
     */
    public Map<String, String> getDefaultThemeVariables() {
        // fresh_blue 主题 (默认)
        return Map.of(
            "primary", "#2563eb",
            "primary-light", "#3b82f6",
            "accent", "#c9a96e",
            "background", "#f8fafc",
            "text-primary", "#1e293b",
            "surface", "#ffffff",
            "border", "#e2e8f0"
        );
    }

    /**
     * 清除主题缓存
     */
    public void evictThemeCache(Long themeId) {
        redisTemplate.delete(THEME_CACHE_PREFIX + themeId);
        log.info("[ThemeService] 主题缓存清除: themeId={}", themeId);
    }
}
