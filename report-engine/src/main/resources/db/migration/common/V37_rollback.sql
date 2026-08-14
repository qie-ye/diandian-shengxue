-- V37 回滚 SQL
-- 清除提示词种子数据（表结构保留，归 V36_rollback 删除）
DELETE FROM t_agent_prompt_version;
DELETE FROM t_agent_prompt;
