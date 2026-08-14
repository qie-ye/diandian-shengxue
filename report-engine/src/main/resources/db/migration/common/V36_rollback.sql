-- V36 回滚 SQL
-- 提示词版本管理四表删除（数据由 V37 种子生成，回滚一并清除）
DROP TABLE IF EXISTS t_agent_prompt_change_log;
DROP TABLE IF EXISTS t_agent_prompt_draft;
DROP TABLE IF EXISTS t_agent_prompt_version;
DROP TABLE IF EXISTS t_agent_prompt;
