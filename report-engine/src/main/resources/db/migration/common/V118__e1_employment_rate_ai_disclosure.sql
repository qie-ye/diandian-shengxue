-- ============================================================
-- V118: zhiyuan_E1 模板 v2.5 → v2.6 — 区块7 就业率 AI 兜底估算按专业标注
-- 背景: V117 仅对区块6 薪酬做了 AI 兜底声明条件化；区块7 就业率/招聘热度
--       (employmentRate/empGrowth) 被 injectEmploymentFallback AI 兜底注入时
--       仍以"事实"呈现、无任何标注。尤其专科冷门专业（学前教育/运动防护等）
--       薪酬库无数据、就业率由 AI 兜底估算时，读报告者无法分辨"真实数据"与"AI 估算"。
-- 本版本: Java 注入侧对 AI 兜底填充的专业置 recommendMajors.majors[].employmentAiGenerated；
--         模板区块7 就业率单元格在该标记为真时渲染"（AI估算）"角标，如实标注数据来源。
-- 幂等: REPLACE + LIKE 守卫 + NOT LIKE 幂等守卫，重复执行零副作用
-- 回滚: V118_rollback.sql
-- ============================================================

-- 1) 区块7 就业率单元格: 就业率后按专业条件渲染"（AI估算）"角标
--    （以就业率单元格右侧"</b></span></td>"为收敛锚点，全局唯一）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'就业率: <b style="color:${palette[m_index % 5]};">${m.employmentRate!"-"}</b></span></td>',
'就业率: <b style="color:${palette[m_index % 5]};">${m.employmentRate!"-"}</b><#if m.employmentAiGenerated?? && m.employmentAiGenerated>（AI估算）</#if></span></td>'),
  version = '2.6'
WHERE template_code = 'zhiyuan_E1'
  AND html_content LIKE '%${m.employmentRate!"-"}%'
  AND html_content NOT LIKE '%employmentAiGenerated%';

-- 2) 版本号统一收口（防 REPLACE 守卫未命中时版本漏 bump）
UPDATE t_report_template
SET version = '2.6'
WHERE template_code = 'zhiyuan_E1'
  AND version = '2.5';