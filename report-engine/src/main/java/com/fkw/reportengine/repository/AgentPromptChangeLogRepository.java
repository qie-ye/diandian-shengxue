package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AgentPromptChangeLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 提示词改动日志数据访问层 — 对应表 t_agent_prompt_change_log。
 */
@Repository
public interface AgentPromptChangeLogRepository extends JpaRepository<AgentPromptChangeLog, Long> {

    /** 按 agentCode 查改动日志（时间倒序） */
    List<AgentPromptChangeLog> findByAgentCodeOrderByChangedAtDesc(String agentCode);
}
