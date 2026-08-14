package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AgentPromptVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 提示词版本快照数据访问层 — 对应表 t_agent_prompt_version。
 *
 * <p>排序/查询一律用自增 id（内部单调序），version 字符串仅展示。
 */
@Repository
public interface AgentPromptVersionRepository extends JpaRepository<AgentPromptVersion, Long> {

    /** 按 agentCode 查版本历史（自增 id 倒序 = 最新在前） */
    List<AgentPromptVersion> findByAgentCodeOrderByIdDesc(String agentCode);

    /** 按 agentCode + 业务版本号查询（唯一） */
    Optional<AgentPromptVersion> findByAgentCodeAndVersion(String agentCode, String version);
}
