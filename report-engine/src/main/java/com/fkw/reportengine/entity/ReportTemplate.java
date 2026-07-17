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
public class ReportTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "template_code", nullable = false, unique = true, length = 50)
    private String templateCode;

    @Column(name = "template_name", nullable = false, length = 200)
    private String templateName;

    @Column(nullable = false, length = 50)
    private String category;

    @Column(name = "html_content", nullable = false, columnDefinition = "LONGTEXT")
    private String htmlContent;

    @Column(name = "css_content", columnDefinition = "TEXT")
    private String cssContent;

    @Column(name = "variables_contract", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String variablesContract;

    @Column(name = "preview_data", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String previewData;

    @Column(name = "data_source_config", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String dataSourceConfig;

    @Column(name = "ai_schema", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String aiSchema;

    @Column(name = "fact_check_config", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String factCheckConfig;

    @Column(name = "fallback_config", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String fallbackConfig;

    @Column(name = "correction_model", length = 50)
    private String correctionModel = "qwen-turbo";

    @Column(nullable = false, length = 20)
    private String version = "v1.0";

    @Column(nullable = false)
    private Integer status = 0;

    @Column(name = "version_gray_percent")
    private Integer versionGrayPercent = 0;

    @Column(name = "agent_gray_percent")
    private Integer agentGrayPercent = 0;

    @Column(name = "theme_id")
    private Long themeId;

    @Column(name = "published_versions", columnDefinition = "JSON")
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    private String publishedVersions;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_by")
    private Long updatedBy;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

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
