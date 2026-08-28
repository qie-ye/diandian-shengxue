-- ============================================================
-- V93 回滚：删除 pdf_header/pdf_footer 列（手工执行）
-- ============================================================
ALTER TABLE t_report_template DROP COLUMN pdf_footer;
ALTER TABLE t_report_template DROP COLUMN pdf_header;
