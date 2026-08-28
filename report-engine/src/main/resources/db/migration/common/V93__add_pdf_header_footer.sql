-- ============================================================
-- V93: t_report_template 增加 PDF 页眉/页脚配置列 + shengxue_G1 配置页码页脚
--
-- 说明：
--   1. pdf_header/pdf_footer 为模板级配置（配置驱动，禁 templateCode 字面量分支）；
--      仅 chromium 引擎渲染页眉页脚（openhtmltopdf 引擎忽略，P5：本期只做 G1）。
--   2. 占位符：{reportTitle}（生成时替换为报告标题）、{page}/{total}（渲染器替换为页码）。
--   3. NULL/空 = 不渲染对应页眉/页脚。
-- 回滚: V93_rollback.sql
-- ============================================================
SET @has_pdf_header = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 't_report_template' AND COLUMN_NAME = 'pdf_header'
);
SET @ddl = IF(@has_pdf_header = 0,
  'ALTER TABLE t_report_template ADD COLUMN pdf_header VARCHAR(255) NULL COMMENT ''PDF页眉文本(空=不渲染,支持{reportTitle};仅chromium引擎)''',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_pdf_footer = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 't_report_template' AND COLUMN_NAME = 'pdf_footer'
);
SET @ddl = IF(@has_pdf_footer = 0,
  'ALTER TABLE t_report_template ADD COLUMN pdf_footer VARCHAR(255) NULL COMMENT ''PDF页脚文本(空=不渲染,支持{page}/{total};仅chromium引擎)''',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- shengxue_G1 配置页眉=报告标题、页脚=页码
-- 注：页脚中文以 UTF-8 十六进制（UNHEX）写入，避免跨环境/客户端编码损坏（plink/stdin 中文易乱码）。
UPDATE t_report_template
SET pdf_header = '{reportTitle}',
    pdf_footer = CONVERT(UNHEX('E7ACAC207B706167657D202F207B746F74616C7D20E9A1B5') USING utf8mb4)
WHERE template_code = 'shengxue_G1';
