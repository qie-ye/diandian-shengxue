package com.fkw.reportengine.audit;

import com.fkw.common.security.AdminContext;
import com.fkw.reportengine.entity.TemplateChangeLog;
import com.fkw.reportengine.repository.TemplateChangeLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * 运营配置变更审计（复用现有审计表 t_template_change_log，不新建表）
 *
 * <p>PUT /api/admin/config/generation-time 时异步记录变更前后 JSON。
 * <p>复用 {@link TemplateChangeLogRepository} + {@code t_template_change_log}（V25）：
 * templateId=0、templateCode="GENERATION-TIME"、operation=UPDATE、fieldName="config"。
 * <p>操作人从 {@link AdminContext}（AdminAuthFilter 注入的 request attribute）获取，未登录记 "SYSTEM"。
 * <p>表已由 V25 迁移 + TemplateChangeAuditService 兜底建表，本服务不重复建表。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigChangeAuditService {

    private final TemplateChangeLogRepository changeLogRepository;

    /**
     * 记录运营配置变更（@Async，不阻塞主流程；auditExecutor 会拷贝请求上下文，AdminContext 可读）
     *
     * @param oldConfig 变更前配置 JSON（可为 null）
     * @param newConfig 变更后配置 JSON
     */
    @Async("auditExecutor")
    public void auditConfigChange(String oldConfig, String newConfig) {
        try {
            TemplateChangeLog entry = new TemplateChangeLog();
            entry.setTemplateId(0L);
            entry.setTemplateCode("GENERATION-TIME");
            entry.setOperation(TemplateChangeLog.OP_UPDATE);
            entry.setFieldName("config");
            entry.setOldValue(oldConfig);
            entry.setNewValue(newConfig);
            String operator = AdminContext.getCurrentUsername();
            entry.setOperatorId(AdminContext.getCurrentUserId() != null ? AdminContext.getCurrentUserId() : 0L);
            entry.setOperatorName(operator != null ? operator : "SYSTEM");
            changeLogRepository.save(entry);
            log.info("[ConfigAudit] 配置变更: operator={}, oldLen={}, newLen={}",
                entry.getOperatorName(), oldConfig != null ? oldConfig.length() : 0,
                newConfig != null ? newConfig.length() : 0);
        } catch (Exception e) {
            log.error("[ConfigAudit] 配置审计写入失败: {}", e.getMessage(), e);
        }
    }
}
