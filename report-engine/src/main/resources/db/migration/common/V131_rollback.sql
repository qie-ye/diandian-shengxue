-- ============================================================
-- V131 回滚: 移除 E1 就业趋势窄屏修复 CSS（恢复 V19/V23 原样）
-- 幂等: 目标模板含修复标记才回滚；已回滚则跳过。
-- ============================================================

UPDATE t_report_template
SET html_content = REPLACE(
  html_content,
  '    .mdata-head-table { table-layout:fixed; }
    .mdata-head-table td:nth-child(3) { white-space:normal; word-break:break-word; }
    .mdata-name { word-break:break-all; }
    /* V131: 就业趋势卡窄屏修复 - 长专业名不竖排、tag可换行不重叠 */',
  ''
)
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%V131: 就业趋势卡窄屏修复%';

-- 清理替换后可能残留的多余空行（锚点行本身由 REPLACE 保留，这里只去插入块）
UPDATE t_report_template
SET html_content = REPLACE(html_content, '.mdata-tag { font-size:11px; }
', '.mdata-tag { font-size:11px; }')
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%.mdata-tag { font-size:11px; }
    .mdata-head-table %'
  AND html_content NOT LIKE '%V131: 就业趋势卡窄屏修复%';