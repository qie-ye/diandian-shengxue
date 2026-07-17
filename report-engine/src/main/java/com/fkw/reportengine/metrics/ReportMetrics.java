package com.fkw.reportengine.metrics;

import io.micrometer.core.instrument.*;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 报告引擎业务指标收集器
 * 
 * 自定义Metrics（对齐文档§第六层状态暴露）：
 * - report.generate.total (Counter)       : 报告生成请求总数
 * - report.generate.success (Counter)     : 生成成功数
 * - report.generate.failed (Counter)      : 生成失败数
 * - report.generate.duration (Timer)      : 生成耗时分布
 * - report.ai.token.used (Counter)        : AI Token消耗数
 * - report.ai.check.failed (Counter)      : AI校验失败次数
 * - report.cache.hit (Counter)            : 缓存命中次数
 * - report.cache.miss (Counter)           : 缓存未命中次数
 * - report.active.generations (Gauge)     : 当前正在生成的报告数
 * - report.pdf.size (DistributionSummary) : PDF文件大小分布
 * - report.template.loaded (Counter)      : 模板加载次数
 * - report.datasource.remote.fail (Counter): REMOTE数据源失败次数
 */
@Slf4j
@Component
public class ReportMetrics {

    private final MeterRegistry registry;

    // Gauge用原子变量
    private final AtomicInteger activeGenerations = new AtomicInteger(0);

    // === Counters ===
    private final Counter generateTotalCounter;
    private final Counter generateSuccessCounter;
    private final Counter generateFailedCounter;
    private final Counter aiTokenUsedCounter;
    private final Counter aiCheckFailedCounter;
    private final Counter cacheHitCounter;
    private final Counter cacheMissCounter;
    private final Counter templateLoadedCounter;
    private final Counter remoteDataSourceFailCounter;
    private final Counter pdfGeneratedCounter;

    // === Timers ===
    private final Timer generateDurationTimer;
    private final Timer aiCallDurationTimer;
    private final Timer pdfRenderDurationTimer;
    private final Timer dataSourceLoadTimer;

    // === DistributionSummary ===
    private final DistributionSummary pdfSizeSummary;

    public ReportMetrics(MeterRegistry registry) {
        this.registry = registry;

        // 生成请求计数
        this.generateTotalCounter = Counter.builder("report.generate.total")
            .description("报告生成请求总数")
            .register(registry);

        this.generateSuccessCounter = Counter.builder("report.generate.success")
            .description("报告生成成功数")
            .register(registry);

        this.generateFailedCounter = Counter.builder("report.generate.failed")
            .description("报告生成失败数")
            .register(registry);

        // AI Token消耗
        this.aiTokenUsedCounter = Counter.builder("report.ai.token.used")
            .description("AI Token累计消耗数")
            .baseUnit("tokens")
            .register(registry);

        // AI校验失败
        this.aiCheckFailedCounter = Counter.builder("report.ai.check.failed")
            .description("AI校验(格式/事实)失败次数")
            .register(registry);

        // 缓存命中/未命中
        this.cacheHitCounter = Counter.builder("report.cache.hit")
            .description("模板缓存命中次数")
            .register(registry);

        this.cacheMissCounter = Counter.builder("report.cache.miss")
            .description("模板缓存未命中次数")
            .register(registry);

        // 模板加载
        this.templateLoadedCounter = Counter.builder("report.template.loaded")
            .description("模板加载次数（从DB或缓存）")
            .register(registry);

        // REMOTE数据源失败
        this.remoteDataSourceFailCounter = Counter.builder("report.datasource.remote.fail")
            .description("REMOTE数据源调用失败次数")
            .register(registry);

        // PDF生成计数
        this.pdfGeneratedCounter = Counter.builder("report.pdf.generated")
            .description("PDF生成计数")
            .register(registry);

        // 耗时分布（SLA: 50ms/100ms/200ms/500ms/1s/2s/5s/10s/30s）
        this.generateDurationTimer = Timer.builder("report.generate.duration")
            .description("报告生成端到端耗时")
            .sla(
                java.time.Duration.ofMillis(50),
                java.time.Duration.ofMillis(100),
                java.time.Duration.ofMillis(200),
                java.time.Duration.ofMillis(500),
                java.time.Duration.ofSeconds(1),
                java.time.Duration.ofSeconds(2),
                java.time.Duration.ofSeconds(5),
                java.time.Duration.ofSeconds(10),
                java.time.Duration.ofSeconds(30)
            )
            .register(registry);

        this.aiCallDurationTimer = Timer.builder("report.ai.call.duration")
            .description("AI单次调用耗时")
            .sla(
                java.time.Duration.ofMillis(500),
                java.time.Duration.ofSeconds(1),
                java.time.Duration.ofSeconds(3),
                java.time.Duration.ofSeconds(5),
                java.time.Duration.ofSeconds(10),
                java.time.Duration.ofSeconds(30)
            )
            .register(registry);

        this.pdfRenderDurationTimer = Timer.builder("report.pdf.render.duration")
            .description("PDF渲染耗时")
            .register(registry);

        this.dataSourceLoadTimer = Timer.builder("report.datasource.load.duration")
            .description("数据源加载耗时")
            .register(registry);

        // PDF大小分布
        this.pdfSizeSummary = DistributionSummary.builder("report.pdf.size")
            .description("PDF文件大小分布（KB）")
            .baseUnit("kilobytes")
            .register(registry);

        // 活跃生成数（Gauge）
        Gauge.builder("report.active.generations", activeGenerations, AtomicInteger::get)
            .description("当前正在生成的报告数")
            .register(registry);

        log.info("[ReportMetrics] 业务指标注册完成");
    }

