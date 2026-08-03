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

    /** 主键ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联的模板ID */
    @Column(name = "template_id", nullable = false)
    private Long templateId;

    /** 章节编码（模板内唯一，如"sec_header"、"sec_analysis"） */
    @Column(name = "section_code", nullable = false, length = 50)
    private String sectionCode;

    /** 章节名称（如"报告头部"、"志愿分析"） */
    @Column(name = "section_name", nullable = false, length = 100)
    private String sectionName;

    /** 章节类型编码，关联 SectionType.typeCode */
    @Column(name = "type_code", nullable = false, length = 50)
    private String typeCode;

    /** 最低可见等级（用户level >= minLevel时可见） */
    @Column(name = "min_level")
    private Integer minLevel = 1;

    /** 渲染顺序（数字越小越靠前） */
    @Column(name = "render_order")
    private Integer renderOrder = 0;

    /** 是否AI生成（0=否, 1=是） */
    @Column(name = "ai_generated")
    private Integer aiGenerated = 0;

    /** AI权重（用于多AI章节的排序/重要性） */
    @Column(name = "ai_weight")
    private Double aiWeight = 0.0;

    /** 自定义配置（JSON），覆盖 SectionType 的默认配置 */
    @Column(name = "custom_config", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String customConfig;

    /** 创建时间 */
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /** 更新时间 */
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
