-- ============================================================
-- V94 回滚：移除 shengxue_G1 的 no-print 打标（手工执行）
-- ============================================================
UPDATE t_report_template
SET html_content = REPLACE(REPLACE(html_content,
  '<nav class="top-nav no-print">', '<nav class="top-nav">'),
  '<div class="hero-bg no-print">', '<div class="hero-bg">')
WHERE template_code = 'shengxue_G1';
