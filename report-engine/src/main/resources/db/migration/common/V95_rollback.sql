-- ============================================================
-- V95 回滚：移除 shengxue_G1 的 Print CSS V2 注入 + 恢复 hero-bg no-print（手工执行）
-- 兼容两种已注入形态：
--   @print_css_new = 本迁移现行串（hero-bg 为 left/right+margin 居中、transform:none）
--   @print_css_old = 修订前串（hero-bg 为 left:50%+translateX 居中；线上库曾手工注入此形态）
-- ============================================================
SET @print_css_new = '@page{size:A4;margin:13mm 12mm 15mm}@media print{html,body{background:#fff!important;margin:0!important;padding:0!important;width:100%!important;overflow:visible!important}body{padding-bottom:0!important}.container{width:100%!important;max-width:700px!important;margin-left:auto!important;margin-right:auto!important;padding-left:0!important;padding-right:0!important}.hero-bg{position:absolute!important;top:0!important;left:0!important;right:0!important;margin-left:auto!important;margin-right:auto!important;width:100%!important;max-width:700px!important;height:330px!important;transform:none!important}.top-nav,.fixed-cta,.no-print{display:none!important}*,*::before,*::after{animation:none!important;transition:none!important}.animate{opacity:1!important;transform:none!important}.collapse-body{display:block!important;max-height:none!important;height:auto!important;overflow:visible!important;opacity:1!important}.collapse-header{cursor:default!important}.collapse-header svg{display:none!important}.card{box-shadow:none!important}.print-keep{break-inside:avoid!important;page-break-inside:avoid!important}.section-title,.card-title,.card-header{break-after:avoid!important;page-break-after:avoid!important}thead{display:table-header-group}tr{break-inside:avoid!important;page-break-inside:avoid!important}.section{padding-top:18px!important}.section:first-of-type{padding-top:0!important}.print-only{display:block!important}img,svg{max-width:100%}}';

SET @print_css_old = '@page{size:A4;margin:13mm 12mm 15mm}@media print{html,body{background:#fff!important;margin:0!important;padding:0!important;width:100%!important;overflow:visible!important}body{padding-bottom:0!important}.container{width:100%!important;max-width:700px!important;margin-left:auto!important;margin-right:auto!important;padding-left:0!important;padding-right:0!important}.hero-bg{position:absolute!important;top:0!important;left:50%!important;width:100%!important;max-width:700px!important;height:330px!important;transform:translateX(-50%)!important}.top-nav,.fixed-cta,.no-print{display:none!important}*,*::before,*::after{animation:none!important;transition:none!important}.animate{opacity:1!important;transform:none!important}.collapse-body{display:block!important;max-height:none!important;height:auto!important;overflow:visible!important;opacity:1!important}.collapse-header{cursor:default!important}.collapse-header svg{display:none!important}.card{box-shadow:none!important}.print-keep{break-inside:avoid!important;page-break-inside:avoid!important}.section-title,.card-title,.card-header{break-after:avoid!important;page-break-after:avoid!important}thead{display:table-header-group}tr{break-inside:avoid!important;page-break-inside:avoid!important}.section{padding-top:18px!important}.section:first-of-type{padding-top:0!important}.print-only{display:block!important}img,svg{max-width:100%}}';

UPDATE t_report_template
SET html_content = REPLACE(
  REPLACE(
    REPLACE(html_content,
      CONCAT(@print_css_new, '</style>'),
      '</style>'),
    CONCAT(@print_css_old, '</style>'),
    '</style>'),
  '<div class="hero-bg">', '<div class="hero-bg no-print">')
WHERE template_code = 'shengxue_G1';
