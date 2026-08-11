package com.fkw.reportengine.audit;

import com.fkw.common.security.AdminContext;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.entity.TemplateChangeLog;
import com.fkw.reportengine.repository.TemplateChangeLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 模板改动审计服务
 *
 * <p>异步记录模板每次修改的字段级变更（old → new）。
 * <p>使用 @Async 异步写入，不阻塞主流程（与 ReportAuditService 模式一致）。
 * <p>操作人信息从 AdminContext（即 AdminAuthFilter 注入的 request attribute）获取，
 * 未登录调用时 operator 记录为 "SYSTEM"。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TemplateChangeAuditService {

    private final TemplateChangeLogRepository changeLogRepository;
    private final JdbcTemplate jdbcTemplate;

    /**
     * 启动时确保 t_template_change_log 表存在（CREATE TABLE IF NOT EXISTS 幂等）。
     *
     * <p>不依赖 Flyway 状态：共享数据库里 Flyway 的 V25 可能已记录但表未建出，
     * 这里主动建表兜底，保证审计写入不报"表不存在"。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void ensureTableExists() {
        try {
            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS t_template_change_log (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    template_id BIGINT NOT NULL,
                    template_code VARCHAR(50) NOT NULL,
                    operation VARCHAR(20) NOT NULL,
                    field_name VARCHAR(100),
                    old_value LONGTEXT,
                    new_value LONGTEXT,
                    operator_id BIGINT,
                    operator_name VARCHAR(50),
                    changed_at DATETIME NOT NULL,
                    INDEX idx_template_id (template_id),
                    INDEX idx_template_code (template_code),
                    INDEX idx_changed_at (changed_at),
                    INDEX idx_operation (operation)
                )
                """);
            log.info("[TemplateAudit] t_template_change_log 表已确认存在");
        } catch (Exception e) {
            log.error("[TemplateAudit] 建表失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 字段级变更审计 —— 保存/更新模板时调用
     *
     * <p>比较新旧模板的各字段，记录有变化的字段。
     *
     * @param oldTemplate 旧模板（新建时为 null）
     * @param newTemplate 新模板
     */
    @Async("auditExecutor")
    public void auditSave(ReportTemplate oldTemplate, ReportTemplate newTemplate) {
        if (oldTemplate == null) {
            // 新建模板
            logCreate(newTemplate);
            return;
        }
        // 更新：逐字段比较
        logFieldChanges(oldTemplate, newTemplate);
    }

    /**
     * 操作级审计 —— 发布/回滚/下线/取消发布/删除时调用
     *
     * @param template 操作的模板
     * @param operation 操作类型
     * @param detail 附加说明（可选）
     */
    @Async("auditExecutor")
    public void auditOperation(ReportTemplate template, String operation, String detail) {
        try {
            TemplateChangeLog entry = buildBase(template, operation);
            if (detail != null) {
                entry.setNewValue(detail);
            }
            // 记录操作前后的状态
            entry.setFieldName("status");
            entry.setOldValue(template.getStatus() != null ? statusName(template.getStatus()) : "UNKNOWN");
            changeLogRepository.save(entry);
            log.info("[TemplateAudit] {}: code={}, id={}, operator={}",
                    operation, template.getTemplateCode(), template.getId(), entry.getOperatorName());
        } catch (Exception e) {
            log.error("[TemplateAudit] 操作审计写入失败: op={}, code={}, error={}",
                    operation, template.getTemplateCode(), e.getMessage());
        }
    }

    // ==================== 内部方法 ====================

    /**
     * 记录新建模板
     */
    private void logCreate(ReportTemplate template) {
        try {
            TemplateChangeLog entry = buildBase(template, TemplateChangeLog.OP_CREATE);
            entry.setNewValue("模板名称: " + template.getTemplateName());
            changeLogRepository.save(entry);
            log.info("[TemplateAudit] CREATE: code={}, name={}, operator={}",
                    template.getTemplateCode(), template.getTemplateName(), entry.getOperatorName());
        } catch (Exception e) {
            log.error("[TemplateAudit] 新建审计写入失败: code={}, error={}",
                    template.getTemplateCode(), e.getMessage());
        }
    }

    /**
     * 逐字段比较并记录变更
     */
    private void logFieldChanges(ReportTemplate oldTemplate, ReportTemplate newTemplate) {
        List<TemplateChangeLog> logs = new ArrayList<>();
        Long templateId = newTemplate.getId();
        String templateCode = newTemplate.getTemplateCode();
        String operatorName = getOperatorName();
        Long operatorId = getOperatorId();
        LocalDateTime now = LocalDateTime.now();

        // 比较各字段
        compareField(logs, templateId, templateCode, operatorId, operatorName, now,
                "templateName", oldTemplate.getTemplateName(), newTemplate.getTemplateName());
        compareField(logs, templateId, templateCode, operatorId, operatorName, now,
                "htmlContent", oldTemplate.getHtmlContent(), newTemplate.getHtmlContent());
        compareField(logs, templateId, templateCode, operatorId, operatorName, now,
                "cssContent", oldTemplate.getCssContent(), newTemplate.getCssContent());
        compareField(logs, templateId, templateCode, operatorId, operatorName, now,
                "dataSourceConfig", oldTemplate.getDataSourceConfig(), newTemplate.getDataSourceConfig());
        compareField(logs, templateId, templateCode, operatorId, operatorName, now,
                "aiSchema", oldTemplate.getAiSchema(), newTemplate.getAiSchema());
        compareField(logs, templateId, templateCode, operatorId, operatorName, now,
                "category", oldTemplate.getCategory(), newTemplate.getCategory());
        compareField(logs, templateId, templateCode, operatorId, operatorName, now,
                "version", oldTemplate.getVersion(), newTemplate.getVersion());
        compareField(logs, templateId, templateCode, operatorId, operatorName, now,
                "status", statusName(oldTemplate.getStatus()), statusName(newTemplate.getStatus()));
        compareField(logs, templateId, templateCode, operatorId, operatorName, now,
                "versionGrayPercent",
                oldTemplate.getVersionGrayPercent() != null ? oldTemplate.getVersionGrayPercent().toString() : null,
                newTemplate.getVersionGrayPercent() != null ? newTemplate.getVersionGrayPercent().toString() : null);
        compareField(logs, templateId, templateCode, operatorId, operatorName, now,
                "agentGrayPercent",
                oldTemplate.getAgentGrayPercent() != null ? oldTemplate.getAgentGrayPercent().toString() : null,
                newTemplate.getAgentGrayPercent() != null ? newTemplate.getAgentGrayPercent().toString() : null);

        if (!logs.isEmpty()) {
            changeLogRepository.saveAll(logs);
            log.info("[TemplateAudit] UPDATE: code={}, changedFields={}({} fields), operator={}",
                    templateCode, logs.stream().map(TemplateChangeLog::getFieldName).toList(),
                    logs.size(), operatorName);
        }
    }

    private void compareField(List<TemplateChangeLog> logs, Long templateId, String templateCode,
                               Long operatorId, String operatorName, LocalDateTime now,
                               String fieldName, String oldValue, String newValue) {
        if (oldValue == null && newValue == null) return;
        if (oldValue != null && oldValue.equals(newValue)) return;
        if (oldValue == null && newValue != null && newValue.isEmpty()) return;
        if (newValue == null && oldValue != null && oldValue.isEmpty()) return;

        TemplateChangeLog entry = new TemplateChangeLog();
        entry.setTemplateId(templateId);
        entry.setTemplateCode(templateCode);
        entry.setOperation(TemplateChangeLog.OP_UPDATE);
        entry.setFieldName(fieldName);
        entry.setOldValue(oldValue);
        entry.setNewValue(newValue);
        entry.setOperatorId(operatorId);
        entry.setOperatorName(operatorName);
        entry.setChangedAt(now);
        logs.add(entry);
    }

    private TemplateChangeLog buildBase(ReportTemplate template, String operation) {
        TemplateChangeLog entry = new TemplateChangeLog();
        entry.setTemplateId(template.getId());
        entry.setTemplateCode(template.getTemplateCode());
        entry.setOperation(operation);
        entry.setOperatorId(getOperatorId());
        entry.setOperatorName(getOperatorName());
        entry.setChangedAt(LocalDateTime.now());
        return entry;
    }

    private String getOperatorName() {
        String name = AdminContext.getCurrentUsername();
        return name != null ? name : "SYSTEM";
    }

    private Long getOperatorId() {
        Long id = AdminContext.getCurrentUserId();
        return id != null ? id : 0L;
    }

    private static String statusName(Integer status) {
        if (status == null) return "UNKNOWN";
        return switch (status) {
            case 0 -> "DRAFT";
            case 1 -> "GRAY";
            case 2 -> "PUBLISHED";
            case 3 -> "OFFLINE";
            default -> "UNKNOWN(" + status + ")";
        };
    }
}
