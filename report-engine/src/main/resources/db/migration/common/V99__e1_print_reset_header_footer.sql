-- ============================================================
-- V99: zhiyuan_E1 Print Reset + 页眉页脚配置
--
-- 说明（拍板 V1.1：Q1 配上页眉页脚 / Q2 保留 V56 @page）：
--   1. pdf_header/pdf_footer 配置：页眉=报告名、页脚=第X/Y页（chromium displayHeaderFooter；
--      V56 的 @bottom-center counter(page) 是 openhtmltopdf 写法，chromium 不渲染 margin box，
--      故页脚改由渲染器注入）。
--   2. 注入 E1 打印归一化 @media print：
--      - 页面/动画 reset；
--      - Web 状态徽章 rh-badge 隐藏（badge-pending/isRisk 等，Web 专用）；
--      - Tab：V21 已处理 radio/label 隐藏 + panel 展开，此处补 .tab-bar 隐藏；
--      - 表格：thead 跨页重复、tr 防拆；
--      - 短组件/章节标题防拆。
-- 以独立 <style> 注入（REPLACE </head>），幂等安全。
-- 回滚: V99_rollback.sql
-- ============================================================
SET @e1_print = '<style>@media print{html,body{width:100%!important;margin:0!important;padding:0!important;background:#fff!important;overflow:visible!important}*,*::before,*::after{animation:none!important;transition:none!important}.rh-badge{display:none!important}.tab-bar,.tab-radio{display:none!important}thead{display:table-header-group}tr{break-inside:avoid;page-break-inside:avoid}.fallback-card,.major-top,.sec-badge{break-inside:avoid!important;page-break-inside:avoid!important}.sec-title-table{page-break-after:avoid!important;break-after:avoid!important}}</style>';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '</head>',
  CONCAT(@e1_print, '</head>'))
-- 防重入：追加型 REPLACE 锚点（</head>）恒存在，重放会重复注入（线上库已出现重复块）；用 V99 特有规则判定
WHERE template_code = 'zhiyuan_E1'
  AND html_content NOT LIKE '%.rh-badge{display:none!important%';

UPDATE t_report_template
SET pdf_header = '{reportTitle}',
    pdf_footer = CONVERT(UNHEX('E7ACAC207B706167657D202F207B746F74616C7D20E9A1B5') USING utf8mb4)
WHERE template_code = 'zhiyuan_E1';
