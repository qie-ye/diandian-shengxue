-- V128 回滚：恢复 shengxue_G1 模板全文 + 版本号（移除 2.4 换算卡"要点"框）
-- 若备份表/记录不存在则跳过（幂等）
-- 注意：备份表保留不动（审计用途），需手动清理:
--   DROP TABLE IF EXISTS report_template_backup_v128;

UPDATE t_report_template t
JOIN report_template_backup_v128 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.version = b.version
WHERE t.template_code = 'shengxue_G1';
