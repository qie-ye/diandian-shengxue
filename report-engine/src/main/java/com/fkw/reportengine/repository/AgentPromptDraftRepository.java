package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AgentPromptDraft;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 提示词草稿数据访问层 — 对应表 t_agent_prompt_draft。
 */
@Repository
public interface AgentPromptDraftRepository extends JpaRepository<AgentPromptDraft, Long> {

    /** 按 agentCode 查草稿（每 agent 至多一行） */
    Optional<AgentPromptDraft> findByAgentCode(String agentCode);

    /** 删除指定 agent 的草稿 */
    void deleteByAgentCode(String agentCode);
}
