-- ============================================================
-- V91: shengxue_G1 切流到 Chromium 引擎
--
-- 前置：TASK-PDF-11 Chromium 验收通过（服务器装浏览器+系统依赖+中文字体，
--       start.sh 已设 PLAYWRIGHT_BROWSERS_PATH=/opt/playwright；Node 探针 PDF_OK）。
-- 说明：引擎由模板配置驱动（pdf_engine 列），无代码分支；回滚执行 V91_rollback.sql。
-- ============================================================
UPDATE t_report_template
SET pdf_engine = 'chromium'
WHERE template_code = 'shengxue_G1';
