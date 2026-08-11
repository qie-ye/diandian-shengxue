-- V31 回滚 SQL
-- 1) 恢复备份表中存在的模板（原内容）
-- 2) 删除备份表中不存在的模板（即本版本全新 INSERT 的 shengxue_A2/G1/G2/G3，若未被备份则说明是新增）
-- 3) 移除 agent_config 列（仅当本版本新增且无其他依赖时）

-- 恢复已备份模板
UPDATE t_report_template t
JOIN report_template_backup_v31 b ON t.template_code = b.template_code
SET t.html_content = b.html_content,
    t.data_source_config = b.data_source_config,
    t.version = b.version,
    t.status = b.status,
    t.agent_gray_percent = b.agent_gray_percent;

-- 删除本版本新增的模板（备份表中不存在的 shengxue_* 模板码 = 全新插入）
DELETE t FROM t_report_template t
WHERE t.template_code IN ('shengxue_A2', 'shengxue_G1', 'shengxue_G2', 'shengxue_G3')
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v31 b WHERE b.template_code = t.template_code);

-- 移除 agent_config 列（幂等：仅当列存在时执行）
SET @has_agent_config = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 't_report_template' AND COLUMN_NAME = 'agent_config'
);
SET @ddl = IF(@has_agent_config > 0,
  'ALTER TABLE t_report_template DROP COLUMN agent_config',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 备份表保留（不动，便于审计）；如需清理可手动: DROP TABLE IF EXISTS report_template_backup_v31;
