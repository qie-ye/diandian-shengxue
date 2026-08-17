-- ============================================================
-- V43 回滚：删除志愿分析 4 个智能体的提示词登记（主表 + 版本快照）
-- 说明：仅删除本版本登记的 4 条（module=志愿分析 且 agent_code 前缀 zy_ 的 4 个预置），
--      不触碰用户新建的志愿分析智能体（其 agent_code 为 zy_ 前缀但 id 更大，按 agent_code 精确删除）。
-- 回滚后 ReportAgentBuilder 自动回退 Java 硬编码提示词（DB 优先读取无记录即兜底）。
-- ============================================================

-- 版本快照（先删子表）
DELETE FROM t_agent_prompt_version
WHERE agent_code IN ('zy_rationality', 'zy_employment', 'zy_major_insight', 'zy_recommend');

-- 主表
DELETE FROM t_agent_prompt
WHERE agent_code IN ('zy_rationality', 'zy_employment', 'zy_major_insight', 'zy_recommend');

-- 改动日志（若存在）
DELETE FROM t_agent_prompt_change_log
WHERE agent_code IN ('zy_rationality', 'zy_employment', 'zy_major_insight', 'zy_recommend');
