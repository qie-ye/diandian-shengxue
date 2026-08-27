-- V88: shengxue_G1 2.1 段位图/雷达 —— 真实 tier 缺失时回退智能体生成（AI 参考段位）
-- 依据: 用户拍板 —— 8084 新分段接口未就绪前，段位图/雷达先用智能体生成兜底，保证报告完整；
--       后续接口做完再切换真实数据。
-- 实现: ① segList 优先来自前端 scores[].scores[]（含真实 tier）；若无任何 tier，
--       回退用 ai.reportData.portraits[].tier（智能体按得分率估算的参考段位，映射为 subjectName/tier）；
--       ② 图上方标注"AI 参考段位（8084 分段数据未接入…）"；
--       ③ seg-score 显示做空安全（AI 来源无 score 时显示 "-"）。
-- 注意: 依赖提示词 v9（V89）——输入无 tier 时智能体允许给出 AI 参考段位；输入有 tier 时仍以输入为准。
-- 幂等: 精确 REPLACE + 存在性守卫（%segSource% / %AI 参考段位%）。
-- 回滚: V88_rollback.sql（从 report_template_backup_v88 恢复全文 + 版本号）。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v88 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V88 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v88 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v88 b WHERE b.template_code = t_report_template.template_code);

-- 1) 编辑 A：segList 构建后追加 AI 参考段位回退（segSource=real/ai）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#assign segList=[]><#list scores as exam><#list exam.scores![] as it><#if it?? && it.subjectName??><#assign segList=segList + [it]></#if></#list></#list>
<#if segList?size gt 0>
<#assign hasAnyTier=false><#list segList as s><#if s.tier?? && s.tier?has_content><#assign hasAnyTier=true></#if></#list>',
'<#assign segList=[]><#list scores as exam><#list exam.scores![] as it><#if it?? && it.subjectName??><#assign segList=segList + [it]></#if></#list></#list>
<#if segList?size gt 0>
<#assign hasAnyTier=false><#assign segSource="real"><#list segList as s><#if s.tier?? && s.tier?has_content><#assign hasAnyTier=true></#if></#list>
<#if !hasAnyTier && ai.reportData?? && ai.reportData?is_hash && ai.reportData.portraits?? && ai.reportData.portraits?is_sequence && (ai.reportData.portraits?size>0)>
<#assign segSource="ai"><#assign segList=[]><#list ai.reportData.portraits as p><#if p?? && p.subject?? && p.subject?has_content && p.tier?? && p.tier?has_content><#assign segList=segList + [{"subjectName":p.subject,"tier":p.tier}]></#if></#list><#assign hasAnyTier=(segList?size gt 0)></#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<#assign hasAnyTier=false>%'
  AND html_content NOT LIKE '%segSource%';

-- 2) 编辑 B：seg-score 空安全（AI 来源无 score 时显示 "-"）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="seg-score">${s.score}<#if s.full?? && s.full?has_content>/${s.full}</#if></div>',
'<div class="seg-score"><#if s.score??>${s.score}<#if s.full?? && s.full?has_content>/${s.full}</#if><#else>-</#if></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<div class="seg-score">${s.score}%';

-- 3) 编辑 C：AI 来源时图表上方标注"AI 参考段位"
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#if hasAnyTier>
<div class="seg-chart">',
'<#if hasAnyTier>
<#if segSource=="ai"><div class="text-sm text-sub mb-8">AI 参考段位（8084 分段数据未接入，智能体按得分率估算）</div></#if>
<div class="seg-chart">')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<#if hasAnyTier>%'
  AND html_content NOT LIKE '%AI 参考段位%';

-- 4) 编辑 D：降级文案（不再写死"待 8084"）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#else><div class="degraded">各科段位待 8084 分段后展示。</div></#if>',
'<#else><div class="degraded">各科段位待分段数据接入。</div></#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%各科段位待 8084 分段后展示%';

-- 5) 版本号 +1（V86 定版 2.9 → 3.1；V87 未应用故跳 3.0）
UPDATE t_report_template
SET version = '3.1'
WHERE template_code = 'shengxue_G1';