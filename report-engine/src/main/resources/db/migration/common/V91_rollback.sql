-- ============================================================
-- V91 回滚：shengxue_G1 切回 openhtmltopdf（手工执行）
-- ============================================================
UPDATE t_report_template
SET pdf_engine = 'openhtmltopdf'
WHERE template_code = 'shengxue_G1';
