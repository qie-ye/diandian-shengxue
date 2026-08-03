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

    /** 类型编码，主键（如"ai_advice"、"data_table"、"static_header"） */
    @Id
    @Column(name = "type_code", length = 50)
    private String typeCode;

    /** 类型名称（如"AI建议"、"数据表格"、"静态头部"） */
    @Column(name = "type_name", nullable = false, length = 100)
    private String typeName;

    /** 分类（AI/DATA/STATIC） */
    @Column(nullable = false, length = 20)
    private String category;

    /** 默认Prompt模板（AI类型使用） */
    @Column(name = "default_prompt", columnDefinition = "TEXT")
    private String defaultPrompt;

    /** 输出Schema（JSON），定义AI输出的结构化格式 */
    @Column(name = "output_schema", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String outputSchema;

    /** 校验规则（JSON） */
    @Column(name = "validation_rules", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String validationRules;

    /** 降级兜底文本，AI生成失败时使用 */
    @Column(name = "fallback_text", columnDefinition = "TEXT")
    private String fallbackText;

    /** 模型配置（JSON），如temperature、max_token等 */
    @Column(name = "model_config", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String modelConfig;

    /** 默认HTML片段，用于编辑器初始化 */
    @Column(name = "default_html", columnDefinition = "TEXT")
    private String defaultHtml;

    /** 必需的变量列表（JSON数组），如["studentName","totalScore"] */
    @Column(name = "required_variables", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String requiredVariables;

    /** 创建时间 */
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /** 更新时间 */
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
