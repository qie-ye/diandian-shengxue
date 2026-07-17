package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * 模板章节实体
 * 
 * 对应表: t_template_section
 * 每个模板由多个Section组成，支持多级渲染（按用户级别过滤）
 */
@Data
@Entity
@Table(name = "t_template_section", indexes = {
    @Index(name = "idx_template", columnList = "template_id"),
    @Index(name = "idx_type", columnList = "type_code")
}, uniqueConstraints = {
    @UniqueConstraint(name = "uk_template_section", columnNames = {"template_id", "section_code"})
})
public class TemplateSection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "template_id", nullable = false)
    private Long templateId;

    @Column(name = "section_code", nullable = false, length = 50)
    private String sectionCode;

    @Column(name = "section_name", nullable = false, length = 100)
    private String sectionName;

    @Column(name = "type_code", nullable = false, length = 50)
    private String typeCode;

    @Column(name = "min_level")
    private Integer minLevel = 1;

    @Column(name = "render_order")
    private Integer renderOrder = 0;

    @Column(name = "ai_generated")
    private Integer aiGenerated = 0;

    @Column(name = "ai_weight")
    private Double aiWeight = 0.0;

    @Column(name = "custom_config", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String customConfig;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // ========== 便捷方法 ==========

    /**
     * 是否AI生成章节
     */
    public boolean isAiGenerated() {
        return this.aiGenerated != null && this.aiGenerated == 1;
    }

    /**
     * 指定用户级别是否可见
     * 规则: section.minLevel <= userLevel 时可见
     */
    public boolean isVisibleForLevel(int userLevel) {
        return this.minLevel != null && this.minLevel <= userLevel;
    }
}
