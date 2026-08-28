-- ============================================================
-- V98 回滚：zhiyuan_E1 切回 openhtmltopdf（手工执行；ReportPrintCssInjector 兜底仍在）
-- ============================================================
UPDATE t_report_template
SET pdf_engine = 'openhtmltopdf'
WHERE template_code = 'zhiyuan_E1';
