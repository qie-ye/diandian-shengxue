-- V59 回滚: 从备份表恢复 xueqing_D1 模板 2.4 全文，再清空备份记录
UPDATE t_report_template t
JOIN report_template_backup_v59 b ON b.template_code = t.template_code
SET t.html_content = b.html_content,
    t.version = b.version
WHERE t.template_code = 'xueqing_D1';

DELETE FROM report_template_backup_v59 WHERE template_code = 'xueqing_D1';