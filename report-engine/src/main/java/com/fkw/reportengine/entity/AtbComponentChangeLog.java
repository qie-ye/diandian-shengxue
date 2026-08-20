package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * ATB 组件改动日志实体（数据库设计 §4.4）。
 *
 * <p>对应表: t_atb_component_change_log
 */
@Data
@Entity
@Table(name = "t_atb_component_change_log", indexes = {
    @Index(name = "idx_atb_comp_log_code", columnList = "component_code"),
    @Index(name = "idx_atb_comp_log_time", columnList = "changed_at")
})
public class AtbComponentChangeLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 组件编码 */
    @Column(name = "component_code", nullable = false, length = 64)
    private String componentCode;

    /** 操作: SAVE/PUBLISH/ROLLBACK */
    @Column(nullable = false, length = 20)
    private String operation;

    /** 变更前版本 */
    @Column(name = "from_version", length = 32)
    private String fromVersion;

    /** 变更后版本 */
    @Column(name = "to_version", length = 32)
    private String toVersion;

    /** 本次新建版本（rollback 时为新版本号） */
    @Column(name = "created_version", length = 32)
    private String createdVersion;

    /** 原因: SMOKE_FAIL/MANUAL/COMPAT_FAIL（可空） */
    @Column(length = 32)
    private String reason;

    /** 旧 payload */
    @Column(name = "old_value", columnDefinition = "LONGTEXT")
    private String oldValue;

    /** 新 payload */
    @Column(name = "new_value", columnDefinition = "LONGTEXT")
    private String newValue;

    /** 操作人ID */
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
}
