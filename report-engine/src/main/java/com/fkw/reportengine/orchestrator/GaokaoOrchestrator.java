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

@Slf4j
@Component
@RequiredArgsConstructor
public class GaokaoOrchestrator implements ModuleDataOrchestrator {

    private static final String MODULE_CODE = "GAOKAO";
    private static final Duration FETCH_TIMEOUT = Duration.ofSeconds(10);

    private final DataSourceAdapterRegistry adapterRegistry;
    private final DataAssetClient dataAssetClient;

    @Override
    public String getModuleCode() {
        return MODULE_CODE;
    }

    @Override
    public Mono<Map<String, Object>> orchestrate(Map<String, Object> params) {
        return Mono.zip(
                Mono.fromCallable(() -> fetchStudentProfile(params)).subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic()),
                Mono.fromCallable(() -> fetchScoreHistory(params)).subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic()),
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
            merge(merged, tuple.getT6());
            merge(merged, tuple.getT7());
            merged.put("moduleCode", MODULE_CODE);
            log.info("[GaokaoOrchestrator] 编排完成, 上下文变量数={}", merged.size());
            return merged;
        });
    }

    private void merge(Map<String, Object> target, Map<String, Object> source) {
        if (source != null) {
            target.putAll(source);
        }
    }

    private Map<String, Object> fetch(String adapterType, String function, String resultKey, Map<String, Object> params) {
        try {
            Map<String, Object> config = Map.of("function", function, "resultKey", resultKey);
            return adapterRegistry.resolve(adapterType).fetch(config, params).block(FETCH_TIMEOUT);
        } catch (Exception e) {
            log.warn("[GaokaoOrchestrator] {}查询失败(降级): {}", resultKey, e.getMessage());
            return Map.of(resultKey, function.contains("Score") ? Collections.emptyList() : Collections.emptyMap());
        }
    }

    private Map<String, Object> fetchStudentProfile(Map<String, Object> params) {
        return fetch("BUILTIN", "demoStudent", "studentProfile", params);
    }

    private Map<String, Object> fetchScoreHistory(Map<String, Object> params) {
        return fetch("BUILTIN", "demoScores", "scoreHistory", params);
    }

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