package com.fkw.reportengine.render;

import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.reportengine.config.ReportProperties;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Chromium 浏览器生命周期管理（设计 B§9/§45）。
 *
 * <ul>
 *   <li>共享单例 Browser，每次请求独立 Page（设计 B§9 结构）；</li>
 *   <li>崩溃/失效检测：渲染失败时调用 {@link #invalidate()}，下一请求重建（设计 §45）；</li>
 *   <li>并发：{@link #acquire()} 信号量限制最大并发页面数（实测线上可用内存 2.35G → 默认 1）。</li>
 * </ul>
 */
@Slf4j
@Component
public class ChromiumBrowserManager {

    private final ReportProperties reportProperties;
    private final Semaphore pagePermits;

    private Playwright playwright;
    private Browser browser;
    private final Object lock = new Object();

    public ChromiumBrowserManager(ReportProperties reportProperties) {
        this.reportProperties = reportProperties;
        this.pagePermits = new Semaphore(reportProperties.getChromium().getMaxConcurrentPages());
    }

    /** 取一个页面并发许可（超时抛 PDF_GENERATE_FAILED：繁忙/稍后重试）。 */
    public void acquire() {
        int timeoutSeconds = reportProperties.getChromium().getTimeoutSeconds();
        try {
            if (!pagePermits.tryAcquire(timeoutSeconds, TimeUnit.SECONDS)) {
                throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(),
                    "Chromium 渲染并发繁忙（上限 " + reportProperties.getChromium().getMaxConcurrentPages() + "），请稍后重试");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(), "Chromium 渲染被中断");
        }
    }

    public void release() {
        pagePermits.release();
    }

    /** 取共享 Browser（懒初始化 + 崩溃重建）。 */
    public Browser browser() {
        if (!reportProperties.getChromium().isEnabled()) {
            throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(),
                "Chromium 引擎未启用（diandian.report.chromium.enabled=false）");
        }
        synchronized (lock) {
            if (browser != null && browser.isConnected()) {
                return browser;
            }
            closeQuietly();
            browser = launch();
            return browser;
        }
    }

    /** 渲染失败时调用：浏览器可能崩溃，下一请求重建。 */
    public void invalidate() {
        synchronized (lock) {
            closeQuietly();
        }
    }

    private Browser launch() {
        long start = System.currentTimeMillis();
        try {
            if (playwright == null) {
                playwright = Playwright.create();
            }
            ReportProperties.ChromiumConfig cfg = reportProperties.getChromium();
            BrowserType.LaunchOptions options = new BrowserType.LaunchOptions()
                .setHeadless(true)
                .setArgs(cfg.getArgs());
            if (cfg.getExecutablePath() != null && !cfg.getExecutablePath().isBlank()) {
                options.setExecutablePath(java.nio.file.Path.of(cfg.getExecutablePath()));
            }
            Browser b = playwright.chromium().launch(options);
            log.info("[ChromiumBrowserManager] Chromium 启动成功: {}ms, version={}",
                System.currentTimeMillis() - start, b.version());
            return b;
        } catch (Exception e) {
            closeQuietly();
            log.error("[ChromiumBrowserManager] Chromium 启动失败: {}", e.getMessage(), e);
            throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(), "Chromium 启动失败: " + e.getMessage());
        }
    }

    private void closeQuietly() {
        try {
            if (browser != null) {
                browser.close();
            }
        } catch (Exception e) {
            log.debug("[ChromiumBrowserManager] 关闭 Browser 异常(忽略): {}", e.getMessage());
        } finally {
            browser = null;
        }
    }

    @PreDestroy
    public void destroy() {
        closeQuietly();
        if (playwright != null) {
            try {
                playwright.close();
            } catch (Exception e) {
                log.debug("[ChromiumBrowserManager] 关闭 Playwright 异常(忽略): {}", e.getMessage());
            } finally {
                playwright = null;
            }
        }
    }
}
