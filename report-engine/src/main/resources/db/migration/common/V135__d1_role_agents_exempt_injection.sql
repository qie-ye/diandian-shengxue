-- ============================================================
-- V135: 专家知识底座 · D1 学情角色 agent 豁免专家包注入（生产问题 12.2）
-- 背景: 升学评估(shengxue_G1/D1) 在专家包注入开启后数据降级——
--       AG-02/AG-04 专家包(高考志愿语境)被前置到 ag_02_class_teacher / ag_04_conclusion_writer
--       (严格 JSON 短 schema 的学情角色 agent) 提示词最前端，二者指令冲突（包要求"必须补声明/多套方案/带概率"，
--       schema 只允许 4 个短字段），导致模型输出变非法 JSON → D1 相关板块(班主任点评/周计划/行动/结论/下一步)缺失。
--       用户拍板（选项1）：这两个 D1 角色 agent 不吃志愿专家包，与志愿专家包解耦。
-- 做法: 去掉这两个 agent 的 role（AG-02/AG-04）→ ExpertPackageService.resolveRole 返回 null
--       → prepend 空壳语义"无角色不注入"（机制天然支持，零代码改动，配置驱动）。
-- 注:  role 由 V81 设置，V124 明确不触碰这两个 agent；本迁移仅修正数据，不改提示词/版本。
-- 幂等: UPDATE + (role IN ('AG-02','AG-04')) 守卫，重复执行零副作用
-- 回滚: V135_rollback.sql
-- ============================================================

UPDATE t_agent_prompt
SET role = NULL, updated_at = NOW(), updated_by = 'system'
WHERE agent_code IN ('ag_02_class_teacher', 'ag_04_conclusion_writer')
  AND role IN ('AG-02', 'AG-04');
