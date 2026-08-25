-- V73 回滚: 从备份表恢复 shengxue_G1 模板全文与版本号，再清空备份
UPDATE t_report_template t
JOIN report_template_backup_v73 b ON b.template_code = t.template_code
SET t.html_content = b.html_content,
    t.version = b.version
WHERE t.template_code = 'shengxue_G1';

DELETE FROM report_template_backup_v73 WHERE template_code = 'shengxue_G1';