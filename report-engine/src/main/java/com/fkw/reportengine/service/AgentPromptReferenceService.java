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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 提示词对象引用分析服务 — references 接口（设计 §九 #2）。
 *
 * <p>对每个 agentCode，分析哪些模板引用了它（解析模板 agent_config），
 * 并结合 route-config（system_dict_data 同库直连，拍板 #5 修正）计算 reportId 与 online 标记。
 *
 * <p>online 判定（服务端事实，前端只消费）：
 * <pre>online = routeConfig 存在 && channel=engine && 模板 status=2(已发布)</pre>
 * route-config 查询失败 → online 一律 false + warn（纯管理端只读，不影响生成主链路）。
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

    /** 近 24h 执行统计（TASK-P3 references 叠加） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.fkw.reportengine.audit.AgentExecutionStatsService executionStatsService;

    /** route-config 条目（解析自 system_dict_data） */
    private record RouteConfig(Long reportId, String templateCode, String channel, String snapshotBuilder) {}

    /**
     * 分析指定 agent 的引用模板清单。
     */
    public List<Map<String, Object>> references(String agentCode) {
        List<Map<String, Object>> out = new ArrayList<>();
        List<ReportTemplate> templates = templateRepository.findAll();
        Map<String, RouteConfig> routeByCode = loadRouteConfigMap();

        // 近 24h 按模板执行统计（叠加到引用行）
        Map<String, com.fkw.reportengine.audit.AgentExecutionStatsService.TemplateAgentStat> statsByCode = new LinkedHashMap<>();
        if (executionStatsService != null) {
            try {
                for (var s : executionStatsService.templateAgentStats(agentCode, 24)) {
                    statsByCode.put(s.getTemplateCode(), s);
                }
            } catch (Exception ignored) { }
        }

        for (ReportTemplate t : templates) {
            AgentConfig cfg = AgentConfig.fromJson(t.getAgentConfig());
            if (cfg == null || cfg.isEmpty()) continue;
            boolean used = cfg.getAgents().stream()
                    .anyMatch(s -> agentCode.equals(s.getAgentCode()));
            if (!used) continue;

            RouteConfig route = routeByCode.get(t.getTemplateCode());
            boolean online = route != null
                    && "engine".equals(route.channel())
                    && t.getStatus() != null && t.getStatus() == 2;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("templateId", t.getId());
            row.put("templateCode", t.getTemplateCode());
            row.put("templateName", t.getTemplateName());
            row.put("category", t.getCategory());
            row.put("status", t.getStatus());
            row.put("reportId", route != null ? route.reportId() : null);
            row.put("channel", route != null ? route.channel() : null);
            row.put("snapshotBuilder", route != null ? route.snapshotBuilder() : null);
            row.put("online", online);
            // 24h 统计（P3）
            var stat = statsByCode.get(t.getTemplateCode());
            row.put("exec24h", stat != null ? Map.of(
                    "total", stat.getTotal(), "degraded", stat.getDegraded()) : Map.of("total", 0L, "degraded", 0L));
            out.add(row);
        }
        return out;
    }

    /**
     * 当前全部 agent + 引用概览（list 用，前端展示徽标）。
     */
    public List<Map<String, Object>> listWithReferences(String module) {
        List<AgentPrompt> prompts = module == null || module.isBlank()
                ? promptRepository.findAll() : promptRepository.findByModuleOrderByIdAsc(module);
        return prompts.stream()
                .sorted((a, b) -> Long.compare(a.getId(), b.getId()))
                .map(p -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("agentCode", p.getAgentCode());
                    row.put("module", p.getModule());
                    row.put("agentName", p.getAgentName());
                    row.put("version", p.getVersion());
                    row.put("references", references(p.getAgentCode()));
                    return row;
                })
                .toList();
    }

    // ============================================================
    //  route-config 同库直连
    // ============================================================

    /**
     * 从 system_dict_data 直读 route-config 字典（拍板 #5：同库直连，无 data-asset 依赖）。
     * 查询失败 → 空 map + warn。
     */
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
