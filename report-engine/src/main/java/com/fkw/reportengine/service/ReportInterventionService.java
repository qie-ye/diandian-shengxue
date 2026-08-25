package com.fkw.reportengine.service;

import com.fkw.reportengine.entity.ReportIntervention;
import com.fkw.reportengine.repository.ReportInterventionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报告内容兜底失败人工干预站内信服务。
 *
 * <p>生成兜底重试用尽后内容仍缺失/降级 → 落一条 PENDING 站内信，运营管理端查看/处理。
 * 落库失败不阻断生成主流程（fire-and-forget）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportInterventionService {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_RESOLVED = "RESOLVED";

    private final ReportInterventionRepository repository;
    private final JdbcTemplate jdbcTemplate;
    private final ReportAdminService reportAdminService;

    /**
     * 内容兜底失败 → 落站内信（异步，非致命）。
     *
     * @param taskId        生成任务ID
     * @param templateCode  模板编码
     * @param studentId     学生ID
     * @param userId        账号用户ID
     * @param degradedSections 缺失/降级板块（outputKey 或 meta.xxx）
     * @param reason        原因摘要
     */
    @Async("generateExecutor")
    public void notifyDegraded(String taskId, String templateCode, Long studentId, Long userId,
                               List<String> degradedSections, String reason) {
        try {
            ReportIntervention r = new ReportIntervention();
            r.setTaskId(taskId);
            r.setTemplateCode(templateCode);
            r.setStudentId(studentId != null ? studentId : 0L);
            r.setUserId(userId != null ? userId : 0L);
            r.setDegradedSections(degradedSections != null ? String.join(",", degradedSections) : null);
            r.setReason(reason);
            r.setStatus(STATUS_PENDING);
            repository.save(r);
            log.warn("[ReportIntervention] 内容兜底失败已落站内信: taskId={}, template={}, degraded={}",
                    taskId, templateCode, degradedSections);
        } catch (Exception e) {
            log.warn("[ReportIntervention] 站内信落库失败(非致命): taskId={}, error={}", taskId, e.getMessage());
        }
    }

    /** 管理端列表：状态过滤 + 关键字模糊搜索（taskId/模板编码/模板中文名），时间倒序，数据库分页 */
    @Transactional(readOnly = true)
    public Page<Map<String, Object>> list(String status, int page, int size, String keyword) {
        int pageNo = Math.max(0, page);
        int pageSize = Math.max(1, Math.min(100, size));

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            where.append("AND status = ? ");
            args.add(status);
        }
        if (keyword != null && !keyword.isBlank()) {
            // taskId / 模板编码 / 模板中文名 模糊匹配（t_report_template 同库 EXISTS 关联）
            String kw = "%" + keyword.trim() + "%";
            where.append("AND (task_id LIKE ? OR template_code LIKE ? OR EXISTS (SELECT 1 FROM t_report_template t ")
                 .append("WHERE t.template_code = t_report_intervention.template_code AND t.template_name LIKE ?)) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }

        long total = 0;
        try {
            Long n = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM t_report_intervention" + where,
                    Long.class, args.toArray());
            total = n != null ? n : 0L;
        } catch (Exception e) {
            log.warn("[ReportIntervention] 站内信 COUNT 查询失败: error={}", e.getMessage());
        }

        List<Map<String, Object>> content;
        try {
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT id, task_id, template_code, student_id, user_id, degraded_sections, reason, status, message, ")
               .append("handled_by, handled_at, created_at, updated_at ")
               .append("FROM t_report_intervention").append(where)
               // 与旧 JPA 排序一致：时间倒序 + id 倒序保证稳定
               .append(" ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?");
            List<Object> pageArgs = new ArrayList<>(args);
            pageArgs.add(pageSize);
            pageArgs.add(pageNo * pageSize);
            content = jdbcTemplate.query(sql.toString(), this::rowToMap, pageArgs.toArray());
        } catch (Exception e) {
            log.warn("[ReportIntervention] 站内信列表查询失败: error={}", e.getMessage());
            content = List.of();
        }
        reportAdminService.enrichWithNames(content);
        return new PageImpl<>(content, PageRequest.of(pageNo, pageSize), total);
    }

    private Map<String, Object> rowToMap(ResultSet rs, int rowNum) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getLong("id"));
        m.put("taskId", rs.getString("task_id"));
        m.put("templateCode", rs.getString("template_code"));
        m.put("studentId", rs.getLong("student_id"));
        m.put("userId", rs.getLong("user_id"));
        m.put("degradedSections", rs.getString("degraded_sections"));
        m.put("reason", rs.getString("reason"));
        m.put("status", rs.getString("status"));
        m.put("message", rs.getString("message"));
        m.put("handledBy", rs.getString("handled_by"));
        m.put("handledAt", rs.getTimestamp("handled_at") != null ? String.valueOf(rs.getTimestamp("handled_at")) : null);
        m.put("createdAt", String.valueOf(rs.getTimestamp("created_at")));
        m.put("updatedAt", String.valueOf(rs.getTimestamp("updated_at")));
        return m;
    }

    /** 待处理数量（管理端角标） */
    @Transactional(readOnly = true)
    public long countPending() {
        try {
            return repository.countByStatus(STATUS_PENDING);
        } catch (Exception e) {
            return 0;
        }
    }

    /** 标记已处理 */
    @Transactional
    public boolean resolve(Long id, String operator) {
        ReportIntervention r = repository.findById(id).orElse(null);
        if (r == null) return false;
        r.setStatus(STATUS_RESOLVED);
        r.setHandledBy(operator);
        r.setHandledAt(LocalDateTime.now());
        repository.save(r);
        log.info("[ReportIntervention] 站内信已处理: id={}, operator={}", id, operator);
        return true;
    }
}
