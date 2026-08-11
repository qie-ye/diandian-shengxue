-- V29: 生成日志表增加参考可见时刻列
-- submit 时固化 visibleTimeOriginal（epoch ms），finalize 落库，避免运营改配置后历史卡片显示被篡改
ALTER TABLE t_report_generation_log ADD COLUMN visible_time BIGINT DEFAULT NULL COMMENT '参考可见时刻(epoch ms,submit时固化)' AFTER real_compute_ms;
