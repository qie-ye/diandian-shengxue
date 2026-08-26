-- V79_rollback: 回滚 D1 剩余 6 个组件注册 + con_01_redlight v1.1 修正
-- 1) con_01_redlight 回滚到 v1.0（从版本表 v1.0 快照恢复）+ 删 v1.1 快照 + 删 FIX 日志
UPDATE t_atb_component_definition d
JOIN t_atb_component_definition_version v ON v.component_code = d.component_code AND v.version = 'v1.0'
SET d.payload = v.payload, d.version = 'v1.0', d.updated_by = 'SYSTEM', d.updated_at = NOW()
WHERE d.component_code = 'con_01_redlight';

DELETE FROM t_atb_component_definition_version
WHERE component_code = 'con_01_redlight' AND version = 'v1.1';

DELETE FROM t_atb_component_change_log
WHERE component_code = 'con_01_redlight' AND reason = 'FIX_ADAPTABILITY_STATUS';

-- 2) 删除 6 个新组件
DELETE FROM t_atb_component_definition
WHERE component_code IN ('evi_18_interest_card','int_02_subject_card','int_04_gap_card','com_04_action_card','act_01_weekplan','com_05_next_guide');

DELETE FROM t_atb_component_definition_version
WHERE component_code IN ('evi_18_interest_card','int_02_subject_card','int_04_gap_card','com_04_action_card','act_01_weekplan','com_05_next_guide');

DELETE FROM t_atb_component_change_log
WHERE reason = 'REGISTER_BUSINESS_COMPONENT'
  AND component_code IN ('evi_18_interest_card','int_02_subject_card','int_04_gap_card','com_04_action_card','act_01_weekplan','com_05_next_guide');
