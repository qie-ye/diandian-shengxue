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

    /** 查询操作日志（时间倒序） */
    public java.util.List<java.util.Map<String, Object>> list(int limit) {
        try {
            return jdbcTemplate.queryForList(
                "SELECT id, operator_name, perm_code, operation, target, detail, created_at " +
                "FROM t_admin_operation_log ORDER BY created_at DESC LIMIT ?", limit);
        } catch (Exception e) {
            log.warn("[OperationLog] 查询失败: {}", e.getMessage());
            return java.util.List.of();
        }
    }

    private String operatorName() {
        String name = AdminContext.getCurrentUsername();
        return name != null ? name : "SYSTEM";
    }
}
