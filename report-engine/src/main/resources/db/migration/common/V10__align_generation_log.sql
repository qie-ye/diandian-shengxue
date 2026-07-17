-- V10: ALTER t_report_generation_log 对齐 ReportGenerationLog 实体

ALTER TABLE t_report_generation_log ADD COLUMN IF NOT EXISTS task_id VARCHAR(64) NOT NULL DEFAULT '' COMMENT '任务ID(UUID)' AFTER id;
ALTER TABLE t_report_generation_log ADD COLUMN IF NOT EXISTS template_code VARCHAR(50) DEFAULT NULL COMMENT '模板代码' AFTER template_id;
ALTER TABLE t_report_generation_log ADD COLUMN IF NOT EXISTS level INT DEFAULT 1 COMMENT '报告级别' AFTER student_id;
ALTER TABLE t_report_generation_log ADD COLUMN IF NOT EXISTS html_content LONGTEXT COMMENT '生成的HTML内容' AFTER report_type;
ALTER TABLE t_report_generation_log ADD COLUMN IF NOT EXISTS pdf_url VARCHAR(500) COMMENT 'PDF存储URL' AFTER file_url;
ALTER TABLE t_report_generation_log ADD COLUMN IF NOT EXISTS energy_cost INT DEFAULT 0 COMMENT '消耗能量豆' AFTER user_rating;
ALTER TABLE t_report_generation_log ADD COLUMN IF NOT EXISTS total_cost_ms BIGINT DEFAULT 0 COMMENT '生成总耗时(ms)' AFTER ai_token_used;
ALTER TABLE t_report_generation_log ADD COLUMN IF NOT EXISTS updated_at DATETIME COMMENT '更新时间' AFTER created_at;
