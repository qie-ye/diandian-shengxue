package com.fkw.reportengine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
     * @param status            SUCCESS/FAILED/PENDING/GENERATING，空=全部
     * @param templateCode      模板编码精确过滤，空=全部
     * @param reviewStatus      PENDING/APPROVED/AUTO_RELEASED，空=全部
     * @param page              页码（0 基）
     * @param size              每页条数（默认 50）
     * @param taskId            taskId 精确匹配，空=全部
     * @param startDate         起始日期（含当天 00:00:00），空=全部
     * @param endDate           结束日期（含当天 23:59:59），空=全部
     * @param templateKeyword   模板编码或模板中文名模糊搜索（LIKE），空=全部
     */
    public PageResult<Map<String, Object>> listReports(String status, String templateCode, String reviewStatus,
                                                       int page, int size, String taskId,
                                                       String startDate, String endDate, String templateKeyword) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            where.append("AND status = ? ");
            args.add(status);
        }
        if (templateCode != null && !templateCode.isBlank()) {
            where.append("AND template_code = ? ");
            args.add(templateCode);
        }
        if (templateKeyword != null && !templateKeyword.isBlank()) {
            // 模板编码 or 模板中文名称 模糊匹配（t_report_template 同库 EXISTS 关联）
            String kw = "%" + templateKeyword.trim() + "%";
            where.append("AND (template_code LIKE ? OR EXISTS (SELECT 1 FROM t_report_template t ")
                 .append("WHERE t.template_code = t_report_generation_log.template_code AND t.template_name LIKE ?)) ");
            args.add(kw);
            args.add(kw);
        }
        if (reviewStatus != null && !reviewStatus.isBlank()) {
            where.append("AND review_status = ? ");
            args.add(reviewStatus);
        }
        if (taskId != null && !taskId.isBlank()) {
            where.append("AND task_id = ? ");
            args.add(taskId);
        }
        if (startDate != null && !startDate.isBlank()) {
            where.append("AND created_at >= ? ");
            args.add(startDate + " 00:00:00");
        }
        if (endDate != null && !endDate.isBlank()) {
            // [startDate, endDate + 1 day)：含完整结束日
            where.append("AND created_at < ? ");
            args.add(endDate + " 23:59:59");
        }
        int pageSize = Math.max(1, Math.min(100, size));
        int pageNo = Math.max(0, page);
        int offset = pageNo * pageSize;

        // COUNT 与数据查询筛选条件完全一致
        long total = 0;
        try {
            Long n = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM t_report_generation_log" + where,
                    Long.class, args.toArray());
            total = n != null ? n : 0L;
        } catch (Exception e) {
            log.warn("[ReportAdmin] 报告记录 COUNT 查询失败: error={}", e.getMessage());
        }

        List<Map<String, Object>> content;
        try {
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT task_id, template_code, student_id, user_id, level, status, report_title, pdf_url, ")
               .append("total_cost_ms, real_compute_ms, rating, visible_time, review_status, review_until, reviewed_by, reviewed_at, ")
               .append("created_at, updated_at ")
               .append("FROM t_report_generation_log").append(where)
               // 稳定排序：同一批数据重复请求顺序稳定
               .append("ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?");
            List<Object> pageArgs = new ArrayList<>(args);
            pageArgs.add(pageSize);
            pageArgs.add(offset);
            content = jdbcTemplate.query(sql.toString(), this::rowToMap, pageArgs.toArray());
        } catch (Exception e) {
            log.warn("[ReportAdmin] 报告记录查询失败: error={}", e.getMessage());
            content = List.of();
        }
        enrichWithNames(content);
        return new PageResult<>(content, total);
    }

    /**
     * 批量补充展示字段：模板中文名（t_report_template）+ 小程序用户昵称（member_user）。
     *
     * <p>member_user 为小程序端账号表（Yudao 软删），与报告引擎同库共享；
     * 缺失/异常时降级为空，不阻断主列表加载（模板名映射失败仅记录 warn）。
     */
    public void enrichWithNames(List<Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty()) return;

        // 1) 模板中文名映射（t_report_template 必在同库）
        Set<String> codes = new LinkedHashSet<>();
        for (Map<String, Object> r : rows) {
            Object code = r.get("templateCode");
            if (code != null) codes.add(String.valueOf(code));
        }
        if (!codes.isEmpty()) {
            try {
                Map<String, String> nameByCode = new HashMap<>();
                String in = String.join(",", Collections.nCopies(codes.size(), "?"));
                jdbcTemplate.query(
                        "SELECT template_code, template_name FROM t_report_template WHERE template_code IN (" + in + ")",
                        (RowCallbackHandler) rs -> nameByCode.put(rs.getString(1), rs.getString(2)),
                        codes.toArray());
                for (Map<String, Object> r : rows) {
                    r.put("templateName", nameByCode.get(String.valueOf(r.get("templateCode"))));
                }
            } catch (Exception e) {
                log.warn("[ReportAdmin] 模板中文名映射失败(降级显示编码): error={}", e.getMessage());
            }
        }

        // 2) 小程序用户昵称映射（member_user 缺失表/字段变更时降级为空，不阻断）
        Set<Long> userIds = new LinkedHashSet<>();
        for (Map<String, Object> r : rows) {
            Object uid = r.get("userId");
            if (uid instanceof Number n) userIds.add(n.longValue());
        }
        if (!userIds.isEmpty()) {
            try {
                Map<Long, String> nickByUserId = new HashMap<>();
                String in = String.join(",", Collections.nCopies(userIds.size(), "?"));
                jdbcTemplate.query(
                        "SELECT id, nickname FROM member_user WHERE deleted = 0 AND id IN (" + in + ")",
                        (RowCallbackHandler) rs -> nickByUserId.put(rs.getLong(1), rs.getString(2)),
                        userIds.toArray());
                for (Map<String, Object> r : rows) {
                    Object uid = r.get("userId");
                    if (uid instanceof Number n) {
                        r.put("userName", nickByUserId.get(n.longValue()));
                    }
                }
            } catch (Exception e) {
                log.warn("[ReportAdmin] 用户昵称映射失败(降级显示userId): error={}", e.getMessage());
            }
        }
    }

    /** 分页响应载体：当前页数据 + 真实总数 */
    public record PageResult<T>(List<T> content, long total) {
        public PageResult {
            content = content != null ? content : List.of();
            total = Math.max(0, total);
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

    /**
     * 运营人工编辑报告 HTML（修复降级占位内容）。
     * 更新 html_content + updated_at，同时将关联的 PENDING 干预站内信置 RESOLVED。
     *
     * @param taskId  生成任务ID
     * @param html    修改后的完整 HTML
     * @param operator 操作人用户名
     * @return true=更新成功, false=taskId 不存在
     */
    @org.springframework.transaction.annotation.Transactional
    public boolean updateHtml(String taskId, String html, String operator) {
        try {
            int rows = jdbcTemplate.update(
                    "UPDATE t_report_generation_log SET html_content = ?, updated_at = NOW() WHERE task_id = ?",
                    html, taskId);
            if (rows == 0) return false;
            // 关联的 PENDING 干预站内信批量置 RESOLVED
            jdbcTemplate.update(
                    "UPDATE t_report_intervention SET status = 'RESOLVED', handled_by = ?, handled_at = NOW() " +
                    "WHERE task_id = ? AND status = 'PENDING'",
                    operator, taskId);
            log.info("[ReportAdmin] 报告HTML已人工修改: taskId={}, operator={}", taskId, operator);
            return true;
        } catch (Exception e) {
            log.warn("[ReportAdmin] 报告 HTML 更新失败: taskId={}, error={}", taskId, e.getMessage());
            return false;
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
