package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 提示词改动日志实体 — 仿 t_template_change_log。
 *
 * <p>对应表: t_agent_prompt_change_log
 * <p>operation ∈ {SAVE, PUBLISH, ROLLBACK}；
 * reason ∈ {SMOKE_FAIL, MANUAL}（PUBLISH/SAVE 可为空）。
 */
@Data
@Entity
@Table(name = "t_agent_prompt_change_log", indexes = {
    @Index(name = "idx_prompt_code", columnList = "agent_code"),
    @Index(name = "idx_prompt_changed_at", columnList = "changed_at")
})
public class AgentPromptChangeLog {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Agent 编码 */
    @Column(name = "agent_code", nullable = false, length = 64)
    private String agentCode;

    /** 操作类型: SAVE/PUBLISH/ROLLBACK */
    @Column(nullable = false, length = 20)
    private String operation;

    /** 变更前版本 */
    @Column(name = "from_version", length = 32)
    private String fromVersion;

    /** 变更后版本 */
    @Column(name = "to_version", length = 32)
    private String toVersion;

    /** 本次新建的版本（rollback 时为新版本号） */
    @Column(name = "created_version", length = 32)
    private String createdVersion;

    /** 原因: SMOKE_FAIL/MANUAL（PUBLISH/SAVE 可空） */
    @Column(length = 32)
    private String reason;

    /** 旧值 */
    @Column(name = "old_value", columnDefinition = "LONGTEXT")
    private String oldValue;

    /** 新值 */
    @Column(name = "new_value", columnDefinition = "LONGTEXT")
    private String newValue;

    /** 操作人 ID */
    @Column(name = "operator_id")
    private Long operatorId;

    /** 操作人用户名 */
    @Column(name = "operator_name", length = 50)
    private String operatorName;

    /** 变更时间 */
    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;

    @PrePersist
    protected void onCreate() {
        if (changedAt == null) changedAt = LocalDateTime.now();
    }

    // ========== 操作类型常量 ==========

    public static final String OP_SAVE = "SAVE";
    public static final String OP_PUBLISH = "PUBLISH";
    public static final String OP_ROLLBACK = "ROLLBACK";

    // ========== 原因常量 ==========

    public static final String REASON_SMOKE_FAIL = "SMOKE_FAIL";
    public static final String REASON_MANUAL = "MANUAL";
}
