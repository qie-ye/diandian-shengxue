package com.fkw.reportengine.datasource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * province_control 静态源兜底 — data-asset(8084) 失败或 items 为空时，直连掌上高考静态数据。
 *
 * <p>来源: https://static-data.gaokao.cn/www/2.0/proprovince/{省份代码}/pro.json
 * （省份代码为行政区划前两位，如 河北=13；完整 6 位区划码该站不识别）。
 * 响应结构: {@code {code:"0000", data:{ 年份: { t_科类组: [ {type,type_name,batch,batch_name,score,score_section,diff,...} ] } }}}
 *
 * <p>转换为与 8084 dataView=province_control 相同的 items 形状:
 * {@code items[{batch,batchName,year,score,rank,scoreSection,diff}]}，另带 {@code typeName}
 * （物理类/历史类，8084 无此字段；位次取 score_section，与 8084 的 rank=scoreSection 约定一致，
 * 不用站点的 rank 字段——那是另一口径）。
 *
 * <p>覆盖范围: 仅省控线/特控线可兜。province_rule（填报配额）为库内数据，第三方源没有，
 * 其兜底仍是 score_rank.provinceRule（档案省份），与本类无关。
 *
 * <p>超时 4 秒；按省份代码做 10 分钟短缓存（静态数据按年更新，负结果一并缓存避免反复打外网）。
 */
@Slf4j
@Component
public class ProvinceControlStaticFallback {

    private static final String STATIC_URL = "https://static-data.gaokao.cn/www/2.0/proprovince/{code}/pro.json";

    private static final Duration TIMEOUT = Duration.ofSeconds(4);

    /** 省份名（标准化后）→ 行政区划两位代码，覆盖 31 个省级行政区 */
    private static final Map<String, String> PROVINCE_CODES = Map.ofEntries(
            Map.entry("北京", "11"), Map.entry("天津", "12"), Map.entry("河北", "13"),
            Map.entry("山西", "14"), Map.entry("内蒙古", "15"), Map.entry("辽宁", "21"),
            Map.entry("吉林", "22"), Map.entry("黑龙江", "23"), Map.entry("上海", "31"),
            Map.entry("江苏", "32"), Map.entry("浙江", "33"), Map.entry("安徽", "34"),
            Map.entry("福建", "35"), Map.entry("江西", "36"), Map.entry("山东", "37"),
            Map.entry("河南", "41"), Map.entry("湖北", "42"), Map.entry("湖南", "43"),
            Map.entry("广东", "44"), Map.entry("广西", "45"), Map.entry("海南", "46"),
            Map.entry("重庆", "50"), Map.entry("四川", "51"), Map.entry("贵州", "52"),
            Map.entry("云南", "53"), Map.entry("西藏", "54"), Map.entry("陕西", "61"),
            Map.entry("甘肃", "62"), Map.entry("青海", "63"), Map.entry("宁夏", "64"),
            Map.entry("新疆", "65"));

    private final WebClient webClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 按省份代码缓存结果 Mono（.cache() 共享在途请求与结果，含空结果） */
    private final Cache<String, Mono<Map<String, Object>>> cache = Caffeine.newBuilder()
            .maximumSize(64)
            .expireAfterWrite(10, TimeUnit.MINUTES)
            .build();

    public ProvinceControlStaticFallback(WebClient.Builder builder) {
        this.webClient = builder.build();
    }

    /**
     * 按省份名取省控线（兜底入口）。
     *
     * @param province 报告页省份名（如「河北」「河北省」）
     * @return 始终发射：成功为 {@code {items:[...]}}，省份未收录/解析失败/请求失败为 {@code {items:[]}}
     */
    public Mono<Map<String, Object>> fetch(String province) {
        String code = resolveProvinceCode(province);
        if (code == null) {
            log.info("[ProvinceControlFallback] 省份未收录静态源映射, province={}", province);
            return Mono.just(emptyResult());
        }
        return cache.get(code, c -> fetchRemote(c).cache());
    }

    private Mono<Map<String, Object>> fetchRemote(String code) {
        return webClient.get()
                .uri(STATIC_URL, code)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(TIMEOUT)
                .map(this::parseToItems)
                .onErrorResume(e -> {
                    log.warn("[ProvinceControlFallback] 静态源获取失败(降级为空): code={}, error={}", code, e.getMessage());
                    return Mono.just(emptyResult());
                });
    }

    /** 站点 JSON → 8084 同形 items，按年份倒序、批次升序 */
    private Map<String, Object> parseToItems(String body) {
        JsonNode root;
        try {
            root = objectMapper.readTree(body);
        } catch (Exception e) {
            log.warn("[ProvinceControlFallback] 静态源响应非 JSON: {}", e.getMessage());
            return emptyResult();
        }
        if (!"0000".equals(root.path("code").asText()) || !root.path("data").isObject()) {
            log.warn("[ProvinceControlFallback] 静态源响应异常: code={}", root.path("code").asText());
            return emptyResult();
        }
        List<Map<String, Object>> items = new ArrayList<>();
        JsonNode data = root.path("data");
        data.fields().forEachRemaining(yearEntry -> {
            String year = yearEntry.getKey();
            JsonNode groups = yearEntry.getValue();
            if (!groups.isObject()) return;
            groups.fields().forEachRemaining(groupEntry -> {
                JsonNode arr = groupEntry.getValue();
                if (!arr.isArray()) return;
                arr.forEach(node -> {
                    if (!node.isObject()) return;
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("batch", text(node, "batch"));
                    item.put("batchName", text(node, "batch_name"));
                    item.put("typeName", text(node, "type_name"));
                    item.put("year", textOr(node, "year", year));
                    item.put("score", text(node, "score"));
                    // 位次线: 8084 约定 rank=scoreSection，取站点的 score_section 而非 rank 字段
                    item.put("rank", text(node, "score_section"));
                    item.put("scoreSection", text(node, "score_section"));
                    item.put("diff", textOr(node, "diff", "--"));
                    items.add(item);
                });
            });
        });
        items.sort(Comparator
                .comparing((Map<String, Object> m) -> String.valueOf(m.get("year"))).reversed()
                .thenComparing(m -> String.valueOf(m.get("batch"))));
        log.info("[ProvinceControlFallback] 静态源解析完成: {} 条", items.size());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        return result;
    }

    private static String text(JsonNode node, String field) {
        return node.path(field).asText("");
    }

    private static String textOr(JsonNode node, String field, String def) {
        JsonNode v = node.path(field);
        return v.isMissingNode() || v.isNull() ? def : v.asText(def);
    }

    private static Map<String, Object> emptyResult() {
        return Collections.singletonMap("items", (Object) new ArrayList<>());
    }

    /** 省份名标准化后查两位代码；未收录（港澳台等）返回 null */
    public static String resolveProvinceCode(String province) {
        if (province == null || province.isBlank()) return null;
        String p = province.trim()
                .replaceAll("(壮族自治区|回族自治区|维吾尔自治区|自治区|特别行政区|省|市)$", "");
        return PROVINCE_CODES.get(p);
    }
}
