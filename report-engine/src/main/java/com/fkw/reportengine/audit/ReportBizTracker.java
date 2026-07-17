package com.fkw.reportengine.audit;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 商业化埋点追踪服务
 *
 * 提供运营看板所需的数据聚合查询:
 * - 转化漏斗 (generate → success → purchase)
 * - 日生成量/成功率
 * - 热门模板TOP10
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportBizTracker {

    private final JdbcTemplate jdbcTemplate;

    /**
     * 转化漏斗: 查看 → 生成 → 成功 → 付费
     */
    public FunnelData getFunnel(LocalDate startDate, LocalDate endDate) {
        String sql = """
            SELECT event_type, COUNT(*) AS cnt
            FROM t_biz_event
            WHERE event_time BETWEEN ? AND ?
            GROUP BY event_type
            """;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            sql, startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay());

        FunnelData funnel = new FunnelData();
        for (Map<String, Object> row : rows) {
            String type = (String) row.get("event_type");
            Long cnt = ((Number) row.get("cnt")).longValue();
            switch (type) {
                case "generate" -> funnel.setGenerates(cnt);
                case "success" -> funnel.setSuccesses(cnt);
                case "purchase" -> funnel.setPurchases(cnt);
                case "rate" -> funnel.setRatings(cnt);
            }
        }
        return funnel;
    }

    /**
     * 日统计: 生成量 + 成功率
     */
    public List<DailyStats> getDailyStats(LocalDate startDate, LocalDate endDate) {
        String sql = """
            SELECT DATE(event_time) AS day,
                   COUNT(*) AS total,
                   SUM(CASE WHEN event_type = 'success' THEN 1 ELSE 0 END) AS success_count,
                   SUM(CASE WHEN event_type = 'purchase' THEN 1 ELSE 0 END) AS purchase_count
            FROM t_biz_event
            WHERE event_time BETWEEN ? AND ?
            GROUP BY DATE(event_time)
            ORDER BY day
            """;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            sql, startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay());

        List<DailyStats> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            DailyStats s = new DailyStats();
            s.setDay(row.get("day").toString());
            long total = ((Number) row.get("total")).longValue();
            long successes = ((Number) row.get("success_count")).longValue();
            s.setTotal(total);
            s.setSuccesses(successes);
            s.setPurchases(((Number) row.get("purchase_count")).longValue());
            s.setSuccessRate(total > 0 ? (double) successes / total : 0);
            result.add(s);
        }
        return result;
    }

    /**
     * 热门模板 TOP10
     */
    public List<TemplateRank> getTopTemplates(LocalDate startDate, LocalDate endDate, int limit) {
        String sql = """
            SELECT template_code,
                   COUNT(*) AS total,
                   SUM(CASE WHEN event_type = 'success' THEN 1 ELSE 0 END) AS successes
            FROM t_biz_event
            WHERE event_time BETWEEN ? AND ?
              AND template_code IS NOT NULL
            GROUP BY template_code
            ORDER BY total DESC
            LIMIT ?
            """;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            sql, startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay(), limit);

        List<TemplateRank> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            TemplateRank r = new TemplateRank();
            r.setTemplateCode((String) row.get("template_code"));
            r.setTotal(((Number) row.get("total")).longValue());
            r.setSuccesses(((Number) row.get("successes")).longValue());
            result.add(r);
        }
        return result;
    }

    // ========== DTO ==========

    @Data
    public static class FunnelData {
        private long generates;
        private long successes;
        private long purchases;
        private long ratings;
    }

    @Data
    public static class DailyStats {
        private String day;
        private long total;
        private long successes;
        private long purchases;
        private double successRate;
    }

    @Data
    public static class TemplateRank {
        private String templateCode;
        private long total;
        private long successes;
    }
}
