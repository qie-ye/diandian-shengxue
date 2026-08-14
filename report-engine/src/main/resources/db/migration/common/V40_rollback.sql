-- V40 回滚：从备份表恢复 zhiyuan_E1 模板（含原 CRLF 行尾与旧 key visionText/bodyText/intentText/evalText）
UPDATE t_report_template t
JOIN report_template_backup_v40 b ON b.template_code = t.template_code
SET t.html_content = b.html_content,
    t.version = b.version
WHERE t.template_code = 'zhiyuan_E1';
