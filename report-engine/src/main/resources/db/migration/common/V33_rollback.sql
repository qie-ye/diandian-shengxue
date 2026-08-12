-- V33 回滚 SQL
-- 1) 恢复备份表中存在的模板（原内容）
-- 2) 删除备份表中不存在的模板（即本版本全新 INSERT 的 xuanke_B1/B2/B3/B4，若未被备份则说明是新增）
-- 3) 移除本版本可能新增的列（如 agent_config 不存在则跳过——agent_config 由 V31 加列，V33 不加列）

-- 恢复已备份模板
UPDATE t_report_template t
JOIN report_template_backup_v33 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.data_source_config = b.data_source_config,
    t.version = b.version,
    t.status = b.status,
    t.agent_gray_percent = b.agent_gray_percent;

-- 删除本版本新增的模板（备份表中不存在的 xuanke_* 模板码 = 全新插入）
DELETE t FROM t_report_template t
WHERE t.template_code IN ('xuanke_B1', 'xuanke_B2', 'xuanke_B3', 'xuanke_B4')
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v33 b WHERE b.template_code = t.template_code);

-- 备份表保留（不动，便于审计）；如需清理可手动: DROP TABLE IF EXISTS report_template_backup_v33;
