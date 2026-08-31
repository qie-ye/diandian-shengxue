-- V117 回滚：zhiyuan_E1 v2.5 → v2.4（撤销文案语义修正 + 薪酬声明条件化）
-- 注意: 第 7 项回滚的前提是当前为条件化 FTL 文本；若从未应用过 V117，REPLACE 守卫不命中、零副作用

-- 1) 区块5 badge 回退
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'TOP${topMajors?size} 推荐专业',
'TOP${topMajors?size} 高频专业')
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%TOP${topMajors?size} 推荐专业%';

-- 2) 区块5 引言回退
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'针对推荐引擎结合考生志愿表与个人测评推荐的前 ${topMajors?size} 个重点专业',
'针对考生志愿表中出现频率最高的前 ${topMajors?size} 大核心专业')
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%针对推荐引擎结合考生志愿表与个人测评推荐的前%';

-- 3) 区块6 引言回退
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'从数据服务推荐专业中提取TOP${topMajors?size}重点专业',
'从考生志愿表中提取TOP${topMajors?size}高频专业')
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%从数据服务推荐专业中提取TOP${topMajors?size}重点专业%';

-- 4) 区块7 引言回退
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'按TOP${topMajors?size}推荐专业',
'按志愿表TOP${topMajors?size}高频专业')
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%按TOP${topMajors?size}推荐专业%';

-- 5) 区块8 引言回退
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'展示TOP${topMajors?size}推荐专业毕业生入职',
'展示TOP${topMajors?size}高频专业毕业生入职')
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%展示TOP${topMajors?size}推荐专业毕业生入职%';

-- 6) 区块9 引言回退
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'从TOP${topMajors?size}推荐专业出发',
'从志愿表TOP${topMajors?size}专业出发')
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%从TOP${topMajors?size}推荐专业出发%';

-- 7) 薪酬声明回退为静态
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="note-box"><#if recommendMajors?? && recommendMajors.salaryAiGenerated?? && recommendMajors.salaryAiGenerated>*部分专业薪酬数据为 AI 基于市场水平估算补充，三年/五年薪资为推算值，仅供参考。<#else>*数据来源：全国高校毕业生薪酬监测指数报告，三年/五年薪资为按复合增长率推算的估算值，仅供参考。</#if></div>',
'<div class="note-box">*数据来源：全国高校毕业生薪酬监测指数报告，三年/五年薪资为按复合增长率推算的估算值，仅供参考。</div>')
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%salaryAiGenerated%';

-- 8) 版本号回退
UPDATE t_report_template
SET version = '2.4'
WHERE template_code = 'zhiyuan_E1'
  AND version = '2.5';
