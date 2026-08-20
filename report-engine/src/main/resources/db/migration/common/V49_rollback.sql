-- V49 回滚：B2 批 4 个 zy 的 output_schema 置回 NULL（恢复未声明态）
UPDATE t_agent_prompt SET output_schema = NULL
WHERE agent_code IN ('zy_rationality', 'zy_employment', 'zy_major_insight', 'zy_recommend');

UPDATE t_agent_prompt_version v
JOIN t_agent_prompt p ON p.agent_code = v.agent_code AND p.version = v.version
SET v.output_schema = NULL
WHERE p.agent_code IN ('zy_rationality', 'zy_employment', 'zy_major_insight', 'zy_recommend');
