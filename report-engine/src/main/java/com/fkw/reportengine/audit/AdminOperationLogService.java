package com.fkw.reportengine.audit;

import com.fkw.common.security.AdminContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 管理端统一操作日志服务 — 所有管理操作统一落 t_admin_operation_log。
 *
 * <p>异步写入，不阻塞主流程；写库失败只记 warn。操作人取 AdminContext（AdminAuthFilter 注入）。
 * <p>提示词/模板的 field 级 change log（t_template_change_log 等）保留不变，
 * 本表记录「谁在什么时间做了什么操作」的操作级流水。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminOperationLogService {

    private final JdbcTemplate jdbcTemplate;

    /**
     * 记录一次管理操作。
     *
     * @param permCode  权限点（如 prompt.publish）
     * @param operation 操作名（如 prompt.publish / user.create）
     * @param target    操作对象（agentCode / templateCode / username）
     * @param detail    附加说明（可为 null）
     */
    @Async("auditExecutor")
    public void log(String permCode, String operation, String target, String detail) {
        try {
            jdbcTemplate.update("""
                INSERT INTO t_admin_operation_log
                  (operator_id, operator_name, perm_code, operation, target, detail, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                AdminContext.getCurrentUserId(),
                operatorName(),
                permCode,
                operation,
                target,
                detail,
                java.sql.Timestamp.valueOf(LocalDateTime.now()));
        } catch (Exception e) {
            log.warn("[OperationLog] 写入失败(非致命): op={}, target={}, error={}", operation, target, e.getMessage());
        }
    }

    /**
     * 查询操作日志（数据库分页 + 真实 total）。
     *
     * @param page      页码（0 基）
     * @param size      每页条数（默认 50）
     * @param operator  操作人（operator_name 模糊），空=全部
     * @param startDate 起始日期（含当天 00:00:00），空=全部
     * @param endDate   结束日期（含当天 23:59:59），空=全部
     */
    public OperationLogPage list(int page, int size, String operator, String startDate, String endDate) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (operator != null && !operator.isBlank()) {
            where.append("AND operator_name LIKE ? ");
            args.add("%" + operator + "%");
        }
        if (startDate != null && !startDate.isBlank()) {
            where.append("AND created_at >= ? ");
            args.add(startDate + " 00:00:00");
        }
        if (endDate != null && !endDate.isBlank()) {
            where.append("AND created_at < ? ");
            args.add(endDate + " 23:59:59");
        }
        int pageSize = Math.max(1, Math.min(100, size));
        int pageNo = Math.max(0, page);

        long total = 0;
        try {
            Long n = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM t_admin_operation_log" + where, Long.class, args.toArray());
            total = n != null ? n : 0L;
        } catch (Exception e) {
            log.warn("[OperationLog] COUNT 查询失败: {}", e.getMessage());
        }

        java.util.List<java.util.Map<String, Object>> content;
        try {
            java.util.List<Object> pageArgs = new java.util.ArrayList<>(args);
            pageArgs.add(pageSize);
            pageArgs.add(pageNo * pageSize);
            content = jdbcTemplate.queryForList(
                "SELECT id, operator_name, perm_code, operation, target, detail, created_at " +
                "FROM t_admin_operation_log" + where +
                " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?", pageArgs.toArray());
        } catch (Exception e) {
            log.warn("[OperationLog] 查询失败: {}", e.getMessage());
            content = java.util.List.of();
        }
        return new OperationLogPage(content, total);
    }

    /** 操作日志分页载体 */
    public record OperationLogPage(java.util.List<java.util.Map<String, Object>> content, long total) {
        public OperationLogPage {
            content = content != null ? content : java.util.List.of();
            total = Math.max(0, total);
        }
    }

    private String operatorName() {
        String name = AdminContext.getCurrentUsername();
        return name != null ? name : "SYSTEM";
    }
}
