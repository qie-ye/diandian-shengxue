-- V89 回滚：主表恢复 v8 content，删除 v9 版本记录
UPDATE t_agent_prompt p
JOIN (SELECT content, output_schema FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '8') v
  ON v.agent_code = p.agent_code
SET p.content = v.content,
    p.output_schema = v.output_schema,
    p.version = '8',
    p.updated_at = NOW(),
    p.updated_by = 'system'
WHERE p.agent_code = 'xqzd_d1_report';

DELETE FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report' AND version = '9';