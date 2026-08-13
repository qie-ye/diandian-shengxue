-- V35 回滚配套：备份将被本版本影响的模板（若存在则备份，不存在则跳过——幂等）
-- 说明：线上 t_report_template 无 xueqing_D1~D4（2026-08-12 已核），本表兜底"已存在"场景；
--       回滚时从本表恢复这些模板的 html_content / data_source_config / version / status / agent_gray_percent。

CREATE TABLE IF NOT EXISTS report_template_backup_v35 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  status TINYINT NULL,
  agent_gray_percent INT NULL,
  agent_config JSON NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V35 模板升级前备份';

INSERT IGNORE INTO report_template_backup_v35 (template_code, html_content, data_source_config, version, status, agent_gray_percent, agent_config)
SELECT template_code, html_content, data_source_config, version, status, agent_gray_percent, agent_config
FROM t_report_template
WHERE template_code IN ('xueqing_D1', 'xueqing_D2', 'xueqing_D3', 'xueqing_D4')
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v35 b WHERE b.template_code = t_report_template.template_code);
