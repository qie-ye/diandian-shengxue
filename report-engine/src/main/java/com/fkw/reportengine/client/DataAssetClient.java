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
import reactor.util.retry.Retry;

import java.io.IOException;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 数据资产服务 HTTP 客户端。
 *
 * <p>对 data-asset 微服务发起同步 HTTP 调用，封装报告引擎所需的全部数据查询接口：
 * <ul>
 *   <li><b>通用查询</b> — {@link #executeRemoteQuery}</li>
 *   <li><b>冲稳保推荐</b> — {@link #getChongWenBao}</li>
 *   <li><b>录取分数</b> — {@link #getAdmissionScores}</li>
 *   <li><b>省控线</b> — {@link #getProvinceLine}</li>
 *   <li><b>院校信息</b> — {@link #getUniversityInfo}</li>
 *   <li><b>健康检查</b> — {@link #healthCheck}</li>
 * </ul>
 *
 * <h3>容错机制</h3>
 * <ul>
 *   <li><b>熔断器</b> — 基于 Resilience4j CircuitBreaker，熔断器名称 {@code dataAssetClient}；
 *       熔断打开时列表类接口返回空集合，单对象接口返回 Mono.empty()</li>
 *   <li><b>超时控制</b> — 通过配置 {@code fkw.services.data-asset.timeout} 控制，默认 10000ms；
 *       通用查询超时直接抛出 DataAssetException</li>
 *   <li><b>API 版本校验</b> — 通过 {@code Accept-Version} 请求头与服务端约定版本；
 *       响应中的版本不匹配时记录 warn 日志但不阻断请求</li>
 *   <li><b>链路追踪</b> — 自动从 MDC 读取 {@code traceId} 并透传至 {@code X-Trace-Id} 请求头</li>
 * </ul>
 */
@Slf4j
@Component
public class DataAssetClient {

    /** 预配置的 WebClient 实例（含 baseUrl、API 版本头和全局 filter） */
    private final WebClient webClient;
    /** 请求超时时间（毫秒） */
    private final int timeout;
    /** 期望的 API 版本号，与服务端约定一致 */
    private final String expectApiVersion;
    /** Resilience4j 熔断器实例 */
    private final CircuitBreaker circuitBreaker;

    /**
     * 构造数据资产客户端，完成 WebClient 初始化、版本头设置与全局过滤器注册。
     *
     * @param builder    WebClient.Builder（Spring 自动注入）
     * @param baseUrl    data-asset 基础地址，默认 {@code http://localhost:8081}
     * @param timeout    请求超时毫秒数，默认 10000
     * @param apiVersion API 版本号，默认 1.0
     * @param cbRegistry Resilience4j 熔断器注册表
     */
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
            // 全局默认请求头：声明客户端期望的 API 版本
            .defaultHeader("Accept-Version", apiVersion)
            .filter((request, next) -> {
                // 全局 filter：自动注入 traceId 到请求头
                String traceId = MDC.get("traceId");
                if (traceId != null) {
                    request = ClientRequest.from(request).header("X-Trace-Id", traceId).build();
                }
                return next.exchange(request);
            })
            .build();
    }

    // ============================================================
    //  公开 API
    // ============================================================

    /**
     * 通用远程数据查询。
     *
     * <p>以 {@code dataView} + {@code params} 的形式委托 data-asset 执行数据视图查询，
     * 适用于非固定结构的动态查询场景。
     *
     * <p><b>注意：</b>此方法不走降级逻辑 —— 超时或调用失败直接抛出 {@link DataAssetException}，
     * 由上层统一异常处理器捕获。
     *
     * @param dataView 数据视图名称（对应 data-asset 中的视图定义）
     * @param params   查询参数
     * @return 查询结果 Map，业务 code != 0 时抛出 DataAssetException
     */
    public Mono<Map<String, Object>> executeRemoteQuery(String dataView, Map<String, Object> params) {
        return webClient.post()
            .uri("/api/da/execute-query")
            .bodyValue(Map.of("dataView", dataView, "params", params))
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map<String, Object>>>() {})
            .doOnNext(this::validateApiVersion)
            .map(resp -> {
                // 校验业务响应码：非 0 即为业务错误
                if (resp == null || resp.getCode() != 0) {
                    throw new DataAssetException("data-asset业务错误: view=" + dataView
                        + ", code=" + (resp != null ? resp.getCode() : "null")
                        + ", msg=" + (resp != null ? resp.getMessage() : ""));
                }
                return resp.getData() != null ? resp.getData() : Collections.<String, Object>emptyMap();
            })
            // 连接类瞬时错误重试（服务重启窗口/网络抖动），业务/超时错误不重试
            .retryWhen(Retry.backoff(2, Duration.ofMillis(300))
                .filter(e -> e instanceof IOException)
                .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
            // 超时直接包装为 DataAssetException，不走降级
            .timeout(Duration.ofMillis(timeout), Mono.error(
                new DataAssetException("data-asset查询超时: " + dataView)))
            .onErrorMap(e -> {
                // 非 DataAssetException 的异常统一包装，避免原始异常泄漏到上层
                if (!(e instanceof DataAssetException)) {
                    log.error("data-asset通用查询失败: view={}, error={}", dataView, e.getMessage());
                    return new DataAssetException("data-asset调用失败: " + dataView, e);
                }
                return e;
            })
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker));
    }

    /**
     * 查询冲稳保推荐院校列表。
     *
     * <p>根据考生位次、省份、科目类型返回"冲刺-稳妥-保底"三档推荐院校。
     *
     * <p><b>降级策略：</b>异常时返回空列表，不影响报告生成主流程。
     *
     * @param rank        考生位次
     * @param province    省份
     * @param subjectType 科目类型（物理类/历史类等）
     * @param limit       返回条数上限
     * @return 推荐院校列表的 Mono，降级时返回空列表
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
            .doOnNext(this::validateApiVersion)
            .flatMap(resp -> Mono.justOrEmpty(resp.getData()))
            .timeout(Duration.ofMillis(timeout))
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .onErrorResume(e -> {
                if (e instanceof CallNotPermittedException) {
                    log.warn("[DataAssetClient] 熔断器打开, 冲稳保推荐降级");
                } else {
                    log.error("[DataAssetClient] 冲稳保推荐失败: {}", e.getMessage());
                }
                return Mono.just(Collections.emptyList());
            })
            .defaultIfEmpty(Collections.emptyList());
    }

    /**
     * 查询院校历年录取分数。
     *
     * <p><b>降级策略：</b>异常时返回空列表。
     *
     * @param province      省份
     * @param universityIds 院校 ID 列表
     * @param years         查询近 N 年数据
     * @return 历年录取分数列表的 Mono，降级时返回空列表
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
            .doOnNext(this::validateApiVersion)
            .flatMap(resp -> Mono.justOrEmpty(resp.getData()))
            .timeout(Duration.ofMillis(timeout))
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .onErrorResume(e -> {
                if (e instanceof CallNotPermittedException) {
                    log.warn("[DataAssetClient] 熔断器打开, 录取分数查询降级");
                } else {
                    log.error("[DataAssetClient] 录取分数查询失败: {}", e.getMessage());
                }
                return Mono.just(Collections.emptyList());
            })
            .defaultIfEmpty(Collections.emptyList());
    }

    /**
     * 查询省份批次省控线。
     *
     * <p><b>降级策略：</b>异常时返回 {@code Mono.empty()}，上层据此判断省控线数据缺失。
     *
     * @param province 省份
     * @param year     年份
     * @param batch    批次（如本科批、专科批）
     * @return 省控线数据的 Mono，降级时返回 empty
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
            .doOnNext(this::validateApiVersion)
            .flatMap(resp -> Mono.justOrEmpty(resp.getData()))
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

    /**
     * 查询省份招生规则（替代 ProvinceRuleService 直查 DB）。
     *
     * <p><b>降级策略：</b>异常时返回 {@code Mono.empty()}。
     *
     * @param province 省份
     * @return 省份规则数据的 Mono，降级时返回 empty
     */
    public Mono<Map<String, Object>> getProvinceRules(String province) {
        return webClient.get()
            .uri(uriBuilder -> uriBuilder
                .path("/api/da/province-rules")
                .queryParam("province", province)
                .build())
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map<String, Object>>>() {})
            .doOnNext(this::validateApiVersion)
            .flatMap(resp -> Mono.justOrEmpty(resp.getData()))
            .timeout(Duration.ofMillis(timeout))
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .onErrorResume(e -> {
                if (e instanceof CallNotPermittedException) {
                    log.warn("[DataAssetClient] 熔断器打开, 省份规则查询降级");
                } else {
                    log.error("[DataAssetClient] 省份规则查询失败: province={}, error={}", province, e.getMessage());
                }
                return Mono.empty();
            });
    }

    /**
     * 查询院校基本信息。
     *
     * <p><b>降级策略：</b>异常时返回 {@code Mono.empty()}。
     *
     * @param universityId 院校 ID
     * @return 院校信息 Map 的 Mono，降级时返回 empty
     */
    public Mono<Map<String, Object>> getUniversityInfo(String universityId) {
        return webClient.get()
            .uri("/api/da/universities/{id}", universityId)
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<ApiResponse<Map<String, Object>>>() {})
            .doOnNext(this::validateApiVersion)
            .flatMap(resp -> Mono.justOrEmpty(resp.getData()))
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

    /**
     * data-asset 服务健康检查。
     *
     * <p>用于启动时或定时探测服务可用性。此方法不使用熔断器（健康检查本身即探测目的）。
     *
     * @return 服务是否健康（HTTP 2xx 即为健康）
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

    // ============================================================
    //  内部方法
    // ============================================================

    /**
     * 校验响应中的 API 版本号是否与客户端期望一致。
     *
     * <p>从响应的 {@code metadata.apiVersion} 字段读取服务端实际版本，
     * 与构造时注入的 {@link #expectApiVersion} 比较。不一致时记录 warn 日志，
     * 但不阻断请求 —— 版本不匹配不一定是致命错误。
     *
     * @param response 服务端返回的 ApiResponse
     * @param <T>      响应数据类型
     * @return 原样返回 response，便于链式调用
     */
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

    /**
     * 获取当前客户端期望的 API 版本号。
     *
     * @return API 版本号字符串
     */
    public String getExpectedApiVersion() {
        return expectApiVersion;
    }
}
