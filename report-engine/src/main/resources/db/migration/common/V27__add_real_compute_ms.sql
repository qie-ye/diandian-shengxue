-- V27: 生成日志表增加真实计算耗时列
-- 真实计算耗时 = 完成时刻 - computeStartMs - 仪式补齐等待（paddedMs），不含仪式等待
-- 用于 AUTO 统计参考时长（M2b）的唯一数据源，从部署起开始累积
ALTER TABLE t_report_generation_log ADD COLUMN real_compute_ms BIGINT DEFAULT NULL COMMENT '真实计算耗时(不含仪式等待,ms)' AFTER total_cost_ms;
