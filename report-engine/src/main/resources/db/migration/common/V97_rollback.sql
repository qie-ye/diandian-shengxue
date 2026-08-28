-- ============================================================
-- V97 回滚：移除 shengxue_G1 短组件防拆 <style>（手工执行）
-- ============================================================
SET @keep_css = '<style>@media print{.summary-box,.so-what,.chart-wrap,.seg-chart,.collapse,.habit-card,.action-card,.next-card,.student-card{break-inside:avoid!important;page-break-inside:avoid!important}}</style>';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
  CONCAT(@keep_css, '</head>'),
  '</head>')
WHERE template_code = 'shengxue_G1';
