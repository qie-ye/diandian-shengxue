package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 模板版本快照实体
 *
 * 对应表: t_template_version
 * 每次发布模板时自动创建版本快照，保存该版本完整的HTML内容、CSS和数据源配置。
 * 用于版本回滚和历史对比，与 ReportTemplate 通过 template_id + version 关联。
 */
@Data
@Entity
@Table(name = "t_template_version", indexes = {
    @Index(name = "idx_tv_template", columnList = "template_id"),
    @Index(name = "idx_tv_code_version", columnList = "template_code, version")
})
public class TemplateVersion {

    /** 主键ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联的模板ID */
    @NotNull
    @Column(name = "template_id", nullable = false)
    private Long templateId;

    /** 模板编码（冗余字段，便于查询） */
    @NotBlank
    @Column(name = "template_code", nullable = false, length = 50)
    private String templateCode;

    /** 模板名称（快照时的名称） */
    @NotBlank
    @Column(name = "template_name", nullable = false, length = 200)
    private String templateName;

    /** 模板分类 */
    @NotBlank
    @Column(nullable = false, length = 50)
    private String category;

    /** 快照时的HTML模板内容 */
    @NotBlank
    @Column(name = "html_content", nullable = false, columnDefinition = "LONGTEXT")
    private String htmlContent;

    /** 快照时的CSS样式 */
    @Column(name = "css_content", columnDefinition = "TEXT")
    private String cssContent;

    /** 快照时的数据源配置（JSON） */
    @Column(name = "data_source_config", columnDefinition = "JSON")
    private String dataSourceConfig;

    /** 版本号（如"v1.0"、"v2.1"） */
    @NotBlank
    @Column(nullable = false, length = 50)
    private String version;

    /** 版本状态（0=草稿, 1=灰度, 2=已发布） */
    @Column(name = "status", nullable = false)
    private Integer status;

    /** 快照创建时间 */
    @NotNull
    @Column(name = "snapshot_at", nullable = false)
    private LocalDateTime snapshotAt;
}
