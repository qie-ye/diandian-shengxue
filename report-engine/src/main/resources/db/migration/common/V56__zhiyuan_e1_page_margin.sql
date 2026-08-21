-- V56: 志愿分析报告 E1 PDF 页面边距修复
-- 背景: PDF 由 openhtmltopdf 按 DB 模板 html_content 内 @page 规则渲染
--       (ReportGenerationService.generatePdf → pdfGenerator.generate(html)，不经 wrapHtml)。
--       原左右边距 12mm 过窄，正文贴边可读性差。
-- 修改: @page margin 14mm 12mm → 18mm 20mm（上下 18mm，左右 20mm，底部保留页码空间）
-- 范围: 仅 zhiyuan_E1（志愿分析报告）；其余模板（选科/多元/学情/升学）后续任务处理。
-- 版本: 2.3 → 2.4（纯 CSS 修复，参照 V21 先例）
-- 幂等: REPLACE 无匹配则内容不变；WHERE 限定旧值存在才更新（防误升版本号）
-- 回滚: V56_rollback.sql；备份: report_template_backup_v56

-- 1. 备份当前模板（幂等：仅首次执行备份）
CREATE TABLE IF NOT EXISTS report_template_backup_v56 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V56 E1边距修复前备份 (zhiyuan_E1)';

INSERT IGNORE INTO report_template_backup_v56 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'zhiyuan_E1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v56 b WHERE b.template_code = t_report_template.template_code);

-- 2. 边距修复（精确匹配 @page 规则前缀，避免误伤其他 margin 声明）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
        '@page { size: A4; margin: 14mm 12mm;',
        '@page { size: A4; margin: 18mm 20mm;'),
    version = '2.4'
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%@page { size: A4; margin: 14mm 12mm;%';
