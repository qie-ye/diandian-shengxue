-- V133 rollback: 恢复 shengxue_G1 模板到 V133 前状态
-- 从备份表恢复模板全文和版本号

UPDATE t_report_template t
INNER JOIN report_template_backup_v133 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.version = b.version
WHERE t.template_code = 'shengxue_G1';

DROP TABLE IF EXISTS report_template_backup_v133;
