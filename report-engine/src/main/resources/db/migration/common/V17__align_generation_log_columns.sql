-- V17: 修复 t_report_generation_log 列名对齐 ReportGenerationLog 实体
-- 实体使用: ai_tokens_used, rating, status(VARCHAR)

-- ai_token_used → ai_tokens_used
ALTER TABLE t_report_generation_log CHANGE ai_token_used ai_tokens_used INT DEFAULT 0 COMMENT 'Token消耗数';

-- user_rating → rating
ALTER TABLE t_report_generation_log CHANGE user_rating rating INT COMMENT '用户评分1-5';

-- status: TINYINT → VARCHAR(20)
ALTER TABLE t_report_generation_log MODIFY status VARCHAR(20) DEFAULT 'PENDING' COMMENT 'PENDING/GENERATING/SUCCESS/FAILED';
