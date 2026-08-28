package com.fkw.reportengine.render;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;

/**
 * Chromium 渲染安全守卫（设计 §42/§43：模板为受控执行环境）。
 *
 * <p>策略：仅放行 {@code data:/about:/blob:} 内联资源，其余外部请求一律 abort ——
 * 用户可编辑的 FreeMarker/HTML 模板不得在 PDF 渲染时访问任意外部地址/内网敏感服务。
 * 当前报告模板均自包含（内联 style/svg/无外链），本策略零副作用。
 */
public final class ChromiumSecurityGuard {

    private ChromiumSecurityGuard() {
    }

    public static void apply(Page page) {
        page.route("**/*", ChromiumSecurityGuard::handle);
    }

    private static void handle(Route route) {
        String url = route.request().url();
        if (url.startsWith("data:") || url.startsWith("about:") || url.startsWith("blob:")) {
            route.resume();
        } else {
            route.abort();
        }
    }
}
