-- ============================================================
-- V95: shengxue_G1 PDF Layout Normalization（V1.1 Print CSS V2）
--
-- 说明：
--   1. 按 V1.1 §3/§4：移动端 480px 布局在 print 下归一化为 A4 阅读布局
--      （.container max-width:700px 居中、@page 13/12/15mm、hero-bg 700px 居中色块、
--      html/body width:100% + overflow:visible）。
--   2. 移除 hero-bg 的 no-print（V94 曾隐藏；V1.1 改为打印为 700px 居中色块，保留视觉头）。
--   3. top-nav 仍 no-print 隐藏。
-- 回滚: V95_rollback.sql
-- ============================================================
SET @print_css = '@page{size:A4;margin:13mm 12mm 15mm}@media print{html,body{background:#fff!important;margin:0!important;padding:0!important;width:100%!important;overflow:visible!important}body{padding-bottom:0!important}.container{width:100%!important;max-width:700px!important;margin-left:auto!important;margin-right:auto!important;padding-left:0!important;padding-right:0!important}.hero-bg{position:absolute!important;top:0!important;left:0!important;right:0!important;margin-left:auto!important;margin-right:auto!important;width:100%!important;max-width:700px!important;height:330px!important;transform:none!important}.top-nav,.fixed-cta,.no-print{display:none!important}*,*::before,*::after{animation:none!important;transition:none!important}.animate{opacity:1!important;transform:none!important}.collapse-body{display:block!important;max-height:none!important;height:auto!important;overflow:visible!important;opacity:1!important}.collapse-header{cursor:default!important}.collapse-header svg{display:none!important}.card{box-shadow:none!important}.print-keep{break-inside:avoid!important;page-break-inside:avoid!important}.section-title,.card-title,.card-header{break-after:avoid!important;page-break-after:avoid!important}thead{display:table-header-group}tr{break-inside:avoid!important;page-break-inside:avoid!important}.section{padding-top:18px!important}.section:first-of-type{padding-top:0!important}.print-only{display:block!important}img,svg{max-width:100%}}';

UPDATE t_report_template
SET html_content = REPLACE(
  REPLACE(html_content,
    '<div class="hero-bg no-print">', '<div class="hero-bg">'),
  '</style>',
  CONCAT(@print_css, '</style>'))
-- 防重入：追加型 REPLACE 锚点（</style>）恒存在，重放会重复注入；已含 700px 归一化则跳过
WHERE template_code = 'shengxue_G1'
  AND html_content NOT LIKE '%max-width:700px%';
