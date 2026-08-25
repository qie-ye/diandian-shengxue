-- V66 rollback: 恢复图表组件 v1.0（撤销多序列升级）
-- 1) 从备份表恢复主表 payload/version
-- 2) 删除 v1.1 版本快照
-- 3) 删除备份表
-- 4) 改动日志恢复记录（ROLLBACK）

UPDATE t_atb_component_definition d
JOIN atb_comp_backup_v66 b ON d.component_code = b.component_code
SET d.payload = b.payload,
    d.version = b.version,
    d.updated_by = 'SYSTEM',
    d.updated_at = NOW()
WHERE d.component_code IN ('salary_trend_chart', 'employment_trend_chart');

DELETE FROM t_atb_component_definition_version
WHERE component_code IN ('salary_trend_chart', 'employment_trend_chart')
  AND version = 'v1.1';

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT component_code, 'ROLLBACK', 'v1.1', 'v1.0', NULL, 'MANUAL',
       (SELECT payload FROM t_atb_component_definition_version v
        WHERE v.component_code = t_atb_component_definition.component_code AND v.version = 'v1.0'),
       (SELECT payload FROM atb_comp_backup_v66 b WHERE b.component_code = t_atb_component_definition.component_code),
       NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code IN ('salary_trend_chart', 'employment_trend_chart');

DROP TABLE IF EXISTS atb_comp_backup_v66;
