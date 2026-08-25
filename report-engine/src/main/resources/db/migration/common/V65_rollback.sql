-- V65 回滚：恢复 ① shengxue_G1 原模板 ② xueqing_D1 新模版 ③ 路由字典 label=5/13 原值
-- 若对应备份表/记录不存在则跳过（幂等）
-- 注意：备份表保留不动（审计用途），需手动清理:
--   DROP TABLE IF EXISTS report_template_backup_v65_g1;
--   DROP TABLE IF EXISTS report_template_backup_v65_d1_new;
--   DROP TABLE IF EXISTS report_route_config_backup_v65;

-- 1) shengxue_G1 恢复原模板（升学评估-高一起始定位 V31 内容）
UPDATE t_report_template g
JOIN report_template_backup_v65_g1 b ON g.template_code = b.template_code
SET g.html_content = b.html_content,
    g.data_source_config = b.data_source_config,
    g.agent_config = b.agent_config,
    g.version = b.version,
    g.status = b.status,
    g.version_gray_percent = b.version_gray_percent,
    g.agent_gray_percent = b.agent_gray_percent
WHERE g.template_code = 'shengxue_G1';

-- 2) xueqing_D1 恢复新模版（移动端单 agent xqzd_d1_report）
UPDATE t_report_template d
JOIN report_template_backup_v65_d1_new b ON d.template_code = b.template_code
SET d.html_content = b.html_content,
    d.data_source_config = b.data_source_config,
    d.agent_config = b.agent_config,
    d.version = b.version,
    d.status = b.status,
    d.version_gray_percent = b.version_gray_percent,
    d.agent_gray_percent = b.agent_gray_percent
WHERE d.template_code = 'xueqing_D1';

-- 3) 路由字典恢复原值（label=5/13）
UPDATE system_dict_data d
JOIN report_route_config_backup_v65 b ON d.id = b.id
SET d.value = b.value,
    d.updater = 'admin',
    d.update_time = NOW()
WHERE d.dict_type = 'report_route_config'
  AND d.deleted = 0;