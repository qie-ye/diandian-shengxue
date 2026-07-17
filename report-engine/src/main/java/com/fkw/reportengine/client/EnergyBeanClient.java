package com.fkw.reportengine.client;

import com.fkw.common.ApiResponse;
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

/**
 * app-service 能量豆客户端
 *
 * 对接 app-service 已有的能量豆 API（文档 §6.3.5~6.3.6）:
 *   POST /api/energy/deduct  — 预扣
 *   POST /api/energy/refund  — 退还
 *   GET  /api/energy/balance  — 查余额
 *
 * 调用方: ReportGenerationService（生成前预扣，失败退还）
 * 超时配置: application.yml → fkw.services.app-service
 */
@Slf4j
@Component
public class EnergyBeanClient {

    private final WebClient webClient;
    private final int timeout;
    private final String internalToken;

    public EnergyBeanClient(WebClient.Builder builder,
            @Value("${fkw.services.app-service.url:http://localhost:8083}") String baseUrl,
            @Value("${fkw.services.app-service.timeout:3000}") int timeout,
            @Value("${fkw.internal.token:}") String internalToken) {
        this.timeout = timeout;
        this.internalToken = internalToken;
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
            .onErrorResume(e -> {
                log.error("[EnergyBeanClient] 查余额失败: userId={}, error={}", userId, e.getMessage());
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
            .onErrorResume(e -> {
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
            .onErrorResume(e -> {
                log.error("[EnergyBeanClient] 退点失败: userId={}, amount={}, orderId={}, error={}",
                    userId, amount, orderId, e.getMessage());
                return Mono.just(false);
            });
    }
}
