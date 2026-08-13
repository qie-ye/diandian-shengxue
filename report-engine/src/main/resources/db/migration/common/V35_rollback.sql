-- V35 回滚 SQL
-- 1) 恢复备份表中存在的模板（原内容，幂等：本版本为全新 INSERT，备份表基本为空）
-- 2) 删除备份表中不存在的模板（即本版本全新 INSERT 的 xueqing_D1/D2/D3/D4）
-- 3) 本版本不加列，无需 DROP COLUMN

-- 恢复已备份模板
UPDATE t_report_template t
JOIN report_template_backup_v35 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.data_source_config = b.data_source_config,
    t.version = b.version,
    t.status = b.status,
    t.agent_gray_percent = b.agent_gray_percent,
    t.agent_config = b.agent_config;

-- 删除本版本新增的模板（备份表中不存在的 xueqing_* 模板码 = 全新插入）
DELETE t FROM t_report_template t
WHERE t.template_code IN ('xueqing_D1', 'xueqing_D2', 'xueqing_D3', 'xueqing_D4')
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v35 b WHERE b.template_code = t.template_code);

-- 备份表保留（不动，便于审计）；如需清理可手动: DROP TABLE IF EXISTS report_template_backup_v35;
