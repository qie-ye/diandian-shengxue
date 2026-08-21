-- V54 回滚：从备份表恢复 xueqing_D1 模板（守卫改回 != deg）
-- 若备份表或目标记录不存在，则跳过（幂等）
-- 注意：备份表保留不动（审计用途），需手动清理: DROP TABLE IF EXISTS report_template_backup_v54;

UPDATE t_report_template t
JOIN report_template_backup_v54 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.version = b.version;