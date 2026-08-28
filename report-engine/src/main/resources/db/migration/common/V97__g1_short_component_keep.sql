-- ============================================================
-- V97: shengxue_G1 剩余截断修复 — 短组件防拆（break-inside:avoid）
--
-- 说明：V96 完整 Print Reset 已把截断降到 1 处；本版针对"短组件跨页被切"补防拆：
--   短卡/结论盒/图表容器/折叠项/行动卡/下一步卡 保持完整不拆；
--   长内容（大卡片/画像/长表）维持自然分页（不全局 .card 防拆）。
-- 以独立 <style> 注入（REPLACE </head>），幂等安全。
-- 回滚: V97_rollback.sql
-- ============================================================
SET @keep_css = '<style>@media print{.summary-box,.so-what,.chart-wrap,.seg-chart,.collapse,.habit-card,.action-card,.next-card,.student-card{break-inside:avoid!important;page-break-inside:avoid!important}}</style>';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '</head>',
  CONCAT(@keep_css, '</head>'))
-- 防重入：追加型 REPLACE 锚点（</head>）恒存在，重放会重复注入；用 V97 特有选择器判定
WHERE template_code = 'shengxue_G1'
  AND html_content NOT LIKE '%.next-card,.student-card{break-inside:avoid%';
