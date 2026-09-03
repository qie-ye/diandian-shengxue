-- V134 回滚：恢复 shengxue_G1 模板全文 + 版本号（2.4 换算卡还原为 明细表 + 换算说明 + 要点框 原样式）
-- 若备份表/记录不存在则跳过（幂等）
-- 注意：备份表保留不动（审计用途），需手动清理:
--   DROP TABLE IF EXISTS report_template_backup_v134;

UPDATE t_report_template t
JOIN report_template_backup_v134 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.version = b.version
WHERE t.template_code = 'shengxue_G1';