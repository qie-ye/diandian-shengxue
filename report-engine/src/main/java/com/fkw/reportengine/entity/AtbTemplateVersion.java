package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * ATB 模板版本快照实体 — 不可变；自增 id = 内部单调序（数据库设计 §5.3）。
 *
 * <p>对应表: t_atb_template_version
 * <p>component_refs = 快照时组件版本清单（审计用，运行时不消费）；agent_config = 该版本派生快照；
 * smoke 三件套（status/at/run_id）供 B205 冒烟写入。
 */
@Data
@Entity
@Table(name = "t_atb_template_version", indexes = {
    @Index(name = "uk_atb_tpl_ver", columnList = "template_id, version"),
    @Index(name = "idx_atb_tpl_ver_tid", columnList = "template_id")
})
public class AtbTemplateVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联 t_atb_template.id */
    @Column(name = "template_id", nullable = false)
    private Long templateId;

    /** 模板编码（冗余，快照自包含） */
    @Column(name = "template_code", nullable = false, length = 64)
    private String templateCode;

    /** 业务版本 v{大}.{小}（数值递增，禁字符串比较） */
    @Column(nullable = false, length = 32)
    private String version;

    /** 该版本 Component Tree JSON 快照（不可变） */
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;

    /** 快照时组件版本清单 [{componentCode,definitionVersionId,version}]（审计用，运行时不消费） */
    @Column(name = "component_refs", columnDefinition = "JSON")
    private String componentRefs;

    /** 该版本派生 agent_config 快照 */
    @Column(name = "agent_config", columnDefinition = "JSON")
    private String agentConfig;

    /** 冒烟状态: NOT_RUN/RUNNING/PASS/WARN/FAIL */
    @Column(name = "smoke_status", nullable = false, length = 16)
    private String smokeStatus = "NOT_RUN";

    /** 最近冒烟完成时间 */
    @Column(name = "smoke_at")
    private LocalDateTime smokeAt;

    /** 最近冒烟任务 id（仅最新 run 可写结果） */
    @Column(name = "smoke_run_id", length = 64)
    private String smokeRunId;

    /** 发布时间 */
    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "created_by", length = 50)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (smokeStatus == null) smokeStatus = "NOT_RUN";
    }
}
