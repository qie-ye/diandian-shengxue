-- V22: 图表 SVG 优先 + PNG 降级兜底
-- 版本变更: v1.2 → v1.3
-- 策略:
--   SVG 优先 — Web/PDF 均使用内联 SVG（PdfGenerator 已启用 BatikSVGDrawer）
--   PNG 降级 — 仅当 SVG 数据不可用时，模板 <#elseif> 自动降级到 PNG
--   Java 端 generateCharts() 同时产出 SVG + PNG，模板按优先级选择
-- 改动:
--   1. SVG 容器加 svg-chart class, PNG 容器加 png-chart class（调试/样式锚点）
--   2. 模板保持原有 <#if SVG><#elseif PNG></#if> 优先级逻辑不变

-- ============================================================
-- 1. 薪酬趋势 SVG容器: <div class="chart-box"> → <div class="chart-box svg-chart">
-- ============================================================
UPDATE t_report_template SET html_content = REPLACE(
  html_content,
  '<#assign sc = ai.salaryChart>
    <div class="chart-box">
      <div class="chart-legend">',
  '<#assign sc = ai.salaryChart>
    <div class="chart-box svg-chart">
      <div class="chart-legend">'
) WHERE template_code = 'zhiyuan_E1';

-- ============================================================
-- 2. 就业趋势 SVG容器
-- ============================================================
UPDATE t_report_template SET html_content = REPLACE(
  html_content,
  '<#assign ec = ai.empChart>
    <div class="chart-box">
      <div class="chart-legend">',
  '<#assign ec = ai.empChart>
    <div class="chart-box svg-chart">
      <div class="chart-legend">'
) WHERE template_code = 'zhiyuan_E1';

-- ============================================================
-- 3. 薪酬趋势 PNG容器: 加 png-chart class
-- ============================================================
UPDATE t_report_template SET html_content = REPLACE(
  html_content,
  '<div class="chart-box"><img src="data:image/png;base64,${ai.chart_salary_png}"',
  '<div class="chart-box png-chart"><img src="data:image/png;base64,${ai.chart_salary_png}"'
) WHERE template_code = 'zhiyuan_E1';

-- ============================================================
-- 4. 就业趋势 PNG容器
-- ============================================================
UPDATE t_report_template SET html_content = REPLACE(
  html_content,
  '<div class="chart-box"><img src="data:image/png;base64,${ai.chart_employment_png}"',
  '<div class="chart-box png-chart"><img src="data:image/png;base64,${ai.chart_employment_png}"'
) WHERE template_code = 'zhiyuan_E1';

-- 版本号更新
UPDATE t_report_template SET version = '1.3'
WHERE template_code = 'zhiyuan_E1';
