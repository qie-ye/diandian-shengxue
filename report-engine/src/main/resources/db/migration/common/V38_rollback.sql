-- ============================================================
-- V38 回滚：恢复志愿分析 zhiyuan_E1 模板专业解读模块为旧版（视力/身高/意向/评价）
-- 从 report_template_backup_v38 备份表恢复。
-- ============================================================

UPDATE t_report_template t
JOIN report_template_backup_v38 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.version = b.version
WHERE t.template_code = 'zhiyuan_E1';

-- 可选：删除备份表（回滚后如需清理可手动 DROP）
-- DROP TABLE IF EXISTS report_template_backup_v38;
