package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * ATB 组件草稿实体 — 每组件至多一行（数据库设计 §4.2）。
 *
 * <p>对应表: t_atb_component_definition_draft
 * <p>revision = 乐观锁，每次 save +1；publish 门禁失败（含兼容性 FAIL）revision 不增。
 */
@Data
@Entity
@Table(name = "t_atb_component_definition_draft", indexes = {
    @Index(name = "uk_atb_comp_draft", columnList = "component_code")
})
public class AtbComponentDefinitionDraft {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 组件编码 */
    @Column(name = "component_code", nullable = false, length = 64)
    private String componentCode;

    /** 草稿完整定义JSON（与主表 payload 同构，含 template 片段） */
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String payload;

    /** 草稿基于的发布版本 */
    @Column(name = "base_version", nullable = false, length = 32)
    private String baseVersion;

    /** 乐观锁，每次 save +1（门禁失败不增） */
    @Column(nullable = false)
    private Integer revision = 1;

    @Column(name = "updated_by", length = 50)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (revision == null) revision = 1;
        if (updatedAt == null) updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
