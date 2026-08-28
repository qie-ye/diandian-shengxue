-- V100 回滚：恢复 shengxue_G1 模板全文 + 数据源配置 + 版本号
-- 若备份表/记录不存在则跳过（幂等）
-- 注意：备份表保留不动（审计用途），需手动清理:
--   DROP TABLE IF EXISTS report_template_backup_v100;
--   DROP TABLE IF EXISTS report_ds_config_backup_v100;

-- 1) 模板 + 版本号恢复
UPDATE t_report_template t
JOIN report_template_backup_v100 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.version = b.version
WHERE t.template_code = 'shengxue_G1';

-- 2) 数据源配置恢复
UPDATE t_report_template t
JOIN report_ds_config_backup_v100 b ON t.template_code = b.template_code
SET t.data_source_config = b.data_source_config
WHERE t.template_code = 'shengxue_G1';