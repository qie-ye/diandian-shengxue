-- ============================================================
-- V117: zhiyuan_E1 模板 v2.4 → v2.5 — 专业数据语义修正 + 薪酬来源声明条件化
-- 背景（湖北专科报告 review 两项遗留）:
--   ① 模板文案写"从考生志愿表中提取TOP高频专业"，但数据源 recommendMajors
--      的真实语义是"推荐引擎基于志愿表+兴趣测评的推荐结果"。低频专业可被
--      高推荐分选中深度解读，文案与数据语义不符 → 观感冲突。
--      修正: 6 处文案改为"推荐专业"语义（数据源语义如实）。
--      保留"志愿表中出现 X 次"频次徽标（事实信息，提供透明度）。
--   ② 区块6 静态声明"数据来源：全国高校毕业生薪酬监测指数报告"，当薪资为
--      AI 兜底估算（数据服务字段级缺失 → injectEmploymentFallback）时
--      该声明失实。修正: Java 注入侧置 salaryAiGenerated 标记，
--      模板条件化声明（AI 估算时如实标注）。
-- 幂等: 每条 REPLACE 带 LIKE 守卫 + NOT LIKE 幂等守卫，重复执行零副作用
-- 回滚: V117_rollback.sql
-- ============================================================

-- 1) 区块5 badge: TOP高频专业 → TOP推荐专业
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'TOP${topMajors?size} 高频专业',
'TOP${topMajors?size} 推荐专业'),
  version = '2.5'
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%TOP${topMajors?size} 高频专业%'
  AND html_content NOT LIKE '%TOP${topMajors?size} 推荐专业%';

-- 2) 区块5 引言: 志愿表频次语义 → 推荐引擎语义
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'针对考生志愿表中出现频率最高的前 ${topMajors?size} 大核心专业',
'针对推荐引擎结合考生志愿表与个人测评推荐的前 ${topMajors?size} 个重点专业'),
  version = '2.5'
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%针对考生志愿表中出现频率最高的前 ${topMajors?size} 大核心专业%'
  AND html_content NOT LIKE '%针对推荐引擎结合考生志愿表与个人测评推荐的前%';

-- 3) 区块6 引言: 志愿表提取 → 数据服务推荐
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'从考生志愿表中提取TOP${topMajors?size}高频专业',
'从数据服务推荐专业中提取TOP${topMajors?size}重点专业'),
  version = '2.5'
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%从考生志愿表中提取TOP${topMajors?size}高频专业%'
  AND html_content NOT LIKE '%从数据服务推荐专业中提取TOP${topMajors?size}重点专业%';

-- 4) 区块7 引言: 按志愿表TOP高频 → 按TOP推荐
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'按志愿表TOP${topMajors?size}高频专业',
'按TOP${topMajors?size}推荐专业'),
  version = '2.5'
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%按志愿表TOP${topMajors?size}高频专业%'
  AND html_content NOT LIKE '%按TOP${topMajors?size}推荐专业%';

-- 5) 区块8 引言: TOP高频 → TOP推荐（V21 后含"可点击切换专业"后缀，子串两版兼容）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'展示TOP${topMajors?size}高频专业毕业生入职',
'展示TOP${topMajors?size}推荐专业毕业生入职'),
  version = '2.5'
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%展示TOP${topMajors?size}高频专业毕业生入职%'
  AND html_content NOT LIKE '%展示TOP${topMajors?size}推荐专业毕业生入职%';

-- 6) 区块9 引言: 从志愿表TOP → 从TOP推荐（V21 后含"可点击切换专业"后缀，子串两版兼容）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'从志愿表TOP${topMajors?size}专业出发',
'从TOP${topMajors?size}推荐专业出发'),
  version = '2.5'
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%从志愿表TOP${topMajors?size}专业出发%'
  AND html_content NOT LIKE '%从TOP${topMajors?size}推荐专业出发%';

-- 7) 区块6 薪酬数据来源声明: 静态声明 → 条件化（AI 兜底估算时如实标注）
--    依赖 Java 注入侧 injectEmploymentFallback 置 recommendMajors.salaryAiGenerated
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="note-box">*数据来源：全国高校毕业生薪酬监测指数报告，三年/五年薪资为按复合增长率推算的估算值，仅供参考。</div>',
'<div class="note-box"><#if recommendMajors?? && recommendMajors.salaryAiGenerated?? && recommendMajors.salaryAiGenerated>*部分专业薪酬数据为 AI 基于市场水平估算补充，三年/五年薪资为推算值，仅供参考。<#else>*数据来源：全国高校毕业生薪酬监测指数报告，三年/五年薪资为按复合增长率推算的估算值，仅供参考。</#if></div>'),
  version = '2.5'
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%<div class="note-box">*数据来源：全国高校毕业生薪酬监测指数报告%'
  AND html_content NOT LIKE '%recommendMajors.salaryAiGenerated%';

-- 8) 版本号统一收口（防个别 REPLACE 守卫未命中时版本漏 bump）
UPDATE t_report_template
SET version = '2.5'
WHERE template_code = 'zhiyuan_E1'
  AND version = '2.4';
