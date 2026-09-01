package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AgentPrompt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 提示词主表数据访问层 — 对应表 t_agent_prompt。
 */
@Repository
public interface AgentPromptRepository extends JpaRepository<AgentPrompt, Long> {

    /** 按 agentCode 查询当前发布版 */
    Optional<AgentPrompt> findByAgentCode(String agentCode);

    /** 按模块查询 */
    List<AgentPrompt> findByModuleOrderByIdAsc(String module);

    /** 按角色查询（AG-01~05，V124 分配；供知识库管理左侧"角色→智能体"映射展示） */
    List<AgentPrompt> findByRoleOrderByAgentCodeAsc(String role);
}
