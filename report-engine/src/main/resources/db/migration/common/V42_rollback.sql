-- V42 回滚：移除报告审核列
DROP INDEX idx_review_status ON t_report_generation_log;
ALTER TABLE t_report_generation_log
  DROP COLUMN reviewed_at,
  DROP COLUMN reviewed_by,
  DROP COLUMN review_until,
  DROP COLUMN review_status;
