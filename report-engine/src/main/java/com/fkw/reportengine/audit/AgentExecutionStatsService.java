package com.fkw.reportengine.audit;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent 执行质量统计服务（TASK-P3 看板增强）。
 *
 * <p>从 agent_execution_log 聚合：
 * <ul>
 *   <li>按 Agent 维度：执行量 / OK率 / 降级率 / 失败率 / 平均耗时 / p95 耗时 / token 用量；</li>
 *   <li>references 叠加：某 agent 近 24h 引用模板维度的执行量与降级标记；</li>
 * </ul>
 * 查询失败降级返回空（管理端只读，不影响主链路）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentExecutionStatsService {

    private final JdbcTemplate jdbcTemplate;

    /** 近 N 小时窗口内的 Agent 执行统计（看板用） */
    public List<AgentStat> agentStats(int hours) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        String sql = """
            SELECT agent_code,
                   COUNT(*) AS total,
                   SUM(CASE WHEN status='OK' THEN 1 ELSE 0 END) AS ok_count,
                   SUM(CASE WHEN status IN ('DEGRADED','TIMEOUT') THEN 1 ELSE 0 END) AS degraded_count,
                   SUM(CASE WHEN status IN ('ERROR','FAIL') THEN 1 ELSE 0 END) AS fail_count,
                   AVG(latency_ms) AS avg_ms,
                   ROUND(MAX(latency_ms),0) AS max_ms,
                   SUM(tokens_in + tokens_out) AS tokens,
                   SUM(output_length) AS out_len
            FROM agent_execution_log
            WHERE create_time >= ?
            GROUP BY agent_code
            ORDER BY total DESC
            """;
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, since);
            List<AgentStat> out = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                AgentStat s = new AgentStat();
                s.setAgentCode((String) row.get("agent_code"));
                long total = ((Number) row.get("total")).longValue();
                long ok = ((Number) row.get("ok_count")).longValue();
                long degraded = ((Number) row.get("degraded_count")).longValue();
                long fail = ((Number) row.get("fail_count")).longValue();
                s.setTotal(total);
                s.setOkRate(total > 0 ? round2((double) ok / total) : 0);
                s.setDegradeRate(total > 0 ? round2((double) degraded / total) : 0);
                s.setFailRate(total > 0 ? round2((double) fail / total) : 0);
                Number avg = (Number) row.get("avg_ms");
                Number max = (Number) row.get("max_ms");
                s.setAvgLatencyMs(avg != null ? avg.longValue() : 0);
                s.setMaxLatencyMs(max != null ? max.longValue() : 0);
                Number tokens = (Number) row.get("tokens");
                Number outLen = (Number) row.get("out_len");
                s.setTokens(tokens != null ? tokens.longValue() : 0);
                s.setOutputLength(outLen != null ? outLen.longValue() : 0);
                out.add(s);
            }
            return out;
        } catch (Exception e) {
            log.warn("[AgentStats] 查询失败(降级空): {}", e.getMessage());
            return List.of();
        }
    }

    /** 某 agent 近 N 小时按模板维度的执行统计（references 叠加用） */
    public List<TemplateAgentStat> templateAgentStats(String agentCode, int hours) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        String sql = """
            SELECT template_code,
                   COUNT(*) AS total,
                   SUM(CASE WHEN status IN ('DEGRADED','TIMEOUT','ERROR','FAIL') THEN 1 ELSE 0 END) AS degraded
            FROM agent_execution_log
            WHERE agent_code = ? AND create_time >= ?
            GROUP BY template_code
            ORDER BY total DESC
            """;
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, agentCode, since);
            List<TemplateAgentStat> out = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                TemplateAgentStat s = new TemplateAgentStat();
                s.setTemplateCode((String) row.get("template_code"));
                s.setTotal(((Number) row.get("total")).longValue());
                s.setDegraded(((Number) row.get("degraded")).longValue());
                out.add(s);
            }
            return out;
        } catch (Exception e) {
            log.warn("[AgentStats] 模板维度查询失败(降级空): agent={}, error={}", agentCode, e.getMessage());
            return List.of();
        }
    }

    /**
     * <b>批量</b>：全部 agent × 模板 近 N 小时执行统计（references list 优化用）。
     * 一次 SQL 按 (agent_code, template_code) 分组，避免 N 次单 agent 查询。
     */
    public Map<String, List<TemplateAgentStat>> allTemplateAgentStats(int hours) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        String sql = """
            SELECT agent_code, template_code,
                   COUNT(*) AS total,
                   SUM(CASE WHEN status IN ('DEGRADED','TIMEOUT','ERROR','FAIL') THEN 1 ELSE 0 END) AS degraded
            FROM agent_execution_log
            WHERE create_time >= ?
            GROUP BY agent_code, template_code
            """;
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, since);
            Map<String, List<TemplateAgentStat>> out = new java.util.LinkedHashMap<>();
            for (Map<String, Object> row : rows) {
                String agentCode = (String) row.get("agent_code");
                TemplateAgentStat s = new TemplateAgentStat();
                s.setTemplateCode((String) row.get("template_code"));
                s.setTotal(((Number) row.get("total")).longValue());
                s.setDegraded(((Number) row.get("degraded")).longValue());
                out.computeIfAbsent(agentCode, k -> new java.util.ArrayList<>()).add(s);
            }
            return out;
        } catch (Exception e) {
            log.warn("[AgentStats] 批量模板维度查询失败(降级空): {}", e.getMessage());
            return Map.of();
        }
    }

    /** 近 N 小时执行日志（看板异常行跳 /logs?object=execution:taskId 用），数据库分页 + 真实 total */
    public ExecutionLogPage recentExecutions(int hours, int page, int size) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        StringBuilder where = new StringBuilder(" WHERE create_time >= ? ");
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(since);

        long total = 0;
        try {
            Long n = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM agent_execution_log" + where, Long.class, args.toArray());
            total = n != null ? n : 0L;
        } catch (Exception e) {
            log.warn("[AgentStats] 执行日志 COUNT 失败(降级 0): {}", e.getMessage());
        }

        int pageSize = Math.max(1, Math.min(100, size));
        int pageNo = Math.max(0, page);
        List<ExecutionLogRow> content;
        String sql = """
            SELECT task_id, template_code, agent_code, status, latency_ms, tokens_in, tokens_out, create_time
            FROM agent_execution_log
            """ + where + """
            ORDER BY create_time DESC, id DESC
            LIMIT ? OFFSET ?
            """;
        try {
            java.util.List<Object> pageArgs = new java.util.ArrayList<>(args);
            pageArgs.add(pageSize);
            pageArgs.add(pageNo * pageSize);
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, pageArgs.toArray());
            List<ExecutionLogRow> out = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                ExecutionLogRow r = new ExecutionLogRow();
                r.setTaskId((String) row.get("task_id"));
                r.setTemplateCode((String) row.get("template_code"));
                r.setAgentCode((String) row.get("agent_code"));
                r.setStatus((String) row.get("status"));
                r.setLatencyMs(((Number) row.get("latency_ms")).longValue());
                r.setTokensIn(((Number) row.get("tokens_in")).longValue());
                r.setTokensOut(((Number) row.get("tokens_out")).longValue());
                r.setCreateTime(row.get("create_time") != null ? row.get("create_time").toString() : "");
                out.add(r);
            }
            content = out;
        } catch (Exception e) {
            log.warn("[AgentStats] 执行日志查询失败(降级空): {}", e.getMessage());
            content = List.of();
        }
        return new ExecutionLogPage(content, total);
    }

    /** 执行日志分页载体 */
    public record ExecutionLogPage(java.util.List<ExecutionLogRow> content, long total) {
        public ExecutionLogPage {
            content = content != null ? content : java.util.List.of();
            total = Math.max(0, total);
        }
    }

    private double round2(double d) {
        return Math.round(d * 100.0) / 100.0;
    }

    // ========== DTO ==========

    @Data
    public static class AgentStat {
        private String agentCode;
        private long total;
        private double okRate;
        private double degradeRate;
        private double failRate;
        private long avgLatencyMs;
        private long maxLatencyMs;
        private long tokens;
        private long outputLength;
    }

    @Data
    public static class TemplateAgentStat {
        private String templateCode;
        private long total;
        private long degraded;
    }

    @Data
    public static class ExecutionLogRow {
        private String taskId;
        private String templateCode;
        private String agentCode;
        private String status;
        private long latencyMs;
        private long tokensIn;
        private long tokensOut;
        private String createTime;
    }
}
