package com.fkw.reportengine.atb;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.datasource.DataSourceAdapter;
import com.fkw.reportengine.datasource.DataSourceAdapterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * ATB 模板数据源装配器（T5-2 架构侧，对接原则：数据一律从数据服务 8084 获取，不直连业务库）。
 *
 * <p>渲染前执行 {@code t_atb_template.data_source_config}（V82 新增列）中的 REMOTE 数据源
 * （score_rank / score_weight_result 等），经 {@link DataSourceAdapterRegistry} 调 8084 数据服务，
 * 结果合并进渲染 data（受 {@link #PROTECTED_KEYS} 保护，不覆盖核心上下文键）。
 *
 * <p>用法：AtbTemplateService.preview/export-pdf 在 render 前调用
 * {@link #assemble(String, Map)}，使 ATB 组件可读 scoreRank.provinceRankPercent 等硬数据
 * （对齐旧域 V73 范式：硬数据优先 → AI 兜底 → "暂无"）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AtbDataAssembler {

    private static final Duration REMOTE_TIMEOUT = Duration.ofSeconds(5);

    private final JdbcTemplate jdbcTemplate;
    private final DataSourceAdapterRegistry adapterRegistry;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 核心上下文键：数据源结果不覆盖（与 ReportGenerationService 对齐） */
    private static final Set<String> PROTECTED_KEYS = Set.of(
            "studentId", "userId", "level", "province", "subjectType",
            "batch", "reportTitle", "gkInfoId", "templateCode",
            "schoolName", "subjectCombination");

    /**
     * 装配模板数据源进 data。
     *
     * @param templateCode ATB 模板编码（t_atb_template）
     * @param data         渲染数据（previewData/context），被装配结果就地增强
     */
    @SuppressWarnings("unchecked")
    public void assemble(String templateCode, Map<String, Object> data) {
        if (templateCode == null || templateCode.isBlank()) {
            return;
        }
        String dsConfig;
        try {
            dsConfig = jdbcTemplate.queryForObject(
                    "SELECT data_source_config FROM t_atb_template WHERE template_code = ?",
                    String.class, templateCode);
        } catch (Exception e) {
            dsConfig = null;
        }
        if (dsConfig == null || dsConfig.isBlank()) {
            return; // 无数据源配置 = 纯 context/agent 渲染
        }
        List<Map<String, Object>> sources;
        try {
            Map<String, Object> root = objectMapper.readValue(dsConfig, Map.class);
            Object src = root.get("sources");
            if (src instanceof List<?> list) {
                sources = (List<Map<String, Object>>) list;
            } else {
                sources = List.of(root);
            }
        } catch (Exception e) {
            log.warn("[AtbDataAssembler] data_source_config 解析失败: {} error={}", templateCode, e.getMessage());
            return;
        }
        for (Map<String, Object> source : sources) {
            String type = source.get("type") == null ? "" : String.valueOf(source.get("type"));
            DataSourceAdapter adapter = adapterRegistry.resolve(type);
            if (adapter == null) {
                log.warn("[AtbDataAssembler] 适配器未找到: type={}", type);
                continue;
            }
            try {
                Map<String, Object> innerConfig = source.containsKey("config")
                        ? (Map<String, Object>) source.get("config") : source;
                Map<String, Object> result = adapter.fetch(innerConfig, data).block(REMOTE_TIMEOUT);
                if (result == null) {
                    continue;
                }
                result.forEach((k, v) -> {
                    if (!PROTECTED_KEYS.contains(k) || data.get(k) == null) {
                        data.put(k, v);
                    }
                });
            } catch (Exception e) {
                log.warn("[AtbDataAssembler] 数据源执行失败(降级跳过): template={} type={} error={}",
                        templateCode, type, e.getMessage());
            }
        }
    }
}
