-- V51 回滚：从备份表恢复 xueqing_D1 旧模板
-- 若备份表或目标记录不存在，则跳过（幂等）
-- 注意：备份表保留不动（审计用途），需手动清理: DROP TABLE IF EXISTS report_template_backup_v51;

UPDATE t_report_template t
JOIN report_template_backup_v51 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.data_source_config = b.data_source_config,
    t.version = b.version,
    t.status = b.status,
    t.version_gray_percent = b.version_gray_percent,
    t.agent_gray_percent = b.agent_gray_percent,
    t.agent_config = b.agent_config;