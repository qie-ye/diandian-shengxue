-- V68 rollback: 撤销 G1 装配前置组件补齐
-- 1) 删除 pyramid_chart（主表 + 版本快照 + 改动日志）
-- 2) student_info_card 恢复 v1.0（从备份表）+ 删 v1.1 快照 + 改动日志
-- 3) 删除备份表

DELETE FROM t_atb_component_definition_version WHERE component_code = 'pyramid_chart';
DELETE FROM t_atb_component_definition WHERE component_code = 'pyramid_chart';
DELETE FROM t_atb_component_change_log WHERE component_code = 'pyramid_chart';

UPDATE t_atb_component_definition d
JOIN atb_comp_backup_v68 b ON d.component_code = b.component_code
SET d.payload = b.payload,
    d.version = b.version,
    d.updated_by = 'SYSTEM',
    d.updated_at = NOW()
WHERE d.component_code = 'student_info_card';

DELETE FROM t_atb_component_definition_version
WHERE component_code = 'student_info_card' AND version = 'v1.1';

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT component_code, 'ROLLBACK', 'v1.1', 'v1.0', NULL, 'MANUAL',
       (SELECT payload FROM t_atb_component_definition_version v
        WHERE v.component_code = t_atb_component_definition.component_code AND v.version = 'v1.0'),
       (SELECT payload FROM atb_comp_backup_v68 b WHERE b.component_code = t_atb_component_definition.component_code),
       NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code = 'student_info_card';

DROP TABLE IF EXISTS atb_comp_backup_v68;
