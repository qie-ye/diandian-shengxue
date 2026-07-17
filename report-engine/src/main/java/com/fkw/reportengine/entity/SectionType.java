package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * Section类型预定义库实体
 * 
 * 对应表: t_section_type
 * 预定义6种类型: ai_advice/ai_analysis/ai_policy/data_table/static_header/static_footer
 */
@Data
@Entity
@Table(name = "t_section_type")
public class SectionType {

    @Id
    @Column(name = "type_code", length = 50)
    private String typeCode;

    @Column(name = "type_name", nullable = false, length = 100)
    private String typeName;

    @Column(nullable = false, length = 20)
    private String category;

    @Column(name = "default_prompt", columnDefinition = "TEXT")
    private String defaultPrompt;

    @Column(name = "output_schema", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String outputSchema;

    @Column(name = "validation_rules", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String validationRules;

    @Column(name = "fallback_text", columnDefinition = "TEXT")
    private String fallbackText;

    @Column(name = "model_config", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String modelConfig;

    @Column(name = "default_html", columnDefinition = "TEXT")
    private String defaultHtml;

    @Column(name = "required_variables", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String requiredVariables;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // ========== 便捷方法 ==========

    /**
     * 是否AI类型
     */
    public boolean isAiType() {
        return "AI".equals(this.category);
    }

    /**
     * 是否数据类型
     */
    public boolean isDataType() {
        return "DATA".equals(this.category);
    }

    /**
     * 是否静态类型
     */
    public boolean isStaticType() {
        return "STATIC".equals(this.category);
    }
}
