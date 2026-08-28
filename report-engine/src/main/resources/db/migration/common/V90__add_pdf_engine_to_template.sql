-- ============================================================
-- V90: t_report_template 增加 pdf_engine 列（PDF渲染引擎配置驱动）
--
-- 说明：
--   1. 仅加列、默认 'openhtmltopdf'，**不切流**（shengxue_G1 保持 openhtmltopdf，
--      TASK-PDF-11 Chromium 验收通过后再经 V91 切流）。
--   2. 引擎选择由模板配置驱动（AGENTS.md 红线：禁止 templateCode 字面量分支，
--      PdfRendererRegistry 按 engineName 分发）。
--   3. 幂等：列已存在则跳过（沿用 V31__shengxue_report_upgrade 的 PREPARE 模式）。
-- 回滚: V90_rollback.sql
-- ============================================================
SET @has_pdf_engine = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 't_report_template' AND COLUMN_NAME = 'pdf_engine'
);
SET @ddl = IF(@has_pdf_engine = 0,
  'ALTER TABLE t_report_template ADD COLUMN pdf_engine VARCHAR(20) NOT NULL DEFAULT ''openhtmltopdf'' COMMENT ''PDF渲染引擎: openhtmltopdf|chromium''',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
