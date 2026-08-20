package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 提示词版本快照实体 — 不可变；自增 id = 内部单调序。
 *
 * <p>对应表: t_agent_prompt_version
 * <p>排序/查询/归因一律用自增 id；version 字符串（v{大}.{小}）仅展示与业务引用，禁字符串比较。
 * <p>冒烟状态 smoke_status ∈ {NOT_RUN, RUNNING, PASS, WARN, FAIL}；
 * smoke_run_id 幂等：仅最新 run 可写结果（设计 §四.5）。
 */
@Data
@Entity
@Table(name = "t_agent_prompt_version", indexes = {
    @Index(name = "uk_prompt_ver", columnList = "agent_code, version"),
    @Index(name = "idx_prompt_ver_agent", columnList = "agent_code")
})
public class AgentPromptVersion {

    /** 主键 ID（内部单调序，排序/归因用它） */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Agent 编码 */
    @Column(name = "agent_code", nullable = false, length = 64)
    private String agentCode;

    /** 业务版本号 v{大}.{小}（数值递增，禁字符串比较） */
    @Column(nullable = false, length = 32)
    private String version;

    /** 该版本正文（不含全局约束） */
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;

    /** 该版本输出契约快照（V46 加列；NULL=未声明，合法态） */
    @Column(name = "output_schema", columnDefinition = "JSON")
    private String outputSchema;

    /** 冒烟状态: NOT_RUN/RUNNING/PASS/WARN/FAIL */
    @Column(name = "smoke_status", nullable = false, length = 16)
    private String smokeStatus = "NOT_RUN";

    /** 最近一次冒烟完成时间 */
    @Column(name = "smoke_at")
    private LocalDateTime smokeAt;

    /** 最近一次冒烟任务 id（仅最新 run 可写结果） */
    @Column(name = "smoke_run_id", length = 64)
    private String smokeRunId;

    /** 发布时间 */
    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    /** 创建人 */
    @Column(name = "created_by", length = 50)
    private String createdBy;

    /** 创建时间 */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (smokeStatus == null) smokeStatus = "NOT_RUN";
    }
}
