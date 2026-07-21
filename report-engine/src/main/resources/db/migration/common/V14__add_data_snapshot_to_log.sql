-- V14: 生成日志表增加数据上下文快照列 (P1 结果可复现 + 数据完整性校验)
ALTER TABLE t_report_generation_log ADD COLUMN data_context_snapshot LONGTEXT COMMENT '生成时输入的完整dataContext JSON快照，用于数据完整性审计和结果复现';
