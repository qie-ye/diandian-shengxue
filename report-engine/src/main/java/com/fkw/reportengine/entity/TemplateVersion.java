package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_template_version", indexes = {
    @Index(name = "idx_tv_template", columnList = "template_id"),
    @Index(name = "idx_tv_code_version", columnList = "template_code, version")
})
public class TemplateVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(name = "template_id", nullable = false)
    private Long templateId;

    @NotBlank
    @Column(name = "template_code", nullable = false, length = 50)
    private String templateCode;

    @NotBlank
    @Column(name = "template_name", nullable = false, length = 200)
    private String templateName;

    @NotBlank
    @Column(nullable = false, length = 50)
    private String category;

    @NotBlank
    @Column(name = "html_content", nullable = false, columnDefinition = "LONGTEXT")
    private String htmlContent;

    @Column(name = "css_content", columnDefinition = "TEXT")
    private String cssContent;

    @Column(name = "data_source_config", columnDefinition = "JSON")
    private String dataSourceConfig;

    @NotBlank
    @Column(nullable = false, length = 50)
    private String version;

    @Column(name = "status", nullable = false)
    private Integer status;

    @NotNull
    @Column(name = "snapshot_at", nullable = false)
    private LocalDateTime snapshotAt;
}
