package com.fkw.common;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 内部服务间调用鉴权过滤器
 * 校验 X-Internal-Token 请求头
 * 
 * 只拦截 /api/** 路径，放行 /actuator/**、/editor/** 等公开资源
 */
@Component
@Order(2)
@ConditionalOnProperty(name = "diandian.security.internal-token-filter-enabled",
                       havingValue = "true", matchIfMissing = true)
public class InternalTokenFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(InternalTokenFilter.class);
    private static final Set<String> PUBLIC_PATHS = new HashSet<>(Arrays.asList(
        "/actuator", "/swagger-ui", "/v3/api-docs", "/editor"
    ));

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse res = (HttpServletResponse) response;
        String path = req.getRequestURI();

        if (isPublicPath(path)) {
            chain.doFilter(request, response);
            return;
        }

        String token = req.getHeader("X-Internal-Token");
        if (token == null || token.isEmpty()) {
            String authHeader = req.getHeader("Authorization");
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                token = authHeader.substring(7);
            }
        }
        String expectedToken = System.getenv().getOrDefault("INTERNAL_TOKEN", "your-internal-token");

        if (expectedToken.isEmpty() || expectedToken.equals(token)) {
            chain.doFilter(request, response);
        } else {
            log.warn("[InternalTokenFilter] 无效token: path={}, from={}", path, req.getRemoteAddr());
            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            res.setContentType("application/json;charset=UTF-8");
            res.getWriter().write("{\"code\":10401,\"message\":\"invalid internal token\",\"success\":false}");
        }
    }

    private boolean isPublicPath(String path) {
        return PUBLIC_PATHS.stream().anyMatch(path::startsWith);
    }

    @Override
    public void init(FilterConfig filterConfig) {}

    @Override
    public void destroy() {}
}
