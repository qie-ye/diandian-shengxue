package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * ATB 组件版本快照实体 — 不可变；自增 id = 内部单调序（数据库设计 §4.3）。
 *
 * <p>对应表: t_atb_component_definition_version
 * <p>smoke 三件套预留 P2（V1 恒 NOT_RUN）。
 */
@Data
@Entity
@Table(name = "t_atb_component_definition_version", indexes = {
    @Index(name = "uk_atb_comp_ver", columnList = "component_code, version"),
    @Index(name = "idx_atb_comp_ver_code", columnList = "component_code")
})
public class AtbComponentDefinitionVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 组件编码 */
    @Column(name = "component_code", nullable = false, length = 64)
    private String componentCode;

    /** 业务版本 v{大}.{小}（数值递增，禁字符串比较） */
    @Column(nullable = false, length = 32)
    private String version;

    /** 该版本完整定义JSON快照（不可变） */
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String payload;

    /** 组件级冒烟(P2启用): NOT_RUN/RUNNING/PASS/WARN/FAIL */
    @Column(name = "smoke_status", nullable = false, length = 16)
    private String smokeStatus = "NOT_RUN";

    /** 最近冒烟完成时间 */
    @Column(name = "smoke_at")
    private LocalDateTime smokeAt;

    /** 最近冒烟任务id(仅最新run可写结果) */
    @Column(name = "smoke_run_id", length = 64)
    private String smokeRunId;

    /** 发布时间 */
    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "created_by", length = 50)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (smokeStatus == null) smokeStatus = "NOT_RUN";
    }
}
