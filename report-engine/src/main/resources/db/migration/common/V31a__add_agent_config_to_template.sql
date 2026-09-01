-- V31a: t_report_template 增加 agent_config 列（幂等）
-- 说明: 原 V31__add_agent_config_to_template.sql 与 V31__shengxue_report_upgrade.sql 版本号重复，
--       导致 Flyway 严格校验（mvn flyway:*）报 "more than one migration with version 31"。
--       本文件为原文件改名 + 幂等化（条件加列），版本 V31a 排在 V31 之后、V32 之前。
--       已在库（agent_config 列已存在）→ 条件判断为 0 → 执行 SELECT 1 空操作，安全。
-- 依据: V31__shengxue_report_upgrade 同款条件加列模式（PREPARE/EXECUTE）。
SET @has_agent_config = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 't_report_template' AND COLUMN_NAME = 'agent_config'
);
SET @ddl = IF(@has_agent_config = 0,
  'ALTER TABLE t_report_template ADD COLUMN agent_config JSON DEFAULT NULL COMMENT ''Agent配置(JSON)'' AFTER ai_schema',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
