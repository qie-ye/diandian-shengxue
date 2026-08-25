-- V51 回滚配套：备份将被本版本影响的 xueqing_D1 模板（若存在则备份，不存在则跳过——幂等）
-- 说明：V51 为 UPDATE 替换 xueqing_D1，因此需备份旧内容；回滚时从本表恢复。
--       备份表保留不动（便于审计）；如需清理可手动: DROP TABLE IF EXISTS report_template_backup_v51;

CREATE TABLE IF NOT EXISTS report_template_backup_v51 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  status TINYINT NULL,
  version_gray_percent INT NULL,
  agent_gray_percent INT NULL,
  agent_config JSON NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V51 模板升级前备份 (xueqing_D1)';

INSERT IGNORE INTO report_template_backup_v51 (template_code, html_content, data_source_config, version, status, version_gray_percent, agent_gray_percent, agent_config)
SELECT template_code, html_content, data_source_config, version, status, version_gray_percent, agent_gray_percent, agent_config
FROM t_report_template
WHERE template_code = 'xueqing_D1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v51 b WHERE b.template_code = t_report_template.template_code);