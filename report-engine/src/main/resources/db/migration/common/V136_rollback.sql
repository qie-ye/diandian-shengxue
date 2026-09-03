-- ============================================================
-- V136 回滚：移除 t_agent_prompt.expert_sections 列（分段注入配置）
-- ============================================================

ALTER TABLE t_agent_prompt DROP COLUMN expert_sections;
