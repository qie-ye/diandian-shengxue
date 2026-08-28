-- ============================================================
-- V94: shengxue_G1 Web UI 打标 no-print（模板打标，拍板 Q2）
--
-- 说明：
--   1. chromium 引擎不注入 OpenHTMLToPDF 的 var()/flex 兜底层，Web UI 隐藏由
--      模板自身打标（no-print）+ ChromiumPrintCssInjector 通用协议兜底。
--   2. 覆盖：顶部导航 top-nav、装饰性 fixed hero-bg。
-- 回滚: V94_rollback.sql
-- ============================================================
UPDATE t_report_template
SET html_content = REPLACE(REPLACE(html_content,
  '<nav class="top-nav">', '<nav class="top-nav no-print">'),
  '<div class="hero-bg">', '<div class="hero-bg no-print">')
WHERE template_code = 'shengxue_G1';
