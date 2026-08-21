-- V54: 修复 xueqing_D1 模板守卫比较崩溃
-- 背景：V53 已把 ai.reportData 由 JSON 字符串改为模板可直接访问的 Map。
--       但模板中仍保留 `ai.reportData != deg` 的守卫，与降级标记字符串比较时，
--       会把 Map 与 String 比较 → FreeMarker _MiscTemplateException（渲染失败）。
-- 修复：把 4 处守卫 `ai.reportData != deg` 改为 `ai.reportData?is_hash`
--       （Map => true 走正常渲染；降级标记字符串 => false 显示降级占位）。
-- 幂等：REPLACE 找不到旧守卫时无副作用，仅幂等 bump version 至 2.2。
-- 回滚: V54_rollback.sql
-- 备份: 自动备份至 report_template_backup_v54 表

-- 1. 备份当前模板内容（幂等：仅首次执行备份）
CREATE TABLE IF NOT EXISTS report_template_backup_v54 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V54 模板升级前备份 (xueqing_D1)';

INSERT IGNORE INTO report_template_backup_v54 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'xueqing_D1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v54 b WHERE b.template_code = t_report_template.template_code);

-- 2. 修复守卫（REPLACE 会命中全部 4 处），并将版本推进至 2.2
UPDATE t_report_template
SET html_content = REPLACE(html_content, 'ai.reportData != deg', 'ai.reportData?is_hash'),
    version = '2.2'
WHERE template_code = 'xueqing_D1';