package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 专家知识底座 · 专家包实体（V1.1，管理端知识库管理配套）。
 *
 * <p>对应表: t_expert_package（V123）。
 * <p>角色 AG-01~05 各一行；content 非空 = 运行时的可写来源，NULL = 回退内置模板
 * （resources/expert/principles_cases_AGxx.md，部署内置种子）。
 */
@Data
@Entity
@Table(name = "t_expert_package", indexes = {
    @Index(name = "uk_expert_role", columnList = "role")
})
public class ExpertPackage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 角色（AG-01~AG-05），唯一 */
    @Column(nullable = false, length = 16)
    private String role;

    /** 角色名 */
    @Column(name = "role_name", nullable = false, length = 64)
    private String roleName;

    /** 专家包内容（NULL=未编辑，回退内置模板） */
    @Column(columnDefinition = "LONGTEXT")
    private String content;

    /** 业务版本号（v{大}.{小}） */
    @Column(nullable = false, length = 32)
    private String version = "v1.0";

    /** 最近更新人 */
    @Column(name = "updated_by", length = 50)
    private String updatedBy;

    /** 最近更新时间 */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
