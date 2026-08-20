package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * ATB 编排模板主表实体 — 一个模板一行，只承载当前发布版（数据库设计 §5.1）。
 *
 * <p>对应表: t_atb_template
 * <p>V1 无灰度拍板：status 仅 0未发布/1已发布/2已下线。
 * <p>agent_config = 派生列（树→AgentConfigDeriver，outputKey=agentCode，编排器直接消费，前端只读）。
 */
@Data
@Entity
@Table(name = "t_atb_template", indexes = {
    @Index(name = "uk_atb_tpl_code", columnList = "template_code"),
    @Index(name = "idx_atb_tpl_cat_status", columnList = "category, status")
})
public class AtbTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 模板编码 ^[a-z][a-z0-9_]*$ */
    @Column(name = "template_code", nullable = false, length = 64)
    private String templateCode;

    /** 模板中文名 */
    @Column(name = "template_name", nullable = false, length = 200)
    private String templateName;

    /** 分类: VOLUNTEER/EVALUATION/DIAGNOSIS/SUBJECT/MULTI（沿用旧域枚举） */
    @Column(nullable = false, length = 50)
    private String category;

    /** 用途说明 */
    @Column(length = 500)
    private String description;

    /** 0未发布/1已发布/2已下线（V1 无灰度，发布即全量） */
    @Column(nullable = false)
    private Integer status = 0;

    /** 当前发布版业务版本（仅展示，排序用版本表 id） */
    @Column(nullable = false, length = 32)
    private String version = "v1.0";

    /** 当前发布版 Component Tree JSON（page 根+组件实例树）；从未发布=初始空树 */
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;

    /** 派生列：树→AgentConfig JSON（outputKey=agentCode），编排器直接消费，前端只读 */
    @Column(name = "agent_config", columnDefinition = "JSON")
    private String agentConfig;

    /** 最近发布时间 */
    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "created_by", length = 50)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_by", length = 50)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
        if (status == null) status = 0;
        if (version == null) version = "v1.0";
        if (content == null) content = "{\"type\":\"page\",\"props\":{\"width\":750},\"children\":[]}";
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
