package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * ATB 组件定义主表实体 — 一个组件一行，只承载当前发布版（数据库设计 §4.1）。
 *
 * <p>对应表: t_atb_component_definition
 * <p>payload 整存拍板：索引列（code/category/container/renderer_key/status/version）之外全部进 payload JSON。
 */
@Data
@Entity
@Table(name = "t_atb_component_definition", indexes = {
    @Index(name = "uk_atb_comp_code", columnList = "component_code"),
    @Index(name = "idx_atb_comp_cat_status", columnList = "category, status")
})
public class AtbComponentDefinition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 组件编码 ^[a-z][a-z0-9_]*$，唯一 */
    @Column(name = "component_code", nullable = false, length = 64)
    private String componentCode;

    /** 组件中文名（编辑器组件栏） */
    @Column(nullable = false, length = 100)
    private String name;

    /** 分类: basic/business/agent/layout */
    @Column(nullable = false, length = 20)
    private String category;

    /** 是否容器组件(可有children): 0否/1是 */
    @Column(nullable = false)
    private Integer container = 0;

    /** 渲染器键: freemarker=通用片段渲染, 其他=RendererRegistry Bean名 */
    @Column(name = "renderer_key", nullable = false, length = 50)
    private String rendererKey = "freemarker";

    /** 0未发布/1已发布/2已下线 */
    @Column(nullable = false)
    private Integer status = 0;

    /** 当前发布版业务版本 v{大}.{小}（仅展示，排序用版本表 id） */
    @Column(nullable = false, length = 32)
    private String version = "v1.0";

    /** 完整定义JSON: description/icon/allowedChildren/template/propsSchema/defaultProps/dataSchema/styleSchema/sampleData */
    @Column(nullable = false, columnDefinition = "JSON")
    private String payload;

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
        if (container == null) container = 0;
        if (status == null) status = 0;
        if (version == null) version = "v1.0";
        if (rendererKey == null) rendererKey = "freemarker";
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
