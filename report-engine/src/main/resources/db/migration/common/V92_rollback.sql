-- ============================================================
-- V92 回滚：移除 shengxue_G1 章节 print-break-before 打标（手工执行）
-- ============================================================
UPDATE t_report_template
SET html_content = REPLACE(REPLACE(REPLACE(REPLACE(html_content,
  '<section id="l1" class="section print-break-before">', '<section id="l1" class="section">'),
  '<section id="l2" class="section print-break-before">', '<section id="l2" class="section">'),
  '<section id="l3" class="section print-break-before">', '<section id="l3" class="section">'),
  '<section id="action" class="section print-break-before">', '<section id="action" class="section">')
WHERE template_code = 'shengxue_G1';
