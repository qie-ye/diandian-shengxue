-- ============================================================
-- V124: 专家知识底座 · agentCode→AG 角色分配落库
-- 依据: docs/专家知识底座-角色映射建议.md（角色映射提案，本迁移按 3.1~3.5 落地）
-- 作用: 给 29 个业务 agent 分配 role（AG-01~05），使管理端保存的专家包
--       经 ExpertPackageService 按 role 注入到对应 agent 的 System Prompt 前缀。
-- 安全: ① 专家包当前为占位模板（含"请填写"）→ 分配 role 后仍不注入，零行为变化；
--       ② 业务团队在管理端（知识库管理）填好专家包后自动生效（无需重启）；
--       ③ role 仅作注入标记，不改任何提示词内容/版本（无 ALTER，符合红线 #6）。
-- 注意: 老链路 zy_*（ReportAgentBuilder 直读 DB）本期未接注入，role 仅为后续预留；
--       角色 Agent ag_02_class_teacher/ag_04_conclusion_writer 已有 role，本迁移不触碰。
-- 幂等: UPDATE + (role IS NULL OR role='') 守卫，重复执行零副作用
-- 回滚: V124_rollback.sql
-- ============================================================

-- 1) AG-01 升学规划顾问（决策/取舍/路径/推荐；16 个）
UPDATE t_agent_prompt
SET role = 'AG-01', updated_at = NOW(), updated_by = 'system'
WHERE agent_code IN (
  'sxpg_positioning','sxpg_college_recommend','sxpg_advice',
  'dysx_pathway_overview','dysx_pathway_interp','dysx_plan',
  'xkpt_combination_recommend','xkpt_combination_compare','xkpt_advice',
  'xqzd_gap','xqzd_improve','xqzd_major','xqzd_plan',
  'zy_employment','zy_major_insight','zy_recommend'
) AND (role IS NULL OR role = '');

-- 2) AG-02 班主任（学科/学情/家庭配合；10 个）
UPDATE t_agent_prompt
SET role = 'AG-02', updated_at = NOW(), updated_by = 'system'
WHERE agent_code IN (
  'sxpg_score_analysis','sxpg_subject_analysis','sxpg_subject_preview',
  'dysx_profile_analysis','dysx_score_analysis',
  'xkpt_ability_assess','xkpt_post_verify',
  'xqzd_score_analysis','xqzd_diagnosis','xqzd_weakness'
) AND (role IS NULL OR role = '');

-- 3) AG-03 政策解读员（政策/规则翻译；2 个）
UPDATE t_agent_prompt
SET role = 'AG-03', updated_at = NOW(), updated_by = 'system'
WHERE agent_code IN ('sxpg_policy','dysx_policy')
  AND (role IS NULL OR role = '');

-- 4) AG-04 结论撰写员（结论性输出；1 个）
UPDATE t_agent_prompt
SET role = 'AG-04', updated_at = NOW(), updated_by = 'system'
WHERE agent_code IN ('zy_rationality')
  AND (role IS NULL OR role = '');
