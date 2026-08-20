package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * ATB 模板→组件/agent 引用派生表实体（数据库设计 §5.5）。
 *
 * <p>对应表: t_atb_component_ref
 * <p>纯派生数据：save 重建 version_id IS NULL 行；publish 插入版本行；任何时刻可从 content 重建。
 */
@Data
@Entity
@Table(name = "t_atb_component_ref", indexes = {
    @Index(name = "idx_atb_ref_comp", columnList = "component_code"),
    @Index(name = "idx_atb_ref_agent", columnList = "agent_code"),
    @Index(name = "idx_atb_ref_tpl", columnList = "template_id"),
    @Index(name = "idx_atb_ref_ver", columnList = "template_version_id")
})
public class AtbComponentRef {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联 t_atb_template.id */
    @Column(name = "template_id", nullable = false)
    private Long templateId;

    /** 关联 t_atb_template_version.id；NULL=草稿引用（保存时重建） */
    @Column(name = "template_version_id")
    private Long templateVersionId;

    /** 树节点 id（nanoid12） */
    @Column(name = "node_id", nullable = false, length = 16)
    private String nodeId;

    /** 节点引用的组件编码 */
    @Column(name = "component_code", nullable = false, length = 64)
    private String componentCode;

    /** dataSource.type=agent 时的 agentCode（否则 NULL） */
    @Column(name = "agent_code", length = 64)
    private String agentCode;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
