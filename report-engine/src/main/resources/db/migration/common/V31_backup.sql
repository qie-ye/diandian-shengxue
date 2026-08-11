-- V31 回滚配套：备份将被本版本影响的模板（若存在则备份，不存在则跳过——幂等）
-- 说明：shengxue_A2/G1/G2/G3 为全新 INSERT（当前库无这些模板码），备份表仅兜底"已存在"场景；
--       回滚时从本表恢复这些模板的 html_content / data_source_config / version / status。

CREATE TABLE IF NOT EXISTS report_template_backup_v31 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  status TINYINT NULL,
  agent_gray_percent INT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V31 模板升级前备份';

INSERT IGNORE INTO report_template_backup_v31 (template_code, html_content, data_source_config, version, status, agent_gray_percent)
SELECT template_code, html_content, data_source_config, version, status, agent_gray_percent
FROM t_report_template
WHERE template_code IN ('shengxue_A2', 'shengxue_G1', 'shengxue_G2', 'shengxue_G3')
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v31 b WHERE b.template_code = t_report_template.template_code);
