package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 提示词主表实体 — 一个 agent 一行，只承载当前发布版。
 *
 * <p>对应表: t_agent_prompt
 * <p>状态机（设计 §四）：主表只承载发布版；草稿独立表（t_agent_prompt_draft）；
 * 历史版本在 t_agent_prompt_version（不可变快照）。
 * <p>content 只存板块正文，全局约束独立存 Redis（实施计划拍板 #2）。
 */
@Data
@Entity
@Table(name = "t_agent_prompt", indexes = {
    @Index(name = "uk_prompt_code", columnList = "agent_code")
})
public class AgentPrompt {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Agent 编码（如 sxpg_positioning），唯一 */
    @Column(name = "agent_code", nullable = false, length = 64)
    private String agentCode;

    /** 模块: 升学评估/多元升学/选科沙盘/学情诊断 */
    @Column(nullable = false, length = 32)
    private String module;

    /**
     * 角色 Agent 类型（AG-01~05）；业务 Agent 为 NULL（V81 加列）。
     * <p>专家知识底座（V1.1）按此列决定是否注入对应角色专家包前缀。
     */
    @Column(length = 16)
    private String role;

    /**
     * 专家包分段注入配置（V136 加列）：JSON 数组，如 ["原则 1","案例 3"]。
     * NULL/空 = 注入该角色专家包整包（向后兼容）；非空 = 只注入 base（全局约束/导言）+ 所列段（原则/案例块）。
     */
    @Column(name = "expert_sections", length = 1024)
    private String expertSections;

    /** 展示名 */
    @Column(name = "agent_name", length = 100)
    private String agentName;

    /** 用途说明 */
    @Column(length = 500)
    private String description;

    /**
     * 输出契约（受限 JSON Schema 子集，根可为任意 type；NULL=未声明，绑定校验跳过路径校验）。
     * <p>来源: V46 加列（智能体模板编排平台 B203 消费；种子分批落 V48+，D01 机制）。
     */
    @Column(name = "output_schema", columnDefinition = "JSON")
    private String outputSchema;

    /** 当前发布版正文（不含全局约束） */
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;

    /** 展示用业务版本号（v{大}.{小} 数值递增，仅展示/业务引用） */
    @Column(nullable = false, length = 32)
    private String version = "v1.0";

    /** 当前版本发布时间 */
    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    /** 创建人 */
    @Column(name = "created_by", length = 50)
    private String createdBy;

    /** 创建时间 */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** 最近更新人 */
    @Column(name = "updated_by", length = 50)
    private String updatedBy;

    /** 最近更新时间 */
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
