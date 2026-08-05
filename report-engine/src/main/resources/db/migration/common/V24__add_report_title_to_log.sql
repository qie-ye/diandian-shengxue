-- V24: 报告名称持久化
-- 报告生成时固化名称（省份+选科+分数），不随用户切换定位而变化
ALTER TABLE t_report_generation_log ADD COLUMN report_title VARCHAR(255) DEFAULT NULL COMMENT '报告名称（生成时固化）' AFTER pdf_url;
