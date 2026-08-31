-- V118 回滚：撤销区块7 就业率"（AI估算）"角标，版本 2.6 → 2.5
-- 注意: 回滚前提是模板含 employmentAiGenerated 条件角标；若从未应用过 V118，守卫不命中、零副作用

-- 1) 区块7 就业率单元格: 移除"（AI估算）"角标
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'就业率: <b style="color:${palette[m_index % 5]};">${m.employmentRate!"-"}</b><#if m.employmentAiGenerated?? && m.employmentAiGenerated>（AI估算）</#if></span></td>',
'就业率: <b style="color:${palette[m_index % 5]};">${m.employmentRate!"-"}</b></span></td>')
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%employmentAiGenerated%';

-- 2) 版本号回退
UPDATE t_report_template
SET version = '2.5'
WHERE template_code = 'zhiyuan_E1'
  AND version = '2.6';