-- V81_rollback: 移除角色 Agent 注册与 role 列

DELETE FROM t_agent_prompt_change_log
WHERE agent_code IN ('ag_02_class_teacher', 'ag_04_conclusion_writer');

DELETE FROM t_agent_prompt_version
WHERE agent_code IN ('ag_02_class_teacher', 'ag_04_conclusion_writer');

DELETE FROM t_agent_prompt
WHERE agent_code IN ('ag_02_class_teacher', 'ag_04_conclusion_writer');

ALTER TABLE t_agent_prompt DROP COLUMN role;
