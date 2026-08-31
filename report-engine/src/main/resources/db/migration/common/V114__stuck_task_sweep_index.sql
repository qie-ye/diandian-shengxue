-- ============================================================
-- V114: 卡死生成任务清扫（ReportStuckTaskSweeper）查询加速
-- 背景: 引擎发布/重启中断在途任务后，t_report_generation_log 会长期滞留
--       PENDING/GENERATING；ReportStuckTaskSweeper 每 60s 扫一次
--       status IN ('PENDING','GENERATING')，建索引避免全表扫描。
-- 回滚: V114_rollback.sql（DROP INDEX idx_status）
-- ============================================================
CREATE INDEX idx_status ON t_report_generation_log (status);
