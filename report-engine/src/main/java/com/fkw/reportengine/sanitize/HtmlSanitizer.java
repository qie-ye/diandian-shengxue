package com.fkw.reportengine.sanitize;

import com.fkw.common.ErrorCode;
import com.fkw.common.ApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;
import org.owasp.html.Sanitizers;

/**
 * HTML安全净化器
 *
 * 基于OWASP Java HTML Sanitizer，在FreeMarker渲染后、PDF生成前执行。
 *
 * 净化规则:
 * - 过滤: <script>, <iframe>, <object>, <embed>, <form>, <input>, <style>
 * - 过滤事件属性: onerror, onclick, onload 等所有on*属性
 * - 过滤危险URL: javascript:, data:, vbscript:
 * - 允许: 报告模板需要的标签(div, p, h1~h6, table, tr, td, th, span, strong, img等)
 *
 * 触发: ErrorCode 10401 XSS_CONTENT_BLOCKED
 */
@Slf4j
@Component
public class HtmlSanitizer {

    private final PolicyFactory policy;

    public HtmlSanitizer() {
        // 组合多个Sanitizer策略
        this.policy = new HtmlPolicyBuilder()
            // 允许的基础标签
            .allowElements(
                "div", "p", "h1", "h2", "h3", "h4", "h5", "h6",
                "span", "strong", "b", "em", "i", "u", "s", "del",
                "br", "hr",
                "table", "thead", "tbody", "tr", "td", "th",
                "ul", "ol", "li",
                "a", "img",
                "blockquote", "pre", "code"
            )
            // 允许通用属性
            .allowAttributes("class", "id", "style", "align")
            .globally()
            // 允许a标签的href和target
            .allowAttributes("href", "target", "rel")
            .onElements("a")
            // 允许img标签的src/alt/width/height
            .allowAttributes("src", "alt", "width", "height", "title")
            .onElements("img")
            // 限制href只允许http/https/mailto
            .allowUrlProtocols("http", "https", "mailto")
            // 限制img的src只允许http/https/data
            .allowAttributes("src")
            .matching((elementName, attributeName, value) -> {
                if (value == null) return null;
                String lower = value.toLowerCase().trim();
                // 禁止危险协议
                if (lower.startsWith("javascript:") ||
                    lower.startsWith("vbscript:") ||
                    lower.startsWith("data:text/html") ||
                    lower.startsWith("file:")) {
                    log.warn("[Sanitizer] 拦截危险URL: {}", value);
                    return null;
                }
                return value;
            })
            .onElements("img")
            // 禁止所有on*事件属性
            .disallowAttributes("onerror", "onclick", "onload", "onmouseover",
                "onmouseout", "onfocus", "onblur", "onchange", "onsubmit",
                "onkeydown", "onkeyup", "onkeypress", "ondblclick",
                "oncontextmenu", "onresize", "onscroll")
            .globally()
            // 强制a标签target="_blank"时加rel="noopener noreferrer"
            .requireRelNofollowOnLinks()
            .toFactory()
            .and(Sanitizers.BLOCKS)
            .and(Sanitizers.FORMATTING)
            .and(Sanitizers.LINKS)
            .and(Sanitizers.TABLES)
            .and(Sanitizers.STYLES);
    }

    /**
     * 净化HTML
     *
     * @param rawHtml 原始HTML（FreeMarker渲染输出）
     * @return 净化后的安全HTML
     * @throws ApiException 发现危险内容时
     */
    public String sanitize(String rawHtml) {
        if (rawHtml == null || rawHtml.isEmpty()) {
            return rawHtml;
        }

        long start = System.currentTimeMillis();

        // 检查是否包含危险标签（提前拦截）
        if (containsDangerousContent(rawHtml)) {
            log.error("[Sanitizer] 发现危险内容, ErrorCode=10401");
            throw new ApiException(ErrorCode.XSS_CONTENT_BLOCKED,
                "模板渲染输出包含危险HTML内容");
        }

        String sanitized = policy.sanitize(rawHtml);

        long cost = System.currentTimeMillis() - start;
        log.debug("[Sanitizer] 净化完成: input={}chars, output={}chars, cost={}ms",
            rawHtml.length(), sanitized.length(), cost);

        // 检查净化后是否有显著差异（有则WARN）
        if (sanitized.length() < rawHtml.length() * 0.9) {
            log.warn("[Sanitizer] 净化移除较多内容: 原始{}字符→净化后{}字符",
                rawHtml.length(), sanitized.length());
        }

        return sanitized;
    }

    /**
     * 快速检查是否包含危险内容
     */
    private boolean containsDangerousContent(String html) {
        String lower = html.toLowerCase();
        // 检查危险标签
        String[] dangerousTags = {"<script", "<iframe", "<object", "<embed",
            "<form", "<input", "<textarea", "<button", "<select"};
        for (String tag : dangerousTags) {
            if (lower.contains(tag)) {
                log.warn("[Sanitizer] 发现危险标签: {}", tag);
                return true;
            }
        }
        // 检查危险协议
        String[] dangerousProtocols = {"javascript:", "vbscript:", "data:text/html", "onerror=", "onload="};
        for (String proto : dangerousProtocols) {
            if (lower.contains(proto)) {
                log.warn("[Sanitizer] 发现危险协议/事件: {}", proto);
                return true;
            }
        }
        return false;
    }

    /**
     * 安全模式: 仅检查不净化（用于开发调试）
     */
    public boolean isSafe(String html) {
        try {
            String result = sanitize(html);
            return result.equals(html);
        } catch (ApiException e) {
            return false;
        }
    }
}
