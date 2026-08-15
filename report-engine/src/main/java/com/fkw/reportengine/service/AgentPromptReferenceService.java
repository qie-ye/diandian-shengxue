package com.fkw.reportengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.appscope.agent.AgentConfig;
import com.fkw.reportengine.entity.AgentPrompt;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.repository.AgentPromptRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 提示词对象引用分析服务 — references 接口（设计 §九 #2）。
 *
 * <p>对每个 agentCode，分析哪些模板引用了它（解析模板 agent_config），
 * 并结合 route-config（system_dict_data 同库直连，拍板 #5 修正）计算 reportId 与 online 标记。
 *
 * <p><b>性能优化（修复 30s 慢加载）</b>：list 批量场景下模板/字典/执行统计<b>只查一次</b>，
 * 再内存匹配所有 agent，避免 N+1（25 个 agent × 每次都全量重查）。
 *
 * <p>online 判定（服务端事实，前端只消费）：
 * <pre>online = routeConfig 存在 && channel=engine && 模板 status=2(已发布)</pre>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentPromptReferenceService {

    private final AgentPromptRepository promptRepository;
    private final com.fkw.reportengine.repository.TemplateRepository templateRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** route-config 字典类型 */
    private static final String ROUTE_CONFIG_DICT_TYPE = "report_route_config";

    /** 近 24h 执行统计（TASK-P3 references 叠加，可选） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.fkw.reportengine.audit.AgentExecutionStatsService executionStatsService;

    /** route-config 条目（解析自 system_dict_data） */
    private record RouteConfig(Long reportId, String templateCode, String channel, String snapshotBuilder) {}

    /** 引用模板行 */
    private record TemplateRefRow(ReportTemplate template, RouteConfig route, boolean online,
                                  long exec24hTotal, long exec24hDegraded) {}

    /** 预加载的静态数据（一次查询，多 agent 复用） */
    private record LoadedData(Map<String, RouteConfig> routeByCode,
                              Map<String, com.fkw.reportengine.audit.AgentExecutionStatsService.TemplateAgentStat> statsByCode) {}

    /**
     * 分析指定 agent 的引用模板清单。
     */
    public List<Map<String, Object>> references(String agentCode) {
        LoadedData data = loadOnce();
        List<Map<String, Object>> out = new ArrayList<>();
        for (ReportTemplate t : templateRepository.findAll()) {
            TemplateRefRow row = buildRefRow(t, agentCode, data);
            if (row != null) out.add(toMap(row));
        }
        return out;
    }

    /**
     * 当前全部 agent + 引用概览（list 用）— <b>批量优化</b>：模板/字典/统计只加载一次。
     */
    public List<Map<String, Object>> listWithReferences(String module) {
        List<AgentPrompt> prompts = module == null || module.isBlank()
                ? promptRepository.findAll() : promptRepository.findByModuleOrderByIdAsc(module);

        LoadedData data = loadOnce();
        List<ReportTemplate> templates = templateRepository.findAll();
        // 预建 agentCode → 引用行索引（一次构建，全部 agent 复用）
        Map<String, List<TemplateRefRow>> refByAgent = buildRefIndex(templates, data);

        return prompts.stream()
                .sorted((a, b) -> Long.compare(a.getId(), b.getId()))
                .map(p -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("agentCode", p.getAgentCode());
                    row.put("module", p.getModule());
                    row.put("agentName", p.getAgentName());
                    row.put("version", p.getVersion());
                    List<Map<String, Object>> refs = new ArrayList<>();
                    List<TemplateRefRow> rows = refByAgent.getOrDefault(p.getAgentCode(), List.of());
                    for (TemplateRefRow r : rows) refs.add(toMap(r));
                    row.put("references", refs);
                    return row;
                })
                .toList();
    }

    // ============================================================
    //  内部
    // ============================================================

    /** 预加载：route-config 字典（只查一次） */
    private LoadedData loadOnce() {
        Map<String, RouteConfig> routeByCode = loadRouteConfigMap();
        return new LoadedData(routeByCode, Map.of());
    }

    /** 构建 agentCode → 引用行 索引（一次遍历全部模板） */
    private Map<String, List<TemplateRefRow>> buildRefIndex(List<ReportTemplate> templates, LoadedData data) {
        Map<String, List<TemplateRefRow>> index = new LinkedHashMap<>();
        // 预取全部 agent 的 24h 统计（避免逐个查）——若 executionStatsService 存在则一次性拿到
        Map<String, Map<String, com.fkw.reportengine.audit.AgentExecutionStatsService.TemplateAgentStat>> statsByAgent = null;
        if (executionStatsService != null) {
            try {
                statsByAgent = loadStatsByAgent();
            } catch (Exception ignored) { }
        }

        for (ReportTemplate t : templates) {
            AgentConfig cfg = AgentConfig.fromJson(t.getAgentConfig());
            if (cfg == null || cfg.isEmpty()) continue;
            RouteConfig route = data.routeByCode().get(t.getTemplateCode());
            boolean online = route != null && "engine".equals(route.channel())
                    && t.getStatus() != null && t.getStatus() == 2;
            for (var spec : cfg.getAgents()) {
                String agentCode = spec.getAgentCode();
                long total = 0, degraded = 0;
                if (statsByAgent != null) {
                    var perAgent = statsByAgent.get(agentCode);
                    if (perAgent != null) {
                        var st = perAgent.get(t.getTemplateCode());
                        if (st != null) { total = st.getTotal(); degraded = st.getDegraded(); }
                    }
                }
                index.computeIfAbsent(agentCode, k -> new ArrayList<>())
                        .add(new TemplateRefRow(t, route, online, total, degraded));
            }
        }
        return index;
    }

    /** 批量加载：全部 agent × 模板 的 24h 执行统计（一次 SQL，替代 N 次单 agent 查询） */
    private Map<String, Map<String, com.fkw.reportengine.audit.AgentExecutionStatsService.TemplateAgentStat>> loadStatsByAgent() {
        Map<String, Map<String, com.fkw.reportengine.audit.AgentExecutionStatsService.TemplateAgentStat>> out = new HashMap<>();
        try {
            Map<String, List<com.fkw.reportengine.audit.AgentExecutionStatsService.TemplateAgentStat>> all =
                    executionStatsService.allTemplateAgentStats(24);
            for (var entry : all.entrySet()) {
                Map<String, com.fkw.reportengine.audit.AgentExecutionStatsService.TemplateAgentStat> perTemplate = new HashMap<>();
                for (var st : entry.getValue()) {
                    perTemplate.put(st.getTemplateCode(), st);
                }
                out.put(entry.getKey(), perTemplate);
            }
        } catch (Exception e) {
            log.warn("[AgentPromptReference] 批量执行统计加载失败(降级空): {}", e.getMessage());
        }
        return out;
    }

    /** 构建单行引用（单个 agent 场景用） */
    private TemplateRefRow buildRefRow(ReportTemplate t, String agentCode, LoadedData data) {
        AgentConfig cfg = AgentConfig.fromJson(t.getAgentConfig());
        if (cfg == null || cfg.isEmpty()) return null;
        boolean used = cfg.getAgents().stream().anyMatch(s -> agentCode.equals(s.getAgentCode()));
        if (!used) return null;
        RouteConfig route = data.routeByCode().get(t.getTemplateCode());
        boolean online = route != null && "engine".equals(route.channel())
                && t.getStatus() != null && t.getStatus() == 2;
        return new TemplateRefRow(t, route, online, 0, 0);
    }

    private Map<String, Object> toMap(TemplateRefRow r) {
        ReportTemplate t = r.template();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("templateId", t.getId());
        row.put("templateCode", t.getTemplateCode());
        row.put("templateName", t.getTemplateName());
        row.put("category", t.getCategory());
        row.put("status", t.getStatus());
        row.put("reportId", r.route() != null ? r.route().reportId() : null);
        row.put("channel", r.route() != null ? r.route().channel() : null);
        row.put("snapshotBuilder", r.route() != null ? r.route().snapshotBuilder() : null);
        row.put("online", r.online());
        row.put("exec24h", Map.of("total", r.exec24hTotal(), "degraded", r.exec24hDegraded()));
        return row;
    }

    /** 从 system_dict_data 直读 route-config 字典（同库直连） */
    private Map<String, RouteConfig> loadRouteConfigMap() {
        Map<String, RouteConfig> map = new LinkedHashMap<>();
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT label, value FROM system_dict_data " +
                "WHERE dict_type = ? AND status = 0 AND deleted = 0 ORDER BY sort ASC",
                ROUTE_CONFIG_DICT_TYPE);
            for (Map<String, Object> r : rows) {
                Object label = r.get("label");
                Object value = r.get("value");
                if (label == null || value == null) continue;
                Long reportId = Long.valueOf(label.toString());
                Map<String, Object> v = parseJson(value.toString());
                if (v == null) continue;
                String templateCode = (String) v.get("templateCode");
                if (templateCode == null) continue;
                map.put(templateCode, new RouteConfig(reportId, templateCode,
                        (String) v.getOrDefault("channel", "legacy"),
                        (String) v.get("snapshotBuilder")));
            }
        } catch (Exception e) {
            log.warn("[AgentPromptReference] route-config 读取失败（online 全部降级 false）: {}", e.getMessage());
        }
        return map;
    }

    private Map<String, Object> parseJson(String json) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = objectMapper.readValue(json, Map.class);
            return m;
        } catch (Exception e) {
            return null;
        }
    }
}
