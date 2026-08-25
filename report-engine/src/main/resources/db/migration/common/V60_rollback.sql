-- V60 回滚: 主表恢复版本 1 content，删除版本 2 记录
-- 先恢复主表（从版本表 v1 取回原 content）
UPDATE t_agent_prompt p
JOIN (SELECT agent_code, content FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '1') v
  ON v.agent_code = p.agent_code
SET p.content = v.content,
    p.version = '1',
    p.updated_at = NOW(),
    p.updated_by = 'system'
WHERE p.agent_code = 'xqzd_d1_report';

-- 删除 v2 记录
DELETE FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '2';