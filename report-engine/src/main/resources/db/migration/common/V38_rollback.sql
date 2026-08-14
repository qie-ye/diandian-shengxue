-- V38 回滚 SQL
-- 提示词中文名回退为 agentCode（V37 种子原状）
UPDATE t_agent_prompt SET agent_name=agent_code, description=CONCAT(module, ' Agent (', agent_code, ')');
