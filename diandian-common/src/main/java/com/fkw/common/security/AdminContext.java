package com.fkw.common.security;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * 从当前请求上下文中获取登录用户信息
 *
 * <p>依赖 AdminAuthFilter 在 request attribute 中注入的 userId/username。
 * 未登录时返回 null。
 */
public final class AdminContext {

    private AdminContext() {}

    /**
     * 获取当前登录用户 ID
     */
    public static Long getCurrentUserId() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs == null) return null;
        Object val = attrs.getAttribute(AdminAuthFilter.ATTR_USER_ID, RequestAttributes.SCOPE_REQUEST);
        return val instanceof Long ? (Long) val : null;
    }

    /**
     * 获取当前登录用户名
     */
    public static String getCurrentUsername() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs == null) return null;
        Object val = attrs.getAttribute(AdminAuthFilter.ATTR_USERNAME, RequestAttributes.SCOPE_REQUEST);
        return val instanceof String ? (String) val : null;
    }
}
