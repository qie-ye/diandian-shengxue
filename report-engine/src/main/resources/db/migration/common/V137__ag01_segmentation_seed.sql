-- ============================================================
-- V137: 专家知识底座 · AG-01 分段注入映射落库（阶段2，配置驱动）
-- 依据: 分段注入机制（V136）。AG-01 包 12905 字符整包注入 16 个 agent 易超长/不稳；
--       本迁移为 16 个 AG-01 agent 配置 expert_sections（JSON 数组），只注入与其职责相关的段。
--       全部 21 条原则均有 agent 引用；案例 2/5/8 已分配，其余案例保留包内按需补配。
-- 注:   仅配置数据，不改提示词/版本；无该配置的 agent 保持整包注入（向后兼容）。
-- 幂等: 按 agent_code 精确 UPDATE，重复执行零副作用
-- 回滚: V137_rollback.sql（置空 expert_sections）
-- ============================================================

UPDATE t_agent_prompt SET expert_sections = '["原则 1","原则 2","原则 3","原则 4","原则 5","原则 6","原则 8","案例 2"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'zy_recommend';
UPDATE t_agent_prompt SET expert_sections = '["原则 9","原则 10","原则 11","原则 17","原则 18","案例 8"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'zy_major_insight';
UPDATE t_agent_prompt SET expert_sections = '["原则 8","原则 9","原则 15","原则 16","原则 18","案例 2"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'zy_employment';
UPDATE t_agent_prompt SET expert_sections = '["原则 1","原则 2","原则 3","原则 7","原则 8"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'sxpg_positioning';
UPDATE t_agent_prompt SET expert_sections = '["原则 3","原则 4","原则 5","原则 6","原则 12","原则 13","案例 5"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'sxpg_college_recommend';
UPDATE t_agent_prompt SET expert_sections = '["原则 3","原则 7","原则 8","原则 9","原则 20"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'sxpg_advice';
UPDATE t_agent_prompt SET expert_sections = '["原则 8","原则 9","原则 19"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'dysx_pathway_overview';
UPDATE t_agent_prompt SET expert_sections = '["原则 9","原则 14","原则 17","原则 19","原则 21"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'dysx_pathway_interp';
UPDATE t_agent_prompt SET expert_sections = '["原则 7","原则 8","原则 9","原则 19","原则 20"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'dysx_plan';
UPDATE t_agent_prompt SET expert_sections = '["原则 9","原则 10"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'xkpt_combination_recommend';
UPDATE t_agent_prompt SET expert_sections = '["原则 9","原则 10","原则 17"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'xkpt_combination_compare';
UPDATE t_agent_prompt SET expert_sections = '["原则 9","原则 10","原则 17","原则 20"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'xkpt_advice';
UPDATE t_agent_prompt SET expert_sections = '["原则 3","原则 7","原则 8"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'xqzd_gap';
UPDATE t_agent_prompt SET expert_sections = '["原则 3","原则 7","原则 20"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'xqzd_improve';
UPDATE t_agent_prompt SET expert_sections = '["原则 8","原则 9","原则 10","原则 11","原则 17"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'xqzd_major';
UPDATE t_agent_prompt SET expert_sections = '["原则 3","原则 7","原则 8","原则 9","原则 20"]', updated_at = NOW(), updated_by = 'system' WHERE agent_code = 'xqzd_plan';
