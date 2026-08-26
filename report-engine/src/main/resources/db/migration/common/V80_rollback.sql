-- V80_rollback: 移除 xqzd_d1_report output_schema 契约登记（回退 v7 -> v6）

UPDATE t_agent_prompt
SET output_schema = NULL, version = '6', updated_by = 'SYSTEM', updated_at = NOW()
WHERE agent_code = 'xqzd_d1_report';

DELETE FROM t_agent_prompt_version
WHERE agent_code = 'xqzd_d1_report' AND version = '7';

DELETE FROM t_agent_prompt_change_log
WHERE agent_code = 'xqzd_d1_report' AND reason = 'ADD_OUTPUT_SCHEMA';
