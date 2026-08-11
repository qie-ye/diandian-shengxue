package com.fkw.common.security;

import java.lang.annotation.*;

/**
 * 标记需要登录的接口（扩展用途，预留）。
 *
 * <p>当前阶段通过 AdminAuthFilter 统一拦截 /api/admin/** 路径，
 * 后续可结合此注解做更细粒度的权限控制。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface LoginRequired {
}
