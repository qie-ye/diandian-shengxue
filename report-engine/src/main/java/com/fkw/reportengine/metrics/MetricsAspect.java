package com.fkw.reportengine.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 自动指标埋点 AOP
 * 
 * 拦截关键方法，自动记录：
 * - API调用次数 + 耗时
 * - 服务方法调用次数 + 耗时
 * - 异常计数
 * 
 * 无需手动修改业务代码，通过AOP自动收集。
 */
@Slf4j
@Aspect
@Component
public class MetricsAspect {

    private final MeterRegistry registry;

    public MetricsAspect(MeterRegistry registry) {
        this.registry = registry;
    }

    /**
     * 拦截所有Controller API方法
     */
    @Around("execution(* com.fkw.reportengine.controller.*.*(..))")
    public Object aroundApiCall(ProceedingJoinPoint pjp) throws Throwable {
        String className = pjp.getTarget().getClass().getSimpleName();
        String methodName = pjp.getSignature().getName();
        String apiName = className + "." + methodName;

        long start = System.currentTimeMillis();
        try {
            Object result = pjp.proceed();
            // 成功计数
            Counter.builder("report.api.calls")
                .tag("api", apiName)
                .tag("status", "success")
                .register(registry)
                .increment();
            return result;
        } catch (Exception e) {
            // 失败计数
            Counter.builder("report.api.calls")
                .tag("api", apiName)
                .tag("status", "error")
                .tag("error", e.getClass().getSimpleName())
                .register(registry)
                .increment();
            throw e;
        } finally {
            long duration = System.currentTimeMillis() - start;
            Timer.builder("report.api.duration")
                .tag("api", apiName)
                .register(registry)
                .record(duration, TimeUnit.MILLISECONDS);
        }
    }

    /**
     * 拦截Service层关键方法
     */
    @Around("execution(* com.fkw.reportengine.service.*.*(..))")
    public Object aroundServiceCall(ProceedingJoinPoint pjp) throws Throwable {
        String serviceName = pjp.getTarget().getClass().getSimpleName();
        String methodName = pjp.getSignature().getName();

        long start = System.currentTimeMillis();
        try {
            return pjp.proceed();
        } finally {
            long duration = System.currentTimeMillis() - start;
            // 只记录耗时>100ms的慢调用
            if (duration > 100) {
                Timer.builder("report.service.slow.calls")
                    .tag("service", serviceName)
                    .tag("method", methodName)
                    .register(registry)
                    .record(duration, TimeUnit.MILLISECONDS);
                log.warn("[SlowCall] {}.{} 耗时 {}ms", serviceName, methodName, duration);
            }
        }
    }

    /**
     * 拦截异常抛出，记录异常计数
     */
    @AfterThrowing(
        pointcut = "execution(* com.fkw.reportengine..*(..))",
        throwing = "ex"
    )
    public void afterThrowing(Exception ex) {
        String exceptionName = ex.getClass().getSimpleName();
        Counter.builder("report.exceptions.total")
            .tag("type", exceptionName)
            .register(registry)
            .increment();
    }
}
