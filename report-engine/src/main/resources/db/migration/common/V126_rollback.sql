-- V126 回滚：恢复 shengxue_G1 模板全文 + 版本号（移除固定操作栏）
-- 若备份表/记录不存在则跳过（幂等）
-- 注意：备份表保留不动（审计用途），需手动清理:
--   DROP TABLE IF EXISTS report_template_backup_v126;

UPDATE t_report_template t
JOIN report_template_backup_v126 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.version = b.version
WHERE t.template_code = 'shengxue_G1';
