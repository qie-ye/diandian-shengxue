-- V67 回滚: 恢复 shengxue_G1 原数据源配置（仅 getCurrentDate）
UPDATE t_report_template t
JOIN report_ds_config_backup_v67 b ON b.template_code = t.template_code
SET t.data_source_config = b.data_source_config,
    t.version = '2.0'
WHERE t.template_code = 'shengxue_G1';

DELETE FROM report_ds_config_backup_v67 WHERE template_code = 'shengxue_G1';