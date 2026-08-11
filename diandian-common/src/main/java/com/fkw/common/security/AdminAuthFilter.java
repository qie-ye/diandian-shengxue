package com.fkw.common.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 管理后台 JWT 鉴权过滤器
 *
 * <p>拦截 /api/admin/** 路径，校验 Authorization: Bearer &lt;token&gt; 头。
 * 放行 /api/admin/auth/login 登录接口。
 * 校验通过后将 userId/username 写入 request attribute 供下游使用。
 *
 * <p>@Order(1) 确保在 InternalTokenFilter 之前执行。
 */
@Slf4j
@Component
@Order(1)
public class AdminAuthFilter implements Filter {

    /** 需要鉴权的路径前缀 */
    private static final String ADMIN_PATH_PREFIX = "/api/admin";
    /** 放行的登录接口路径 */
    private static final String LOGIN_PATH = "/api/admin/auth/login";

    /** Request attribute key: 当前登录用户ID */
    public static final String ATTR_USER_ID = "admin_userId";
    /** Request attribute key: 当前登录用户名 */
    public static final String ATTR_USERNAME = "admin_username";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse res = (HttpServletResponse) response;
        String path = req.getRequestURI();

        // 只拦截 /api/admin 路径
        if (!path.startsWith(ADMIN_PATH_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }

        // 放行登录接口
        if (path.startsWith(LOGIN_PATH)) {
            chain.doFilter(request, response);
            return;
        }

        // 提取 Token
        String token = extractToken(req);
        if (token == null) {
            log.warn("[AdminAuth] 缺少Token: path={}, from={}", path, req.getRemoteAddr());
            sendUnauthorized(res, 10404, "未登录，请先登录");
            return;
        }

        // 校验 Token
        Claims claims = JwtUtils.parseToken(token);
        if (claims == null) {
            // 区分过期 vs 无效
            if (JwtUtils.isExpired(token)) {
                sendUnauthorized(res, 10405, "Token已过期，请重新登录");
            } else {
                sendUnauthorized(res, 10404, "Token无效");
            }
            return;
        }

        // 注入用户信息到 request attribute
        try {
            Long userId = Long.valueOf(claims.getSubject());
            String username = claims.get("username", String.class);
            req.setAttribute(ATTR_USER_ID, userId);
            req.setAttribute(ATTR_USERNAME, username);
        } catch (NumberFormatException e) {
            log.warn("[AdminAuth] Token中userId格式非法: {}", claims.getSubject());
            sendUnauthorized(res, 10404, "Token格式非法");
            return;
        }

        log.debug("[AdminAuth] 鉴权通过: user={}, path={}", claims.getSubject(), path);
        chain.doFilter(request, response);
    }

    /**
     * 从请求中提取 JWT Token
     */
    private String extractToken(HttpServletRequest request) {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        return null;
    }

    private void sendUnauthorized(HttpServletResponse res, int code, String message) throws IOException {
        res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        res.setContentType("application/json;charset=UTF-8");
        res.getWriter().write(
            String.format("{\"code\":%d,\"message\":\"%s\",\"success\":false}", code, message)
        );
    }

    @Override
    public void init(FilterConfig filterConfig) {}

    @Override
    public void destroy() {}
}
