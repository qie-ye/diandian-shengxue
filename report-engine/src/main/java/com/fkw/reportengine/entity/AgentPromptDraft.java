package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 提示词草稿实体 — 每 agent 至多一行，可覆盖。
 *
 * <p>对应表: t_agent_prompt_draft
 * <p>revision = 乐观锁，每次 save +1；publish 门禁失败时 revision 不增、内容保留（设计 §四.3）。
 */
@Data
@Entity
@Table(name = "t_agent_prompt_draft", indexes = {
    @Index(name = "uk_draft_code", columnList = "agent_code")
})
public class AgentPromptDraft {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Agent 编码 */
    @Column(name = "agent_code", nullable = false, length = 64)
    private String agentCode;

    /** 草稿正文 */
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;

    /** 草稿基于的发布版本 */
    @Column(name = "base_version", nullable = false, length = 32)
    private String baseVersion;

    /** 乐观锁，每次 save +1（门禁失败不增） */
    @Column(nullable = false)
    private Integer revision = 1;

    /** 最近更新人 */
    @Column(name = "updated_by", length = 50)
    private String updatedBy;

    /** 最近更新时间 */
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (revision == null) revision = 1;
        if (updatedAt == null) updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
