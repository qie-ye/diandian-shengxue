-- V48 回滚：B1 批 25 个 agent 的 output_schema 置回 NULL（恢复未声明态）
UPDATE t_agent_prompt SET output_schema = NULL WHERE agent_code IN (
  'sxpg_advice', 'sxpg_college_recommend', 'sxpg_policy', 'sxpg_positioning',
  'sxpg_score_analysis', 'sxpg_subject_analysis', 'sxpg_subject_preview',
  'dysx_pathway_interp', 'dysx_pathway_overview', 'dysx_plan', 'dysx_policy',
  'dysx_profile_analysis', 'dysx_score_analysis',
  'xqzd_diagnosis', 'xqzd_gap', 'xqzd_improve', 'xqzd_major', 'xqzd_plan',
  'xqzd_score_analysis', 'xqzd_weakness',
  'xkpt_ability_assess', 'xkpt_advice', 'xkpt_combination_compare',
  'xkpt_combination_recommend', 'xkpt_post_verify'
);

UPDATE t_agent_prompt_version v
JOIN t_agent_prompt p ON p.agent_code = v.agent_code AND p.version = v.version
SET v.output_schema = NULL
WHERE p.agent_code IN (
  'sxpg_advice', 'sxpg_college_recommend', 'sxpg_policy', 'sxpg_positioning',
  'sxpg_score_analysis', 'sxpg_subject_analysis', 'sxpg_subject_preview',
  'dysx_pathway_interp', 'dysx_pathway_overview', 'dysx_plan', 'dysx_policy',
  'dysx_profile_analysis', 'dysx_score_analysis',
  'xqzd_diagnosis', 'xqzd_gap', 'xqzd_improve', 'xqzd_major', 'xqzd_plan',
  'xqzd_score_analysis', 'xqzd_weakness',
  'xkpt_ability_assess', 'xkpt_advice', 'xkpt_combination_compare',
  'xkpt_combination_recommend', 'xkpt_post_verify'
);
