-- ============================================================
-- V137 回滚：清空 AG-01 分段注入映射（16 个 agent），恢复整包注入（向后兼容）
-- ============================================================

UPDATE t_agent_prompt SET expert_sections = NULL, updated_at = NOW(), updated_by = 'system'
WHERE agent_code IN (
  'zy_recommend','zy_major_insight','zy_employment',
  'sxpg_positioning','sxpg_college_recommend','sxpg_advice',
  'dysx_pathway_overview','dysx_pathway_interp','dysx_plan',
  'xkpt_combination_recommend','xkpt_combination_compare','xkpt_advice',
  'xqzd_gap','xqzd_improve','xqzd_major','xqzd_plan'
);
