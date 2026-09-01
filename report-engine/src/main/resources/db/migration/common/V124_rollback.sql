-- V124 回滚：撤销 29 个业务 agent 的角色分配（仅清空本次分配的 AG-01~04）
-- 说明: 只对 role ∈ (AG-01~04) 且在本迁移涉及清单内的行清空；不影响已分配 AG-05 或其他角色的行。

UPDATE t_agent_prompt
SET role = NULL, updated_at = NOW(), updated_by = 'system'
WHERE agent_code IN (
  'sxpg_positioning','sxpg_college_recommend','sxpg_advice',
  'dysx_pathway_overview','dysx_pathway_interp','dysx_plan',
  'xkpt_combination_recommend','xkpt_combination_compare','xkpt_advice',
  'xqzd_gap','xqzd_improve','xqzd_major','xqzd_plan',
  'zy_employment','zy_major_insight','zy_recommend',
  'sxpg_score_analysis','sxpg_subject_analysis','sxpg_subject_preview',
  'dysx_profile_analysis','dysx_score_analysis',
  'xkpt_ability_assess','xkpt_post_verify',
  'xqzd_score_analysis','xqzd_diagnosis','xqzd_weakness',
  'sxpg_policy','dysx_policy',
  'zy_rationality'
) AND role IN ('AG-01','AG-02','AG-03','AG-04');
