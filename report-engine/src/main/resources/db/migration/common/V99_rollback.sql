-- ============================================================
-- V99 回滚：移除 zhiyuan_E1 的 Print Reset 注入 + 清空页眉页脚配置（手工执行）
-- ============================================================
SET @e1_print = '<style>@media print{html,body{width:100%!important;margin:0!important;padding:0!important;background:#fff!important;overflow:visible!important}*,*::before,*::after{animation:none!important;transition:none!important}.rh-badge{display:none!important}.tab-bar,.tab-radio{display:none!important}thead{display:table-header-group}tr{break-inside:avoid;page-break-inside:avoid}.fallback-card,.major-top,.sec-badge{break-inside:avoid!important;page-break-inside:avoid!important}.sec-title-table{page-break-after:avoid!important;break-after:avoid!important}}</style>';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
  CONCAT(@e1_print, '</head>'),
  '</head>')
WHERE template_code = 'zhiyuan_E1';

UPDATE t_report_template
SET pdf_header = NULL, pdf_footer = NULL
WHERE template_code = 'zhiyuan_E1';
