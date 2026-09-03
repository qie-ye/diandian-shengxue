-- V133: shengxue_G1 清理打印 CSS 中残留的 .fixed-cta 选择器（V132 收尾）
-- 依据: 用户要求 —— 报告页面内只允许出现一套"下载/转发"按钮。
--       V132 已移除模板内全部按钮 HTML/JS/按钮样式，但打印 CSS 选择器列表
--       `.top-nav,.fixed-cta,.no-print{display:none!important}` 中仍残留 .fixed-cta 类名（2 处）。
--       该选择器无对应元素、无渲染影响，仅为彻底断根避免误导（grep fixed-cta 误判仍有按钮）。
-- 作用范围: 仅 shengxue_G1。
-- 幂等: REPLACE 全量替换（2 处一并替换）+ LIKE 守卫。
-- 回滚: V133_rollback.sql。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v133 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V133 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v133 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v133 b WHERE b.template_code = t_report_template.template_code);

-- 1) 打印 CSS 选择器列表移除 .fixed-cta 类名（REPLACE 全量替换，2 处一并清除）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.top-nav,.fixed-cta,.no-print{display:none!important}',
'.top-nav,.no-print{display:none!important}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.top-nav,.fixed-cta,.no-print%';

-- 2) 版本号 +1（2.27 → 2.28）
UPDATE t_report_template
SET version = '2.28'
WHERE template_code = 'shengxue_G1';
