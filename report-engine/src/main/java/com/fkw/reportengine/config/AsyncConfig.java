package com.fkw.reportengine.config;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 异步线程池配置
 *
 * 线程池划分:
 * - auditExecutor:   审计日志写入 (低优先级，不阻塞主流程)
 * - generateExecutor: 报告生成 (核心线程池)
 * - pdfExecutor:      PDF渲染 (CPU密集型)
 */
@Slf4j
@Configuration
@EnableAsync
public class AsyncConfig implements AsyncConfigurer {

    private ThreadPoolTaskExecutor auditExecutorBean;
    private ThreadPoolTaskExecutor generateExecutorBean;
    private ThreadPoolTaskExecutor pdfExecutorBean;

    @PreDestroy
    public void shutdown() {
        log.info("[AsyncConfig] 开始优雅关闭线程池...");
        shutdownExecutor(auditExecutorBean, "audit");
        shutdownExecutor(generateExecutorBean, "generate");
        shutdownExecutor(pdfExecutorBean, "pdf");
        log.info("[AsyncConfig] 所有线程池已关闭");
    }

    private void shutdownExecutor(ThreadPoolTaskExecutor executor, String name) {
        if (executor == null) return;
        executor.shutdown();
        try {
            if (!executor.getThreadPoolExecutor().awaitTermination(30, TimeUnit.SECONDS)) {
                log.warn("[AsyncConfig] {}线程池未在30s内完成，强制关闭", name);
                executor.getThreadPoolExecutor().shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.getThreadPoolExecutor().shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 审计日志线程池
     * 审计日志写入不阻塞主流程，队列可以较大
     */
    @Bean("auditExecutor")
    public Executor auditExecutor() {
        auditExecutorBean = new ThreadPoolTaskExecutor();
        auditExecutorBean.setCorePoolSize(2);
        auditExecutorBean.setMaxPoolSize(8);
        auditExecutorBean.setQueueCapacity(500);
        auditExecutorBean.setThreadNamePrefix("audit-");
        auditExecutorBean.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        auditExecutorBean.setWaitForTasksToCompleteOnShutdown(true);
        auditExecutorBean.setAwaitTerminationSeconds(10);
        // 拷贝请求上下文到异步线程，保证 @Async 审计日志里能读到当前登录人（AdminContext）
        auditExecutorBean.setTaskDecorator(runnable -> {
            RequestAttributes context = RequestContextHolder.getRequestAttributes();
            return () -> {
                try {
                    if (context != null) {
                        RequestContextHolder.setRequestAttributes(context);
                    }
                    runnable.run();
                } finally {
                    RequestContextHolder.resetRequestAttributes();
                }
            };
        });
        auditExecutorBean.initialize();
        return auditExecutorBean;
    }

    /**
     * 报告生成线程池
     * 核心线程池，控制并发生成数量
     */
    @Bean("generateExecutor")
    public Executor generateExecutor() {
        generateExecutorBean = new ThreadPoolTaskExecutor();
        generateExecutorBean.setCorePoolSize(4);
        generateExecutorBean.setMaxPoolSize(8);
        generateExecutorBean.setQueueCapacity(200);
        generateExecutorBean.setThreadNamePrefix("generate-");
        generateExecutorBean.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        generateExecutorBean.setWaitForTasksToCompleteOnShutdown(true);
        generateExecutorBean.setAwaitTerminationSeconds(60);
        generateExecutorBean.initialize();
        return generateExecutorBean;
    }

    /**
     * PDF渲染线程池
     * CPU密集型任务，线程数不超过CPU核心数
     */
    @Bean("pdfExecutor")
    public Executor pdfExecutor() {
        pdfExecutorBean = new ThreadPoolTaskExecutor();
        int cpuCores = Runtime.getRuntime().availableProcessors();
        pdfExecutorBean.setCorePoolSize(Math.max(2, cpuCores));
        pdfExecutorBean.setMaxPoolSize(Math.max(4, cpuCores * 2));
        pdfExecutorBean.setQueueCapacity(100);
        pdfExecutorBean.setThreadNamePrefix("pdf-");
        pdfExecutorBean.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        pdfExecutorBean.setWaitForTasksToCompleteOnShutdown(true);
        pdfExecutorBean.setAwaitTerminationSeconds(30);
        pdfExecutorBean.initialize();
        return pdfExecutorBean;
    }

    @Override
    public Executor getAsyncExecutor() {
        return auditExecutor();
    }
}
