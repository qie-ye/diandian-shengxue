package com.fkw.reportengine.client;

import com.fkw.common.ApiResponse;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.reactor.circuitbreaker.operator.CircuitBreakerOperator;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;

@Slf4j
@Component
public class EnergyBeanClient {

    private final WebClient webClient;
    private final int timeout;
    private final String internalToken;
    private final CircuitBreaker circuitBreaker;

    public EnergyBeanClient(WebClient.Builder builder,
            @Value("${fkw.services.app-service.url:http://localhost:8083}") String baseUrl,
            @Value("${fkw.services.app-service.timeout:3000}") int timeout,
            @Value("${fkw.internal.token:}") String internalToken,
            CircuitBreakerRegistry cbRegistry) {
        this.timeout = timeout;
        this.internalToken = internalToken;
        this.circuitBreaker = cbRegistry.circuitBreaker("energyBeanClient");
        this.webClient = builder
            .baseUrl(baseUrl)
            .filter((request, next) -> {
                String traceId = MDC.get("traceId");
                var req = request;
                if (traceId != null) {
                    req = ClientRequest.from(request).header("X-Trace-Id", traceId).build();
                }
                if (internalToken != null && !internalToken.isEmpty()) {
                    req = ClientRequest.from(req).header("X-Internal-Token", internalToken).build();
                }
                return next.exchange(req);
            })
            .build();
    }

    public Mono<Long> getBalance(Long userId) {
        return webClient.get()
            .uri("/api/energy/balance?userId={userId}", userId)
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<Long>>() {})
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout))
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .onErrorResume(e -> {
                if (e instanceof CallNotPermittedException) {
                    log.warn("[EnergyBeanClient] 熔断器打开, 查余额降级");
                } else {
                    log.error("[EnergyBeanClient] 查余额失败: userId={}, error={}", userId, e.getMessage());
                }
                return Mono.just(-1L);
            });
    }

    public Mono<Boolean> deduct(Long userId, Integer amount, String orderId) {
        return webClient.post()
            .uri("/api/energy/deduct")
            .bodyValue(Map.of(
                "userId", userId,
                "amount", amount,
                "orderId", orderId))
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<Boolean>>() {})
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout))
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .onErrorResume(e -> {
                if (e instanceof CallNotPermittedException) {
                    log.warn("[EnergyBeanClient] 熔断器打开, 扣点降级放行: userId={}", userId);
                    return Mono.just(true);
                }
                log.error("[EnergyBeanClient] 扣点失败: userId={}, amount={}, orderId={}, error={}",
                    userId, amount, orderId, e.getMessage());
                return Mono.just(false);
            });
    }

    public Mono<Boolean> refund(Long userId, Integer amount, String orderId) {
        return webClient.post()
            .uri("/api/energy/refund")
            .bodyValue(Map.of(
                "userId", userId,
                "amount", amount,
                "orderId", orderId))
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<Boolean>>() {})
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout))
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .onErrorResume(e -> {
                if (e instanceof CallNotPermittedException) {
                    log.warn("[EnergyBeanClient] 熔断器打开, 退点降级");
                } else {
                    log.error("[EnergyBeanClient] 退点失败: userId={}, amount={}, orderId={}, error={}",
                        userId, amount, orderId, e.getMessage());
                }
                return Mono.just(false);
            });
    }
}
