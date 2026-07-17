package com.fkw.reportengine.client;

import com.fkw.common.ApiResponse;
import com.fkw.common.DataAssetException;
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

/**
 * data-asset服务客户端（响应式WebClient）
 * 
 * 调用方: report-engine（需查询院校/分数/冲稳保数据）
 * 提供方: data-asset-service（创始人独立维护）
 * 
 * 超时配置: application.yml → fkw.services.data-asset
 * 
 * 决策说明（Q1）: 使用WebClient响应式调用，不用RestTemplate
 * 原因: AgentScope基于Project Reactor，同步RestTemplate会阻塞Netty线程
 */
@Slf4j
@Component
public class DataAssetClient {

    private final WebClient webClient;
    private final int timeout;
    private final String expectApiVersion;

    public DataAssetClient(WebClient.Builder builder,
            @Value("${fkw.services.data-asset.url:http://localhost:8081}") String baseUrl,
            @Value("${fkw.services.data-asset.timeout:10000}") int timeout,
            @Value("${fkw.services.data-asset.api-version:1.0}") String apiVersion) {
        this.timeout = timeout;
        this.expectApiVersion = apiVersion;
        this.webClient = builder
            .baseUrl(baseUrl)
            .defaultHeader("Accept-Version", apiVersion)  // Q4: 接口版本协商
            .filter((request, next) -> {
                // C2: 跨服务调用携带X-Trace-Id
                String traceId = MDC.get("traceId");
                if (traceId != null) {
                    request = ClientRequest.from(request).header("X-Trace-Id", traceId).build();
                }
                return next.exchange(request);
            })
            .build();
    }

    /**
     * 通用查询接口 —— 供REMOTE数据源适配器调用
     * data-asset根据dataView标识路由到对应查询逻辑
     */
    public Mono<Map<String, Object>> executeRemoteQuery(String dataView, Map<String, Object> params) {
        return webClient.post()
            .uri("/api/da/execute-query")
            .bodyValue(Map.of("dataView", dataView, "params", params))
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map<String, Object>>>() {})
            .doOnNext(this::validateApiVersion)  // 版本校验
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout), Mono.error(
                new DataAssetException("data-asset查询超时: " + dataView)))
            .onErrorMap(e -> {
                if (!(e instanceof DataAssetException)) {
                    log.error("data-asset通用查询失败: view={}, error={}", dataView, e.getMessage());
                    return new DataAssetException("data-asset调用失败: " + dataView, e);
                }
                return e;
            });
    }

    /**
     * 冲稳保推荐（含版本校验）
     */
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
            .doOnNext(this::validateApiVersion)  // 版本校验
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout))
            .onErrorResume(e -> {
                log.error("冲稳保推荐失败: {}", e.getMessage());
                return Mono.just(Collections.emptyList());
            });
    }

    /**
     * 查询录取分数
     */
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
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout))
            .onErrorResume(e -> {
                log.error("录取分数查询失败: {}", e.getMessage());
                return Mono.just(Collections.emptyList());
            });
    }

    /**
     * 省控线查询
     */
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
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout))
            .onErrorResume(e -> {
                log.error("省控线查询失败: {}", e.getMessage());
                return Mono.empty();
            });
    }

    /**
     * 院校信息查询
     */
    public Mono<Map<String, Object>> getUniversityInfo(String universityId) {
        return webClient.get()
            .uri("/api/da/universities/{id}", universityId)
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map<String, Object>>>() {})
            .map(ApiResponse::getData)
            .timeout(Duration.ofMillis(timeout))
            .onErrorResume(e -> {
                log.error("院校查询失败: id={}, error={}", universityId, e.getMessage());
                return Mono.empty();
            });
    }

    /**
     * 健康检查
     */
    public Mono<Boolean> healthCheck() {
        return webClient.get()
            .uri("/api/da/health")
            .retrieve()
            .toBodilessEntity()
            .map(r -> r.getStatusCode().is2xxSuccessful())
            .timeout(Duration.ofSeconds(3))
            .onErrorResume(e -> Mono.just(false));
    }

    // ========== 版本校验 ==========

    /**
     * 校验响应中的apiVersion是否与期望版本匹配
     *
     * 不匹配时记录WARN日志，不影响正常业务流程（防御性编程）
     */
    @SuppressWarnings("unchecked")
    private <T> ApiResponse<T> validateApiVersion(ApiResponse<T> response) {
        if (response == null) return null;

        // 从响应metadata中提取apiVersion
        Object metaObj = response.getMetadata();
        if (metaObj instanceof Map) {
            Map<String, Object> metadata = (Map<String, Object>) metaObj;
            Object actualVersion = metadata.get("apiVersion");
            if (actualVersion != null && !expectApiVersion.equals(actualVersion.toString())) {
                log.warn("[DataAssetClient] API版本不匹配: expect={}, actual={}, endpoint={}",
                    expectApiVersion, actualVersion, webClient.toString());
            }
        }
        return response;
    }

    /**
     * 获取期望的API版本号
     */
    public String getExpectedApiVersion() {
        return expectApiVersion;
    }
}
