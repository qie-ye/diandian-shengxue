-- V30: t_report_generation_log 增加 task_id 唯一约束
-- 供 submit 建 PENDING 记录 + finalize ON DUPLICATE KEY UPDATE 落到同一行（当前无唯一约束会插重复行）
-- 注意：若线上已有重复 task_id 需先清理再执行
ALTER TABLE t_report_generation_log ADD UNIQUE KEY uk_task_id (task_id);
