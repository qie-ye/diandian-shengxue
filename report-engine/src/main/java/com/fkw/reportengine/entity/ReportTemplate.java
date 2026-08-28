package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * 报告模板实体
 *
 * 对应表: t_report_template
 * 核心字段: template_code(唯一), html_content(FreeMarker模板), data_source_config(数据源配置)
 */
@Data
@Entity
@Table(name = "t_report_template", indexes = {
    @Index(name = "idx_category_status", columnList = "category, status"),
    @Index(name = "idx_code", columnList = "template_code"),
    @Index(name = "idx_version", columnList = "version")
})
@com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
public class ReportTemplate {

    /** 主键ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 模板编码，唯一标识（如"report_zy_analysis"） */
    @Column(name = "template_code", nullable = false, unique = true, length = 50)
    private String templateCode;

    /** 模板名称（如"志愿分析报告"） */
    @Column(name = "template_name", nullable = false, length = 200)
    private String templateName;

    /** 模板分类（如"report"、"email"） */
    @Column(nullable = false, length = 50)
    private String category;

    /** HTML模板内容（FreeMarker语法） */
    @Column(name = "html_content", nullable = false, columnDefinition = "LONGTEXT")
    private String htmlContent;

    /** CSS样式内容 */
    @Column(name = "css_content", columnDefinition = "TEXT")
    private String cssContent;

    /** 变量契约（JSON），定义模板期望的输入变量及类型 */
    @Column(name = "variables_contract", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String variablesContract;

    /** 预览数据（JSON），模板编辑器的示例数据 */
    @Column(name = "preview_data", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String previewData;

    /** 数据源配置（JSON），定义模板各变量对应的数据来源 */
    @Column(name = "data_source_config", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String dataSourceConfig;

    /** AI Schema（JSON），定义AI生成内容的输出格式 */
    @Column(name = "ai_schema", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String aiSchema;

    /** Agent编排配置（JSON），驱动 GenericAgentOrchestrator（TASK-202/204） */
    @Column(name = "agent_config", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String agentConfig;

    /** 事实核查配置（JSON） */
    @Column(name = "fact_check_config", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String factCheckConfig;

    /** 降级兜底配置（JSON），数据源失败时的备用方案 */
    @Column(name = "fallback_config", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String fallbackConfig;

    /** 纠错模型名称（如"qwen-turbo"） */
    @Column(name = "correction_model", length = 50)
    private String correctionModel = "qwen-turbo";

    /** 当前版本号 */
    @Column(nullable = false, length = 20)
    private String version = "v1.0";

    /** PDF渲染引擎（配置驱动，AGENTS.md 红线：禁 templateCode 字面量分支）；openhtmltopdf|chromium */
    @Column(name = "pdf_engine", length = 20, nullable = false)
    private String pdfEngine = "openhtmltopdf";

    /** PDF 页眉文本（配置驱动；支持 {reportTitle} 占位符；空=不渲染；仅 chromium 引擎生效） */
    @Column(name = "pdf_header", length = 255)
    private String pdfHeader;

    /** PDF 页脚文本（配置驱动；支持 {page}/{total} 占位符；空=不渲染；仅 chromium 引擎生效） */
    @Column(name = "pdf_footer", length = 255)
    private String pdfFooter;

    /** 模板状态（0=草稿, 1=灰度, 2=已发布） */
    @Column(nullable = false)
    private Integer status = 0;

    /** 版本灰度百分比（0-100，0表示不灰度） */
    @Column(name = "version_gray_percent")
    private Integer versionGrayPercent = 0;

    /** Agent模式灰度百分比（0-100，0表示不使用Agent） */
    @Column(name = "agent_gray_percent")
    private Integer agentGrayPercent = 0;

    /** 关联的主题ID */
    @Column(name = "theme_id")
    private Long themeId;

    /** 已发布的版本号列表（JSON数组） */
    @Column(name = "published_versions", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String publishedVersions;

    /** 创建人ID */
    @Column(name = "created_by")
    private Long createdBy;

    /** 创建时间 */
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /** 最后修改人ID */
    @Column(name = "updated_by")
    private Long updatedBy;

    /** 最后修改时间 */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** 发布时间 */
    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    // ========== 业务方法 ==========

    /**
     * 是否已发布
     */
    public boolean isPublished() {
        return this.status != null && this.status == 2;
    }

    /**
     * 是否灰度中
     */
    public boolean isGray() {
        return this.status != null && this.status == 1;
    }

    /**
     * 是否草稿
     */
    public boolean isDraft() {
        return this.status == null || this.status == 0;
    }

    /**
     * 是否启用Agent模式
     */
    public boolean isAgentEnabled() {
        return this.agentGrayPercent != null && this.agentGrayPercent > 0;
    }
}
