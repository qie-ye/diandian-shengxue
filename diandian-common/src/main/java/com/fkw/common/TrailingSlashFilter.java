package com.fkw.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 去除URL末尾斜杠的过滤器。
 * 
 * 当客户端请求 /api/report/status/ 时，Spring MVC 默认不匹配 @GetMapping("/status/{taskId}")，
 * 导致 NoResourceFoundException。此过滤器将末尾斜杠去除后再交给 DispatcherServlet 处理。
 * 
 * Order: HIGHEST_PRECEDENCE + 1 (紧随 TraceIdFilter 之后)
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class TrailingSlashFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        if (uri.length() > 1 && uri.endsWith("/")) {
            String strippedUri = uri.substring(0, uri.length() - 1);
            HttpServletRequest wrapped = new HttpServletRequestWrapper(request) {
                @Override
                public String getRequestURI() {
                    return strippedUri;
                }

                @Override
                public String getServletPath() {
                    return strippedUri;
                }

                @Override
                public String getPathInfo() {
                    return null;
                }
            };
            filterChain.doFilter(wrapped, response);
            return;
        }
        filterChain.doFilter(request, response);
    }
}
