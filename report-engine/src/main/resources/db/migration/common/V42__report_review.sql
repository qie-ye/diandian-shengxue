-- ============================================================
-- V42: 报告生成完成后的运营审核（人工校验放行）
-- 生成完成 → 进入待运营审核窗口（时长可调，超时自动放行）→ 运营预览放行后用户可见。
-- t_report_generation_log 增加审核状态列（历史行均为 NULL=未启用审核）。
-- ============================================================
ALTER TABLE t_report_generation_log
  ADD COLUMN review_status VARCHAR(20) NULL COMMENT '运营审核状态: PENDING/APPROVED/AUTO_RELEASED（NULL=未启用）' AFTER visible_time,
  ADD COLUMN review_until BIGINT NULL COMMENT '审核截止时刻(epoch ms)，超时未放行自动展示' AFTER review_status,
  ADD COLUMN reviewed_by VARCHAR(64) NULL COMMENT '放行人' AFTER review_until,
  ADD COLUMN reviewed_at DATETIME NULL COMMENT '放行时间' AFTER reviewed_by;

CREATE INDEX idx_review_status ON t_report_generation_log (review_status);
