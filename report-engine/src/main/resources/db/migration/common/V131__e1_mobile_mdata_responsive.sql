-- ============================================================
-- V131: E1 就业趋势卡窄屏响应式修复（修复长专业名被挤成竖排/绿色tag条错位）
-- 根因: V19 定义 .mdata-tag { white-space:nowrap }（不换行），
--       移动端 @media 未覆盖。窄屏下 mdata-head-table 三列表格被压缩，
--       专业名最长的行（如"新闻采编与制作"8字）被挤成竖排、tag 错位/重叠，
--       而 PDF（桌面宽）正常。
-- 修复: 移动端 @media 内对 .mdata-head-table 加 table-layout:fixed，
--       第3列(tag) white-space:normal + word-break:break-word（允许换行），
--       第2列(专业名) word-break:break-all（长名自动断行不竖排）。
-- 幂等: 以 REPLACE 锚点文本替换；目标模板已含修复标记则跳过（可重复执行）。
-- 回滚: V131_rollback.sql
-- ============================================================

-- 锚点: 移动端 media query 内的 .mdata-tag 窄屏规则（V23 加入）
UPDATE t_report_template
SET html_content = REPLACE(
  html_content,
  '.mdata-tag { font-size:11px; }',
  '.mdata-tag { font-size:11px; }
    .mdata-head-table { table-layout:fixed; }
    .mdata-head-table td:nth-child(3) { white-space:normal; word-break:break-word; }
    .mdata-name { word-break:break-all; }
    /* V131: 就业趋势卡窄屏修复 - 长专业名不竖排、tag可换行不重叠 */'
)
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%.mdata-tag { font-size:11px; }%'
  AND html_content NOT LIKE '%V131: 就业趋势卡窄屏修复%';