-- ============================================================
-- V96: shengxue_G1 完整 PDF Print Reset（解决截断/重叠/分页异常）
--
-- 说明：按「Web → Print Layout Reset」完整版（V1.1 + 评审补强）：
--   1. Page Layout：@page 13/12/15mm、html/body width100%/overflow visible、container 700px 居中；
--   2. Layout Reset：animation/transition/transform 全清（含 .card-hover/.seg-cell.on）、
--      .collapse 与 .collapse-body 父级一并 height auto/overflow visible（防截断）；
--   3. 分页语义：.card 默认 break-inside:auto（不全局防拆，超长卡允许自然分页），
--      仅 .print-keep 防拆；.insight-list/.pyramid 父列表 block 负责分页，
--      .insight-item/.pyramid-level 子卡片 flex + break-inside:avoid；
--   4. 表格 thead 重复、tr 防拆；标题 break-after:avoid。
-- 以新增独立 <style> 注入（REPLACE </head>），与 V95 子集共存，幂等安全。
-- 回滚: V96_rollback.sql
-- ============================================================
SET @print_reset = '<style>@page{size:A4;margin:13mm 12mm 15mm}@media print{html,body{width:100%!important;margin:0!important;padding:0!important;background:#fff!important;overflow:visible!important}body{padding-bottom:0!important}.container{width:100%!important;max-width:700px!important;margin:0 auto!important;padding:0!important}.hero-bg{position:absolute!important;left:0!important;right:0!important;top:0!important;margin-left:auto!important;margin-right:auto!important;width:100%!important;max-width:700px!important;height:330px!important;transform:none!important}.top-nav,.fixed-cta,.no-print{display:none!important}*,*::before,*::after{animation:none!important;transition:none!important}.animate,.card-hover,.card-hover:hover,.seg-cell.on{transform:none!important;opacity:1!important}.collapse,.collapse-body{height:auto!important;max-height:none!important;overflow:visible!important}.collapse-body{display:block!important;opacity:1!important}.collapse-header{cursor:default!important}.collapse-header svg{display:none!important}.card{box-shadow:none!important;break-inside:auto}.print-keep{break-inside:avoid!important;page-break-inside:avoid!important}.section-title,.card-title,.card-header{break-after:avoid!important;page-break-after:avoid!important}.insight-list,.pyramid{display:block!important}.insight-item,.pyramid-level{display:flex!important;break-inside:avoid;page-break-inside:avoid}.section{padding-top:18px!important}.section:first-of-type{padding-top:0!important}thead{display:table-header-group}tr{break-inside:avoid;page-break-inside:avoid}.print-only{display:block!important}img,svg{max-width:100%}}</style>';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '</head>',
  CONCAT(@print_reset, '</head>'))
-- 防重入：追加型 REPLACE 锚点（</head>）恒存在，重放会重复注入；用 V96 特有选择器判定
WHERE template_code = 'shengxue_G1'
  AND html_content NOT LIKE '%.insight-list,.pyramid{display:block%';
