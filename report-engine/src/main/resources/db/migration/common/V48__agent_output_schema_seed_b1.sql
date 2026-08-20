-- V48: 存量智能体输出契约（output_schema）分批种子 —— B1 批：纯文本型 25 个
-- 依据: tasks/智能体模板编排平台-TASKB001-事实核对表.md §二 B1 批（2026-08-20 冻结）
-- 语义: 这 25 个 agent 的 V37 提示词全部为"输出 N 字以内段落，直接输出正文"形态 → output_schema={"type":"string"}
-- 覆盖: 只更新当前发布版（t_agent_prompt 主表 + t_agent_prompt_version 当前版本行回填）；
--       历史版本快照 output_schema 保持 NULL（未声明，合法态）。
-- B2 批（4 个 zy 结构化型）逐 agent 比对线上输出后落 V49，见核对表 §二 B2。
-- 回滚: V48_rollback.sql

-- 1) 主表：B1 批 25 个 agent 当前发布版 output_schema = string
UPDATE t_agent_prompt SET output_schema = JSON_OBJECT('type', 'string')
WHERE agent_code IN (
  -- 升学评估 7
  'sxpg_advice', 'sxpg_college_recommend', 'sxpg_policy', 'sxpg_positioning',
  'sxpg_score_analysis', 'sxpg_subject_analysis', 'sxpg_subject_preview',
  -- 多元升学 6
  'dysx_pathway_interp', 'dysx_pathway_overview', 'dysx_plan', 'dysx_policy',
  'dysx_profile_analysis', 'dysx_score_analysis',
  -- 学情诊断 7
  'xqzd_diagnosis', 'xqzd_gap', 'xqzd_improve', 'xqzd_major', 'xqzd_plan',
  'xqzd_score_analysis', 'xqzd_weakness',
  -- 选科沙盘 5
  'xkpt_ability_assess', 'xkpt_advice', 'xkpt_combination_compare',
  'xkpt_combination_recommend', 'xkpt_post_verify'
);

-- 2) 版本表：当前发布版行同步回填（契约随发布版属性；版本表 content 与主表 version 对齐）
UPDATE t_agent_prompt_version v
JOIN t_agent_prompt p ON p.agent_code = v.agent_code AND p.version = v.version
SET v.output_schema = p.output_schema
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
