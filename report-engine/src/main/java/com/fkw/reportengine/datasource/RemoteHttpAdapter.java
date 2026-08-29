package com.fkw.reportengine.datasource;

import com.fkw.common.DataAssetException;
import com.fkw.reportengine.client.DataAssetClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * REMOTE数据源适配器
 *
 * 通过HTTP调用data-asset服务获取远程数据。
 * 使用WebClient响应式调用，返回Mono&lt;Map&gt;避免阻塞Netty线程。
 *
 * 约定: 始终将结果包裹在 resultKey 下返回单键 Map，与 SqlLocalAdapter/BuiltinFunctionAdapter 一致。
 *
 * 超时配置: connect=5s, read=10s（application.yml）
 * 降级策略: 超时/失败 → 返回空Map → 模板用 ?? 判断缺失
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RemoteHttpAdapter implements DataSourceAdapter {

    private final DataAssetClient dataAssetClient;
    private final ProvinceControlStaticFallback provinceControlFallback;

    @Override
    public String getType() {
        return "REMOTE";
    }

    @Override
    public int getPriority() {
        return 80;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    /**
     * 执行远程HTTP数据获取
     *
     * 调用 data-asset 服务查询远程数据视图，结果包裹在 resultKey 下返回单键Map。
     * 超时或失败时降级返回空Map，模板可通过 ?? 运算符判断数据缺失。
     *
     * @param config 数据源配置，需包含 "dataView"（数据视图名称）和可选的 "resultKey"
     * @param params 请求参数，透传给data-asset服务
     * @return 包含查询结果的Mono，失败时返回空Map
     */
    @Override
    @SuppressWarnings("unchecked")
    public Mono<Map<String, Object>> fetch(Map<String, Object> config, Map<String, Object> params) {
        String dataView = (String) config.get("dataView");
        String resultKey = (String) config.getOrDefault("resultKey", "data");

        if (dataView == null || dataView.isEmpty()) {
            log.error("[REMOTE] dataView为空, config={}", config);
            return Mono.just(Collections.singletonMap(resultKey, (Object) Collections.emptyMap()));
        }

        return dataAssetClient.executeRemoteQuery(dataView, params)
            .map(result -> {
                if (result == null || result.isEmpty()) {
                    log.warn("[REMOTE] 查询返回空: dataView={}", dataView);
                    return Collections.singletonMap(resultKey, (Object) Collections.emptyMap());
                }
                // 对 recommend_majors / major_admission_history 打印首条数据结构，便于排查模板数据错位
                if ("recommend_majors".equals(dataView) || "major_admission_history".equals(dataView)) {
                    Object majorsObj = result.get("majors");
                    if (majorsObj instanceof List<?> list && !list.isEmpty()) {
                        Object first = list.get(0);
                        if (first instanceof Map<?, ?> firstMap) {
                            log.info("[REMOTE] dataView={}, resultKey={}, majors.size={}, firstKeys={}",
                                dataView, resultKey, list.size(), firstMap.keySet());
                        }
                    }
                }
                // score_weight_result 成绩权重测评：items[{subject,score,fullScore,segment}]，
                // 以 resultKey(scoreWeightResult) 原样保留；合并进前端 scores 的逻辑在
                // ReportGenerationService（按 subjectName 匹配补 full/rate/tier/segment，保留前端排名）。
                if ("score_weight_result".equals(dataView)) {
                    log.info("[REMOTE] score_weight_result 返回 items={}", result.get("items") == null ? 0
                        : (result.get("items") instanceof List<?> l ? l.size() : 0));
                    return Collections.singletonMap(resultKey, (Object) result);
                }
                log.debug("[REMOTE] 查询成功: dataView={}", dataView);
                return Collections.singletonMap(resultKey, (Object) result);
            })
            .flatMap(wrapped -> fallbackIfProvinceControlEmpty(dataView, resultKey, params, wrapped))
            .onErrorResume(e -> {
                log.warn("[REMOTE] data-asset调用失败(已降级): dataView={}, error={}", dataView, e.getMessage());
                if (isProvinceControl(dataView)) {
                    return provinceControlResult(resultKey, params);
                }
                return Mono.just(Collections.singletonMap(resultKey, (Object) Collections.emptyMap()));
            });
    }

    private static boolean isProvinceControl(String dataView) {
        return "province_control".equals(dataView);
    }

    /**
     * province_control 特殊兜底：8084 成功但 items 为空（查无数据）时，切静态源直连。
     * 其余 dataView 不受影响，原样透传。
     */
    private Mono<Map<String, Object>> fallbackIfProvinceControlEmpty(
            String dataView, String resultKey, Map<String, Object> params, Map<String, Object> wrapped) {
        if (!isProvinceControl(dataView)) {
            return Mono.just(wrapped);
        }
        Object inner = wrapped.get(resultKey);
        boolean hasItems = inner instanceof Map<?, ?> m
                && m.get("items") instanceof List<?> l && !l.isEmpty();
        if (hasItems) {
            return Mono.just(wrapped);
        }
        log.info("[REMOTE] province_control 8084 无数据，走静态源兜底: province={}",
                params == null ? null : params.get("province"));
        return provinceControlResult(resultKey, params);
    }

    /** 静态源兜底结果包裹 resultKey（fetch 始终发射，失败时 items 为空数组） */
    private Mono<Map<String, Object>> provinceControlResult(String resultKey, Map<String, Object> params) {
        Object province = params == null ? null : params.get("province");
        return provinceControlFallback.fetch(province == null ? null : String.valueOf(province))
                .map(fb -> Collections.<String, Object>singletonMap(resultKey, fb));
    }
}
