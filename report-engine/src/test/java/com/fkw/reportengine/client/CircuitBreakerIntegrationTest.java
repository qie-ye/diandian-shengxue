package com.fkw.reportengine.client;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.reactor.circuitbreaker.operator.CircuitBreakerOperator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("CircuitBreaker 熔断器")
class CircuitBreakerIntegrationTest {

    private static final CircuitBreakerConfig fastConfig = CircuitBreakerConfig.custom()
            .failureRateThreshold(50)
            .waitDurationInOpenState(Duration.ofSeconds(2))
            .slidingWindowSize(4)
            .minimumNumberOfCalls(2)
            .permittedNumberOfCallsInHalfOpenState(2)
            .build();

    private static void triggerOpen(CircuitBreaker cb, int failures) {
        for (int i = 0; i < failures; i++) {
            if (!cb.tryAcquirePermission()) break;
            cb.onError(0, TimeUnit.NANOSECONDS, new RuntimeException("simulated failure"));
        }
    }

    // ========== 状态机 ==========

    @Test
    @DisplayName("连续失败后熔断器打开")
    void shouldOpenAfterConsecutiveFailures() {
        CircuitBreaker cb = CircuitBreaker.of("test", fastConfig);

        triggerOpen(cb, 5);

        assertFalse(cb.tryAcquirePermission(),
                "5次失败(slidingWindow=4,minCalls=2,threshold=50)应触发熔断");
    }

    @Test
    @DisplayName("熔断器打开后tryAcquirePermission返回false")
    void shouldDenyPermissionWhenOpen() {
        CircuitBreaker cb = CircuitBreaker.of("test", fastConfig);

        triggerOpen(cb, 5);

        assertFalse(cb.tryAcquirePermission(),
                "熔断器打开后应拒绝");
    }

    @Test
    @DisplayName("成功后熔断器保持关闭")
    void shouldStayClosedAfterSuccess() {
        CircuitBreaker cb = CircuitBreaker.of("test", fastConfig);

        cb.acquirePermission();
        cb.onSuccess(0, TimeUnit.NANOSECONDS);

        assertTrue(cb.tryAcquirePermission(),
                "成功后CB应保持关闭");
    }

    // ========== Mono 链 CB 算子 ==========

    @Test
    @DisplayName("Mono链中CB计数失败, 打开后对Mono生效")
    void shouldBlockMonoWhenCbOpen() {
        CircuitBreaker cb = CircuitBreaker.of("test", fastConfig);

        Supplier<Mono<String>> failingSupplier = () ->
                Mono.<String>error(new RuntimeException("HTTP 500"))
                        .transformDeferred(CircuitBreakerOperator.of(cb));

        for (int i = 0; i < 4; i++) {
            failingSupplier.get()
                    .onErrorResume(e -> Mono.just("fallback"))
                    .block();
        }

        String result = failingSupplier.get()
                .onErrorResume(CallNotPermittedException.class,
                        e -> Mono.just("cb-rejected"))
                .onErrorResume(e -> Mono.just("error"))
                .block();

        assertEquals("cb-rejected", result,
                "CB打开后Mono应被拒绝");
    }

    @Test
    @DisplayName("onErrorResume在CB后正确处理CallNotPermittedException")
    void shouldDistinguishCbOpenFromActualError() {
        CircuitBreaker cb = CircuitBreaker.of("test", fastConfig);

        Supplier<Mono<String>> failingSupplier = () ->
                Mono.<String>error(new RuntimeException("error"))
                        .transformDeferred(CircuitBreakerOperator.of(cb));

        for (int i = 0; i < 5; i++) {
            failingSupplier.get()
                    .onErrorResume(e -> Mono.just("x"))
                    .block();
        }

        StepVerifier.create(failingSupplier.get()
                .onErrorResume(CallNotPermittedException.class,
                        e -> Mono.just("cb-rejected"))
                .onErrorResume(e -> Mono.just("actual-error")))
                .expectNext("cb-rejected")
                .verifyComplete();
    }

    @Test
    @DisplayName("成功后CB恢复, Mono正常放行")
    void shouldAllowMonoAfterCbClosed() {
        CircuitBreaker cb = CircuitBreaker.of("test", fastConfig);

        Mono<String> successMono = Mono.just("ok")
                .transformDeferred(CircuitBreakerOperator.of(cb));

        StepVerifier.create(successMono)
                .expectNext("ok")
                .verifyComplete();

        assertTrue(cb.tryAcquirePermission(),
                "成功后CB应保持关闭");
    }

    // ========== 降级模式 ==========

    @Test
    @DisplayName("deduct: CB打开时降级返回true放行")
    void shouldFallbackToTrueWhenCbOpen() {
        CircuitBreaker cb = CircuitBreaker.of("test", fastConfig);

        triggerOpen(cb, 5);

        Boolean result = Mono.<Boolean>error(new RuntimeException("deduct error"))
                .transformDeferred(CircuitBreakerOperator.of(cb))
                .onErrorResume(CallNotPermittedException.class,
                        e -> Mono.just(true))
                .onErrorResume(e -> Mono.just(false))
                .block();

        assertTrue(result, "CB打开时deduct应降级返回true放行");
    }

    @Test
    @DisplayName("deduct: CB关闭时正常错误降级返回false")
    void shouldFallbackToFalseOnActualError() {
        CircuitBreaker cb = CircuitBreaker.of("test", fastConfig);

        Boolean result = Mono.<Boolean>error(new RuntimeException("deduct error"))
                .transformDeferred(CircuitBreakerOperator.of(cb))
                .onErrorResume(CallNotPermittedException.class,
                        e -> Mono.just(true))
                .onErrorResume(e -> Mono.just(false))
                .block();

        assertFalse(result, "CB关闭时实际错误应降级返回false");
    }

    // ========== Config ==========

    @Test
    @DisplayName("CircuitBreakerConfig参数验证")
    void shouldCreateConfigWithCorrectParams() {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .failureRateThreshold(50)
                .slidingWindowSize(4)
                .minimumNumberOfCalls(2)
                .permittedNumberOfCallsInHalfOpenState(3)
                .build();

        assertEquals(50, config.getFailureRateThreshold());
        assertEquals(4, config.getSlidingWindowSize());
        assertEquals(2, config.getMinimumNumberOfCalls());
        assertEquals(3, config.getPermittedNumberOfCallsInHalfOpenState());
    }

    @Test
    @DisplayName("Resilience4jConfig: Registry + 2个CB + getter")
    void shouldCreateRegistryAndGetCircuitBreakers() {
        CircuitBreakerRegistry registry = CircuitBreakerRegistry.of(Map.of(
                "dataAssetClient", fastConfig,
                "energyBeanClient", fastConfig
        ));

        registry.circuitBreaker("dataAssetClient");
        registry.circuitBreaker("energyBeanClient");

        assertEquals(2, registry.getAllCircuitBreakers().size(),
                "应有2个CB实例");
        assertNotNull(registry.circuitBreaker("dataAssetClient"));
        assertNotNull(registry.circuitBreaker("energyBeanClient"));
    }
}
