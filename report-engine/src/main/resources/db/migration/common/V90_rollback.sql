-- ============================================================
-- V90 回滚：删除 pdf_engine 列（手工执行；Flyway 不自动运行 rollback 脚本）
-- ============================================================
ALTER TABLE t_report_template DROP COLUMN pdf_engine;
