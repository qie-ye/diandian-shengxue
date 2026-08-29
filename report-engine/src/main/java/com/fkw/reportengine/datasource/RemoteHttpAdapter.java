package com.fkw.reportengine.datasource;

import com.fkw.common.DataAssetException;
import com.fkw.reportengine.client.DataAssetClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * REMOTE数据源适配器
 *
 * 通过HTTP调用data-asset服务获取远程数据。
 * 使用WebClient响应式调用，返回Mono&lt;Map&gt;避免阻塞Netty线程。
 *
 * 约定: 始终将结果包裹在 resultKey 下返回单键 Map，与 SqlLocalAdapter/BuiltinFunctionAdapter 一致。
 *
 * 超时配置: connect=5s, read=10s（application.yml）
 * 降级策略: 超时/失败 → 返回空Map → 模板用 ?? 判断缺失。
 * province_control 例外: 双源拼接 —— 8084 与静态源（ProvinceControlStaticFallback）都取，
 * 8084 行优先、静态源补缺失年份并借出科类标签，合并后截取最新三年 × 本科批/特控线。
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
            .onErrorResume(e -> {
                log.warn("[REMOTE] data-asset调用失败(已降级): dataView={}, error={}", dataView, e.getMessage());
                return Mono.just(Collections.singletonMap(resultKey, (Object) Collections.emptyMap()));
            })
            .flatMap(wrapped -> mergeProvinceControl(dataView, resultKey, params, wrapped));
    }

    private static boolean isProvinceControl(String dataView) {
        return "province_control".equals(dataView);
    }

    /**
     * province_control 双源拼接（模板 2.2「这条赛道是什么格局」卡 + AI 解读链路共用）：
     * 8084 与静态源都取，8084 行优先（分数/位次用 8084），静态源只补 8084 缺失的年份批次，
     * 并按 年份|批次|分数 匹配把静态源的科类标签(typeName)借给 8084 行（8084 无科类字段）；
     * 合并后过滤为最新三年 × 本科批/特殊类型招生控制线。
     * 其他 dataView 原样透传。8084 失败/空 items 时本方法即纯静态源兜底（fetch 始终发射，失败 items 为空数组）。
     */
    @SuppressWarnings("unchecked")
    private Mono<Map<String, Object>> mergeProvinceControl(
            String dataView, String resultKey, Map<String, Object> params, Map<String, Object> wrapped) {
        if (!isProvinceControl(dataView)) {
            return Mono.just(wrapped);
        }
        Object inner = wrapped.get(resultKey);
        Map<String, Object> base = inner instanceof Map ? (Map<String, Object>) inner : Collections.emptyMap();
        Object rawItems = base.get("items");
        List<Map<String, Object>> items8084 = rawItems instanceof List<?> l
                ? (List<Map<String, Object>>) l : Collections.emptyList();
        Object province = params == null ? null : params.get("province");
        return provinceControlFallback.fetch(province == null ? null : String.valueOf(province))
                .map(staticResult -> {
                    Object rawStatic = staticResult.get("items");
                    List<Map<String, Object>> itemsStatic = rawStatic instanceof List<?> l
                            ? (List<Map<String, Object>>) l : Collections.emptyList();
                    Map<String, Object> merged = new LinkedHashMap<>(base);
                    merged.put("items", mergeAndTrim(items8084, itemsStatic));
                    log.info("[REMOTE] province_control 双源拼接完成: 8084={}条, 静态源={}条, 输出={}条",
                            items8084.size(), itemsStatic.size(),
                            merged.get("items") instanceof List<?> l ? l.size() : 0);
                    return Collections.<String, Object>singletonMap(resultKey, merged);
                });
    }

    /** 「这条赛道是什么格局」展示三类批次：本科线(本科批)/专科线(专科批)/特控线(特殊类型招生控制线) */
    private static boolean isCoreBatch(String batchName) {
        return "本科批".equals(batchName) || "专科批".equals(batchName)
                || (batchName != null && batchName.contains("特殊类型"));
    }

    /**
     * 8084 优先拼接 + 最新三年 × 本科批/特控线过滤（public 便于单测/Runner 验证）。
     * 排序：年份倒序、批次升序、科类升序。
     */
    public static List<Map<String, Object>> mergeAndTrim(List<Map<String, Object>> items8084, List<Map<String, Object>> itemsStatic) {
        // 静态源索引: 年份|批次|分数 -> 科类（借标签用）；年份|批次 -> 行组（补年份用）
        Map<String, String> typeNameByKey = new HashMap<>();
        Map<String, List<Map<String, Object>>> staticGroups = new LinkedHashMap<>();
        for (Map<String, Object> r : itemsStatic) {
            String year = str(r.get("year"));
            String batch = str(r.get("batch"));
            if (year.isEmpty() || batch.isEmpty()) continue;
            typeNameByKey.putIfAbsent(year + "|" + batch + "|" + str(r.get("score")), str(r.get("typeName")));
            staticGroups.computeIfAbsent(year + "|" + batch, k -> new ArrayList<>()).add(r);
        }
        List<Map<String, Object>> merged = new ArrayList<>();
        Set<String> coveredGroups = new HashSet<>();
        for (Map<String, Object> m : items8084) {
            String year = str(m.get("year"));
            String batch = str(m.get("batch"));
            coveredGroups.add(year + "|" + batch);
            Map<String, Object> row = new LinkedHashMap<>(m);
            if (row.get("typeName") == null) {
                String typeName = typeNameByKey.get(year + "|" + batch + "|" + str(m.get("score")));
                if (typeName != null && !typeName.isBlank()) row.put("typeName", typeName);
            }
            merged.add(row);
        }
        for (Map.Entry<String, List<Map<String, Object>>> g : staticGroups.entrySet()) {
            if (!coveredGroups.contains(g.getKey())) {
                merged.addAll(g.getValue());
            }
        }
        // 最新三年窗口（以合并数据里的最大年份为基准）
        int maxYear = 0;
        for (Map<String, Object> r : merged) {
            maxYear = Math.max(maxYear, parseYear(r.get("year")));
        }
        List<Map<String, Object>> out = new ArrayList<>();
        if (maxYear > 0) {
            for (Map<String, Object> r : merged) {
                if (parseYear(r.get("year")) >= maxYear - (PROVINCE_CONTROL_YEARS - 1)
                        && isCoreBatch(str(r.get("batchName")))) {
                    out.add(r);
                }
            }
        }
        out.sort(Comparator
                .comparing((Map<String, Object> r) -> str(r.get("year"))).reversed()
                .thenComparing(r -> str(r.get("batch")))
                .thenComparing(r -> str(r.get("typeName"))));
        return out;
    }

    /** 省控线卡保留年份数（最新三年） */
    private static final int PROVINCE_CONTROL_YEARS = 3;

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static int parseYear(Object v) {
        String s = str(v);
        if (s.length() < 4) return 0;
        try {
            return Integer.parseInt(s.substring(0, 4));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
