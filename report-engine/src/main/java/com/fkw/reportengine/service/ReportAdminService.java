package com.fkw.reportengine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理端报告记录服务 — 供运营查看用户生成的报告内容与质量（投影查询，避免 LONGTEXT 大字段全量传输）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportAdminService {

    private final JdbcTemplate jdbcTemplate;

    /**
     * 报告记录列表（投影，不含 html_content / data_context_snapshot 大字段）。
     *
     * @param status         SUCCESS/FAILED/PENDING/GENERATING，空=全部
     * @param templateCode   模板编码过滤，空=全部
     * @param reviewStatus   PENDING/APPROVED/AUTO_RELEASED，空=全部
     * @param limit          条数上限
     */
    public List<Map<String, Object>> listReports(String status, String templateCode, String reviewStatus, int limit) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT task_id, template_code, student_id, user_id, level, status, report_title, pdf_url, ")
           .append("total_cost_ms, real_compute_ms, rating, visible_time, review_status, review_until, reviewed_by, reviewed_at, ")
           .append("created_at, updated_at ")
           .append("FROM t_report_generation_log WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            sql.append("AND status = ? ");
            args.add(status);
        }
        if (templateCode != null && !templateCode.isBlank()) {
            sql.append("AND template_code = ? ");
            args.add(templateCode);
        }
        if (reviewStatus != null && !reviewStatus.isBlank()) {
            sql.append("AND review_status = ? ");
            args.add(reviewStatus);
        }
        sql.append("ORDER BY created_at DESC LIMIT ?");
        args.add(Math.max(1, Math.min(500, limit)));
        try {
            return jdbcTemplate.query(sql.toString(), this::rowToMap, args.toArray());
        } catch (Exception e) {
            log.warn("[ReportAdmin] 报告记录查询失败: error={}", e.getMessage());
            return List.of();
        }
    }

    /** 待审核报告数（管理端红点/角标） */
    public long countPendingReviews() {
        try {
            Long n = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM t_report_generation_log WHERE review_status = 'PENDING'",
                    Long.class);
            return n != null ? n : 0L;
        } catch (Exception e) {
            log.warn("[ReportAdmin] 待审核数查询失败: error={}", e.getMessage());
            return 0L;
        }
    }

    /** 按 taskId 取报告 HTML（运营预览 iframe） */
    public String getHtml(String taskId) {
        try {
            List<String> rows = jdbcTemplate.query(
                    "SELECT html_content FROM t_report_generation_log WHERE task_id = ? LIMIT 1",
                    (rs, i) -> rs.getString(1), taskId);
            return rows.isEmpty() ? null : rows.get(0);
        } catch (Exception e) {
            log.warn("[ReportAdmin] 报告 HTML 查询失败: taskId={}, error={}", taskId, e.getMessage());
            return null;
        }
    }

    private Map<String, Object> rowToMap(ResultSet rs, int rowNum) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("taskId", rs.getString("task_id"));
        m.put("templateCode", rs.getString("template_code"));
        m.put("studentId", rs.getLong("student_id"));
        m.put("userId", rs.getLong("user_id"));
        m.put("level", rs.getInt("level"));
        m.put("status", rs.getString("status"));
        m.put("reportTitle", rs.getString("report_title"));
        m.put("pdfUrl", rs.getString("pdf_url"));
        m.put("totalCostMs", rs.getObject("total_cost_ms"));
        m.put("realComputeMs", rs.getObject("real_compute_ms"));
        m.put("rating", rs.getObject("rating"));
        m.put("visibleTime", rs.getObject("visible_time"));
        m.put("reviewStatus", rs.getString("review_status"));
        m.put("reviewUntil", rs.getObject("review_until"));
        m.put("reviewedBy", rs.getString("reviewed_by"));
        m.put("reviewedAt", rs.getTimestamp("reviewed_at") != null ? String.valueOf(rs.getTimestamp("reviewed_at")) : null);
        m.put("createdAt", String.valueOf(rs.getTimestamp("created_at")));
        m.put("updatedAt", String.valueOf(rs.getTimestamp("updated_at")));
        return m;
    }
}
