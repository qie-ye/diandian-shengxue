package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * ATB 模板草稿实体 — 每模板至多一行（数据库设计 §5.2）。
 *
 * <p>对应表: t_atb_template_draft
 * <p>revision = 乐观锁，每次 save +1；publish 门禁失败 revision 不增、内容保留（v1.3 §四.3）。
 */
@Data
@Entity
@Table(name = "t_atb_template_draft", indexes = {
    @Index(name = "uk_atb_tpl_draft", columnList = "template_id")
})
public class AtbTemplateDraft {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联 t_atb_template.id */
    @Column(name = "template_id", nullable = false)
    private Long templateId;

    /** 草稿 Component Tree JSON */
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;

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
