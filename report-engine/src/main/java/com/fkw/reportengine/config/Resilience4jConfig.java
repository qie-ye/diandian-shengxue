package com.fkw.reportengine.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Map;

@Slf4j
@Configuration
public class Resilience4jConfig {

    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry() {
        CircuitBreakerConfig dataAssetConfig = CircuitBreakerConfig.custom()
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .permittedNumberOfCallsInHalfOpenState(3)
                .build();

        CircuitBreakerConfig energyBeanConfig = CircuitBreakerConfig.custom()
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .permittedNumberOfCallsInHalfOpenState(3)
                .build();

        CircuitBreakerRegistry registry = CircuitBreakerRegistry.of(Map.of(
                "dataAssetClient", dataAssetConfig,
                "energyBeanClient", energyBeanConfig
        ));

        log.info("[Resilience4j] CircuitBreaker 注册完成: dataAssetClient + energyBeanClient");
        return registry;
    }

    @Bean
    public TaggedCircuitBreakerMetrics circuitBreakerMetrics(
            CircuitBreakerRegistry registry, MeterRegistry meterRegistry) {
        TaggedCircuitBreakerMetrics metrics = TaggedCircuitBreakerMetrics
                .ofCircuitBreakerRegistry(registry);
        metrics.bindTo(meterRegistry);
        log.info("[Resilience4j] Micrometer 指标已绑定");
        return metrics;
    }

    @Bean
    public HealthIndicator resilience4jHealth(CircuitBreakerRegistry registry) {
        return () -> {
            var cbs = registry.getAllCircuitBreakers();
            boolean allClosed = cbs.stream()
                    .allMatch(cb -> cb.getState() == CircuitBreaker.State.CLOSED);
            if (allClosed) {
                return Health.up()
                        .withDetail("dataAssetClient", "CLOSED")
                        .withDetail("energyBeanClient", "CLOSED")
                        .build();
            }
            Health.Builder builder = Health.down();
            cbs.forEach(cb -> builder.withDetail(cb.getName(), cb.getState().name()));
            return builder.build();
        };
    }
}
