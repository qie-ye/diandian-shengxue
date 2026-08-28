-- ============================================================
-- V98: zhiyuan_E1 切流到 Chromium 引擎
--
-- 前置：G1 已切流验证（V91）；chromium 渲染器/服务器已就绪。
-- 说明：引擎由模板配置驱动（pdf_engine 列），无代码分支；回滚执行 V98_rollback.sql。
-- 注意：应用后必须清模板缓存（redis-cli DEL template:cache:template:code:zhiyuan_E1 ...）+ 重启清 L1。
-- ============================================================
UPDATE t_report_template
SET pdf_engine = 'chromium'
WHERE template_code = 'zhiyuan_E1';