    // ========== 生成流程指标 ==========

    /**
     * 记录生成请求
     */
    public void recordGenerateRequest() {
        generateTotalCounter.increment();
    }

    /**
     * 记录生成成功
     */
    public void recordGenerateSuccess(long durationMs) {
        generateSuccessCounter.increment();
        generateDurationTimer.record(durationMs, TimeUnit.MILLISECONDS);
    }

    /**
     * 记录生成失败
     */
    public void recordGenerateFailed() {
        generateFailedCounter.increment();
    }

    /**
     * 增加活跃生成数
     */
    public void incrementActiveGenerations() {
        activeGenerations.incrementAndGet();
    }

    /**
     * 减少活跃生成数
     */
    public void decrementActiveGenerations() {
        activeGenerations.decrementAndGet();
    }

    // ========== AI指标 ==========

    /**
     * 记录Token消耗
     */
    public void recordTokenUsage(int tokens) {
        aiTokenUsedCounter.increment(tokens);
    }

    /**
     * 记录AI校验失败
     */
    public void recordAiCheckFailed(String checkType) {
        aiCheckFailedCounter.increment();
        registry.counter("report.ai.check.failed.detail", "type", checkType).increment();
    }

    /**
     * 记录AI调用耗时
     */
    public void recordAiCallDuration(long durationMs) {
        aiCallDurationTimer.record(durationMs, TimeUnit.MILLISECONDS);
    }

    // ========== 缓存指标 ==========

    /**
     * 记录缓存命中
     */
    public void recordCacheHit(String level) {
        cacheHitCounter.increment();
        registry.counter("report.cache.hit.level", "level", level).increment();
    }

    /**
     * 记录缓存未命中
     */
    public void recordCacheMiss(String level) {
        cacheMissCounter.increment();
        registry.counter("report.cache.miss.level", "level", level).increment();
    }

    // ========== 模板指标 ==========

    /**
     * 记录模板加载
     */
    public void recordTemplateLoaded(String source) {
        templateLoadedCounter.increment();
        registry.counter("report.template.loaded.source", "source", source).increment();
    }

    // ========== 数据源指标 ==========

    /**
     * 记录数据源加载耗时
     */
    public void recordDataSourceLoad(long durationMs, String sourceType) {
        dataSourceLoadTimer.record(durationMs, TimeUnit.MILLISECONDS);
        registry.timer("report.datasource.load.duration.detail", "type", sourceType)
            .record(durationMs, TimeUnit.MILLISECONDS);
    }

    /**
     * 记录REMOTE数据源失败
     */
    public void recordRemoteDataSourceFail(String dataView) {
        remoteDataSourceFailCounter.increment();
        registry.counter("report.datasource.remote.fail.detail", "dataView", dataView).increment();
    }

    // ========== PDF指标 ==========

    /**
     * 记录PDF渲染耗时
     */
    public void recordPdfRenderDuration(long durationMs) {
        pdfRenderDurationTimer.record(durationMs, TimeUnit.MILLISECONDS);
    }

    /**
     * 记录PDF生成
     */
    public void recordPdfGenerated(int sizeKb) {
        pdfGeneratedCounter.increment();
        pdfSizeSummary.record(sizeKb);
    }
}
