package com.fkw.reportengine.client;

import com.fkw.common.ApiResponse;
import com.fkw.common.DataAssetException;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class DataAssetClient {

    private final WebClient webClient;
    private final int timeout;
    private final String expectApiVersion;
    private final CircuitBreaker circuitBreaker;

    public DataAssetClient(WebClient.Builder builder,
            @Value("${fkw.services.data-asset.url:http://localhost:8081}") String baseUrl,
            @Value("${fkw.services.data-asset.timeout:10000}") int timeout,
            @Value("${fkw.services.data-asset.api-version:1.0}") String apiVersion,
            CircuitBreakerRegistry cbRegistry) {
        this.timeout = timeout;
        this.expectApiVersion = apiVersion;
        this.circuitBreaker = cbRegistry.circuitBreaker("dataAssetClient");
        this.webClient = builder
            .baseUrl(baseUrl)
            .defaultHeader("Accept-Version", apiVersion)
            .filter((request, next) -> {
                String traceId = MDC.get("traceId");
                if (traceId != null) {
                    request = ClientRequest.from(request).header("X-Trace-Id", traceId).build();
                }
                return next.exchange(request);
            })
            .build();
    }

    public Mono<Map<String, Object>> executeRemoteQuery(String dataView, Map<String, Object> params) {
        return webClient.post()
            .uri("/api/da/execute-query")
            .bodyValue(Map.of("dataView", dataView, "params", params))
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map<String, Object>>>() {})
            .doOnNext(this::validateApiVersion)
            .map(resp -> {
                if (resp == null || resp.getCode() != 0) {
                    throw new DataAssetException("data-asset业务错误: view=" + dataView
                        + ", code=" + (resp != null ? resp.getCode() : "null")
                        + ", msg=" + (resp != null ? resp.getMessage() : ""));
                }
                return resp.getData() != null ? resp.getData() : Collections.<String, Object>emptyMap();
            })
            .timeout(Duration.ofMillis(timeout), Mono.error(
                new DataAssetException("data-asset查询超时: " + dataView)))
            .onErrorMap(e -> {
                if (!(e instanceof DataAssetException)) {
                    log.error("data-asset通用查询失败: view={}, error={}", dataView, e.getMessage());
                    return new DataAssetException("data-asset调用失败: " + dataView, e);
                }
                return e;
            })
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker));
    }

    public Mono<List<Map<String, Object>>> getChongWenBao(
            Integer rank, String province, String subjectType, int limit) {
        return webClient.post()
            .uri("/api/da/recommend/chong-wen-bao")
            .bodyValue(Map.of(
                "rank", rank,
                "province", province,
                "subjectType", subjectType,
                "limit", limit))
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<List<Map<String, Object>>>>() {})
            .doOnNext(this::validateApiVersion)
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout))
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .onErrorResume(e -> {
                if (e instanceof CallNotPermittedException) {
                    log.warn("[DataAssetClient] 熔断器打开, 冲稳保推荐降级");
                } else {
                    log.error("[DataAssetClient] 冲稳保推荐失败: {}", e.getMessage());
                }
                return Mono.just(Collections.emptyList());
            });
    }

    public Mono<List<Map<String, Object>>> getAdmissionScores(
            String province, List<Long> universityIds, int years) {
        return webClient.post()
            .uri("/api/da/scores")
            .bodyValue(Map.of(
                "province", province,
                "universityIds", universityIds,
                "years", years))
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<List<Map<String, Object>>>>() {})
            .doOnNext(this::validateApiVersion)
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout))
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .onErrorResume(e -> {
                if (e instanceof CallNotPermittedException) {
                    log.warn("[DataAssetClient] 熔断器打开, 录取分数查询降级");
                } else {
                    log.error("[DataAssetClient] 录取分数查询失败: {}", e.getMessage());
                }
                return Mono.just(Collections.emptyList());
            });
    }

    public Mono<Map<String, Object>> getProvinceLine(String province, Integer year, String batch) {
        return webClient.get()
            .uri(uriBuilder -> uriBuilder
                .path("/api/da/province-line")
                .queryParam("province", province)
                .queryParam("year", year)
                .queryParam("batch", batch)
                .build())
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map<String, Object>>>() {})
            .doOnNext(this::validateApiVersion)
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout))
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .onErrorResume(e -> {
                if (e instanceof CallNotPermittedException) {
                    log.warn("[DataAssetClient] 熔断器打开, 省控线查询降级");
                } else {
                    log.error("[DataAssetClient] 省控线查询失败: {}", e.getMessage());
                }
                return Mono.empty();
            });
    }

    public Mono<Map<String, Object>> getUniversityInfo(String universityId) {
        return webClient.get()
            .uri("/api/da/universities/{id}", universityId)
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map<String, Object>>>() {})
            .doOnNext(this::validateApiVersion)
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout))
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .onErrorResume(e -> {
                if (e instanceof CallNotPermittedException) {
                    log.warn("[DataAssetClient] 熔断器打开, 院校查询降级");
                } else {
                    log.error("[DataAssetClient] 院校查询失败: id={}, error={}", universityId, e.getMessage());
                }
                return Mono.empty();
            });
    }

    public Mono<Boolean> healthCheck() {
        return webClient.get()
            .uri("/api/da/health")
            .retrieve()
            .toBodilessEntity()
            .map(r -> r.getStatusCode().is2xxSuccessful())
            .timeout(Duration.ofSeconds(3))
            .onErrorResume(e -> Mono.just(false));
    }

    @SuppressWarnings("unchecked")
    private <T> ApiResponse<T> validateApiVersion(ApiResponse<T> response) {
        if (response == null) return null;

        Object metaObj = response.getMetadata();
        if (metaObj instanceof Map) {
            Map<String, Object> metadata = (Map<String, Object>) metaObj;
            Object actualVersion = metadata.get("apiVersion");
            if (actualVersion != null && !expectApiVersion.equals(actualVersion.toString())) {
                log.warn("[DataAssetClient] API版本不匹配: expect={}, actual={}",
                    expectApiVersion, actualVersion);
            }
        }
        return response;
    }

    public String getExpectedApiVersion() {
        return expectApiVersion;
    }
}
