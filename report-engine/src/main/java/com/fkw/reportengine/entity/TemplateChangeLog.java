package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 模板改动审计日志实体
 *
 * <p>对应表: t_template_change_log
 * <p>记录每次模板改动的字段级变更，支持操作追溯。
 */
@Data
@Entity
@Table(name = "t_template_change_log", indexes = {
    @Index(name = "idx_template_id", columnList = "template_id"),
    @Index(name = "idx_template_code", columnList = "template_code"),
    @Index(name = "idx_changed_at", columnList = "changed_at"),
    @Index(name = "idx_operation", columnList = "operation")
})
public class TemplateChangeLog {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 模板 ID */
    @Column(name = "template_id", nullable = false)
    private Long templateId;

    /** 模板编码 */
    @Column(name = "template_code", nullable = false, length = 50)
    private String templateCode;

    /** 操作类型: CREATE/UPDATE/PUBLISH/ROLLBACK/OFFLINE/DELETE/UNPUBLISH */
    @Column(nullable = false, length = 20)
    private String operation;

    /** 变更字段名（字段级变更时记录） */
    @Column(name = "field_name", length = 100)
    private String fieldName;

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

    public static final String OP_CREATE = "CREATE";
    public static final String OP_UPDATE = "UPDATE";
    public static final String OP_PUBLISH = "PUBLISH";
    public static final String OP_ROLLBACK = "ROLLBACK";
    public static final String OP_OFFLINE = "OFFLINE";
    public static final String OP_DELETE = "DELETE";
    public static final String OP_UNPUBLISH = "UNPUBLISH";
}
