-- V72 回滚: 从备份表恢复 shengxue_G1 模板全文（成绩表版）与版本号，再清空备份
UPDATE t_report_template t
JOIN report_template_backup_v72 b ON b.template_code = t.template_code
SET t.html_content = b.html_content,
    t.version = b.version
WHERE t.template_code = 'shengxue_G1';

DELETE FROM report_template_backup_v72 WHERE template_code = 'shengxue_G1';