-- ============================================================
-- V92: shengxue_G1 章节新页打标（print-break-before）
--
-- 说明：
--   1. 模板打标 + injector 兜底（拍板 Q2）：给 l1/l2/l3/action 四个章节
--      <section class="section"> 追加 class="... print-break-before"。
--   2. openhtmltopdf 路径由 ReportPrintCssInjector 支持该 class；chromium 原生支持 break-before:page。
--   3. 锚点为当前 G1 模板稳定字符串（id 唯一），REPLACE 幂等安全。
-- 回滚: V92_rollback.sql
-- ============================================================
UPDATE t_report_template
SET html_content = REPLACE(REPLACE(REPLACE(REPLACE(html_content,
  '<section id="l1" class="section">', '<section id="l1" class="section print-break-before">'),
  '<section id="l2" class="section">', '<section id="l2" class="section print-break-before">'),
  '<section id="l3" class="section">', '<section id="l3" class="section print-break-before">'),
  '<section id="action" class="section">', '<section id="action" class="section print-break-before">')
WHERE template_code = 'shengxue_G1';
