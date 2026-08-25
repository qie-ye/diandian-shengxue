-- V70 回滚: 主表恢复 v3 content，删除 v4 记录
UPDATE t_agent_prompt p
JOIN (SELECT agent_code, content FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '3') v
  ON v.agent_code = p.agent_code
SET p.content = v.content,
    p.version = '3',
    p.updated_at = NOW(),
    p.updated_by = 'system'
WHERE p.agent_code = 'xqzd_d1_report';

DELETE FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '4';