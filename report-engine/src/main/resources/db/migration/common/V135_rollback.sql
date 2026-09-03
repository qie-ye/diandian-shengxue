-- ============================================================
-- V135 回滚：恢复 ag_02_class_teacher / ag_04_conclusion_writer 的 role（AG-02 / AG-04）
-- 说明: 仅对 role 为空的行恢复（幂等），不触碰其他 agent。
-- ============================================================

UPDATE t_agent_prompt
SET role = 'AG-02', updated_at = NOW(), updated_by = 'system'
WHERE agent_code = 'ag_02_class_teacher' AND (role IS NULL OR role = '');

UPDATE t_agent_prompt
SET role = 'AG-04', updated_at = NOW(), updated_by = 'system'
WHERE agent_code = 'ag_04_conclusion_writer' AND (role IS NULL OR role = '');
