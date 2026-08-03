package com.fkw.reportengine.orchestrator;

import com.fkw.reportengine.client.DataAssetClient;
import com.fkw.reportengine.datasource.DataSourceAdapter;
import com.fkw.reportengine.datasource.DataSourceAdapterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 高考模块数据编排器
 *
 * 负责高考志愿分析报告所需的全量数据编排，并行获取5组数据：
 * 1. 志愿列表（REMOTE/aspiration_list）
 * 2. 冲稳保推荐（REMOTE/chong_wen_bao）
 * 3. 梯度评估（REMOTE/gradient_assessment）
 * 4. 填报策略（REMOTE/strategy_guide）
 * 5. 录取概率（REMOTE/probability_estimate）
 *
 * 编排策略:
 * - 5组数据并行获取（Mono.zip），每组独立超时10s
 * - 任意一组失败不影响整体（降级为空数据）
 * - 使用 boundedElastic 调度器执行同步 block 调用
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GaokaoOrchestrator implements ModuleDataOrchestrator {

    /** 模块编码 */
    private static final String MODULE_CODE = "GAOKAO";
    /** 单次数据获取超时时间 */
    private static final Duration FETCH_TIMEOUT = Duration.ofSeconds(10);

    private final DataSourceAdapterRegistry adapterRegistry;
    private final DataAssetClient dataAssetClient;

    @Override
    public String getModuleCode() {
        return MODULE_CODE;
    }

    /**
     * 执行高考数据编排
     *
     * 并行获取7组数据，合并为统一上下文Map。
     * 每组数据独立超时和降级，互不影响。
     *
     * @param params 请求参数（含 studentId 等）
     * @return 合并后的数据上下文Mono
     */
    @Override
    public Mono<Map<String, Object>> orchestrate(Map<String, Object> params) {
        return Mono.zip(
                Mono.fromCallable(() -> fetchAspirationList(params)).subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic()),
                Mono.fromCallable(() -> fetchChongWenBao(params)).subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic()),
                Mono.fromCallable(() -> fetchGradientAssessment(params)).subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic()),
                Mono.fromCallable(() -> fetchStrategyGuide(params)).subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic()),
                Mono.fromCallable(() -> fetchProbabilityEstimate(params)).subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic())
        ).map(tuple -> {
            Map<String, Object> merged = new HashMap<>(params);
            merge(merged, tuple.getT1());
            merge(merged, tuple.getT2());
            merge(merged, tuple.getT3());
            merge(merged, tuple.getT4());
            merge(merged, tuple.getT5());
            merged.put("moduleCode", MODULE_CODE);
            log.info("[GaokaoOrchestrator] 编排完成, 上下文变量数={}", merged.size());
            return merged;
        });
    }

    /**
     * 合并两个Map，source覆盖target中的同名key
     */
    private void merge(Map<String, Object> target, Map<String, Object> source) {
        if (source != null) {
            target.putAll(source);
        }
    }

    /**
     * 获取志愿列表（REMOTE/aspiration_list）
     * 失败时降级返回空列表
     */
    private Map<String, Object> fetchAspirationList(Map<String, Object> params) {
        try {
            DataSourceAdapter adapter = adapterRegistry.resolve("REMOTE");
            Map<String, Object> config = Map.of("dataView", "aspiration_list", "resultKey", "aspirationList");
            return adapter.fetch(config, params).block(FETCH_TIMEOUT);
        } catch (Exception e) {
            log.warn("[GaokaoOrchestrator] 志愿列表查询失败(降级): {}", e.getMessage());
            return Map.of("aspirationList", Collections.emptyList());
        }
    }

    /**
     * 获取冲稳保推荐（REMOTE/chong_wen_bao）
     * 失败时降级返回空列表
     */
    private Map<String, Object> fetchChongWenBao(Map<String, Object> params) {
        try {
            DataSourceAdapter adapter = adapterRegistry.resolve("REMOTE");
            Map<String, Object> config = Map.of("dataView", "chong_wen_bao", "resultKey", "chongWenBao");
            return adapter.fetch(config, params).block(FETCH_TIMEOUT);
        } catch (Exception e) {
            log.warn("[GaokaoOrchestrator] 冲稳保推荐查询失败(降级): {}", e.getMessage());
            return Map.of("chongWenBao", Collections.emptyList());
        }
    }

    /**
     * 获取梯度评估（REMOTE/gradient_assessment）
     * 失败时降级返回空Map
     */
    private Map<String, Object> fetchGradientAssessment(Map<String, Object> params) {
        try {
            DataSourceAdapter adapter = adapterRegistry.resolve("REMOTE");
            Map<String, Object> config = Map.of("dataView", "gradient_assessment", "resultKey", "gradientAssessment");
            return adapter.fetch(config, params).block(FETCH_TIMEOUT);
        } catch (Exception e) {
            log.warn("[GaokaoOrchestrator] 梯度评估查询失败(降级): {}", e.getMessage());
            return Map.of("gradientAssessment", Collections.emptyMap());
        }
    }

    /**
     * 获取填报策略（REMOTE/strategy_guide）
     * 失败时降级返回空Map
     */
    private Map<String, Object> fetchStrategyGuide(Map<String, Object> params) {
        try {
            DataSourceAdapter adapter = adapterRegistry.resolve("REMOTE");
            Map<String, Object> config = Map.of("dataView", "strategy_guide", "resultKey", "strategyGuide");
            return adapter.fetch(config, params).block(FETCH_TIMEOUT);
        } catch (Exception e) {
            log.warn("[GaokaoOrchestrator] 填报策略查询失败(降级): {}", e.getMessage());
            return Map.of("strategyGuide", Collections.emptyMap());
        }
    }

    /**
     * 获取录取概率预估（REMOTE/probability_estimate）
     * 失败时降级返回空Map
     */
    private Map<String, Object> fetchProbabilityEstimate(Map<String, Object> params) {
        try {
            DataSourceAdapter adapter = adapterRegistry.resolve("REMOTE");
            Map<String, Object> config = Map.of("dataView", "probability_estimate", "resultKey", "probabilityEstimate");
            return adapter.fetch(config, params).block(FETCH_TIMEOUT);
        } catch (Exception e) {
            log.warn("[GaokaoOrchestrator] 录取概率预估查询失败(降级): {}", e.getMessage());
            return Map.of("probabilityEstimate", Collections.emptyMap());
        }
    }
}
