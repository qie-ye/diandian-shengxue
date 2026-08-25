-- V61 回滚: 主表恢复版本 2 content，删除版本 3 记录
UPDATE t_agent_prompt p
JOIN (SELECT agent_code, content FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '2') v
  ON v.agent_code = p.agent_code
SET p.content = v.content,
    p.version = '2',
    p.updated_at = NOW(),
    p.updated_by = 'system'
WHERE p.agent_code = 'xqzd_d1_report';

DELETE FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '3';