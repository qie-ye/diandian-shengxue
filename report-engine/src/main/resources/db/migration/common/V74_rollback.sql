-- V74 回滚：E1 组件升级回退（从 atb_comp_backup_v74 恢复 4 组件 payload/version）
-- 依据: tasks/ATB组件覆盖核对表-修正版.md §四 A4
-- 说明: 回滚还原 salary_trend_chart/employment_trend_chart 至 v1.1、industry_bar_list/job_grid 至 v1.0；
--       删除 v1.2/v1.1 升级版本快照与改动日志；清理备份表。

-- 1) 恢复主表 payload/version
UPDATE t_atb_component_definition d
JOIN atb_comp_backup_v74 b ON b.component_code = d.component_code
SET d.payload = b.payload,
    d.version = b.version,
    d.updated_by = 'SYSTEM',
    d.updated_at = NOW()
WHERE b.component_code IS NOT NULL;

-- 2) 删除 V74 产生的升级版本快照
--    （salary/employment_trend_chart 的 v1.1 是 V66 产物，保留；只删 V74 的 v1.2；
--      industry_bar_list/job_grid 的 v1.1 是 V74 产物，删除）
DELETE FROM t_atb_component_definition_version
WHERE (component_code IN ('salary_trend_chart','employment_trend_chart') AND version = 'v1.2')
   OR (component_code IN ('industry_bar_list','job_grid') AND version = 'v1.1');

-- 3) 删除升级改动日志（PUBLISH to v1.2/v1.1，对应 V74 组件）
DELETE FROM t_atb_component_change_log
WHERE operation = 'PUBLISH'
  AND ((component_code IN ('salary_trend_chart','employment_trend_chart') AND to_version = 'v1.2')
    OR (component_code IN ('industry_bar_list','job_grid') AND to_version = 'v1.1'));

-- 4) 清理备份表
DROP TABLE IF EXISTS atb_comp_backup_v74;
