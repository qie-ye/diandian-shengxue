package com.fkw.reportengine.audit;

import com.fkw.reportengine.appscope.agent.AgentMeta;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Agent 执行日志服务 — 质量埋点落库（TASK-205）。
 *
 * <p>异步批量写入 agent_execution_log，不进 reactive 主链；
 * 写库失败只记 warn 日志，不影响任务结果。日志不含学生明细（姓名/学校/成绩）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentExecutionLogService {

    private final JdbcTemplate jdbcTemplate;

    /**
     * 异步批量写入 AgentMeta 列表。
     * 由编排器在汇总阶段调用；写库异常不抛出（降级仅 warn）。
     */
    @Async("auditExecutor")
    public void saveAllAsync(List<AgentMeta> metaList) {
        if (metaList == null || metaList.isEmpty()) {
            return;
        }
        try {
            Timestamp now = Timestamp.valueOf(LocalDateTime.now());
            for (AgentMeta m : metaList) {
                // overall 汇总行不入库（非真实 Agent）
                if (m.getAgentCode() == null || "overall".equals(m.getAgentCode())) {
                    continue;
                }
                jdbcTemplate.update("""
                    INSERT INTO agent_execution_log
                      (task_id, template_code, agent_code, prompt_version, model,
                       status, latency_ms, tokens_in, tokens_out, output_length,
                       fallback_type, error_msg, create_time)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, m.getTaskId(), m.getTemplateCode(), m.getAgentCode(),
                        m.getPromptVersion(), m.getModel(), m.getStatus(),
                        m.getLatencyMs(), m.getTokensIn(), m.getTokensOut(), m.getOutputLength(),
                        m.getFallbackType(), truncate(m.getErrorMessage()), now);
            }
            log.info("[AgentExecutionLog] 异步写入 {} 条 Agent 执行日志", metaList.size());
        } catch (Exception e) {
            log.warn("[AgentExecutionLog] 写入失败(非致命): {}", e.getMessage());
        }
    }

    private String truncate(String s) {
        if (s == null) return null;
        return s.length() > 512 ? s.substring(0, 512) : s;
    }
}
