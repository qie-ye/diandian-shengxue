-- V73: shengxue_G1 全省位置/换算过程接入 score_rank 硬数据（省排名百分比/总分/位次）
-- 背景: 用户要求"以提供的数据为准"。8084 dataView=score_rank 返回真实硬数据:
--       score(总分)/rank(位次)/provinceRankPercent(省排名百分比, 如"8.86%")。
--       当前模板 ① L1 全省位置读 ai.reportData.province.range(AI编) ② 2.4换算过程读 ai.reportData.conversion(AI编)。
-- 实现: ① L1 全省位置: scoreRank.provinceRankPercent 有值则显示"全省前 X%（数据服务）"，
--          否则回退 ai.reportData.province.range（AI 估算），再缺失显示"暂无"；
--       ② 2.4 换算过程: 显示 总分 score → 位次 rank → 省排名百分比 provinceRankPercent（真实数据），
--          缺失对应项显示"暂无"；说明文案保持。
-- 幂等: 精确 REPLACE 两处模板片段。
-- 回滚: V73_rollback.sql（从 report_template_backup_v73 恢复全文 + 版本号）。

-- 0) 备份当前模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v73 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V73 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v73 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v73 b WHERE b.template_code = t_report_template.template_code);

UPDATE t_report_template
SET version = '2.5'
WHERE template_code = 'shengxue_G1';

-- 1) L1 全省位置：scoreRank.provinceRankPercent 优先
UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '<div class="insight-label">在全省大概什么位置？</div><div class="insight-value">预估全省同选科（${(ai.reportData.province.type)!"-"}）前 ${(ai.reportData.province.range)!"-"}</div>',
  '<div class="insight-label">在全省大概什么位置？</div><div class="insight-value"><#if scoreRank?? && scoreRank.provinceRankPercent?? && scoreRank.provinceRankPercent?has_content>全省前 ${scoreRank.provinceRankPercent}（数据服务）<#else>预估全省同选科（${(ai.reportData.province.type)!"-"}）前 ${(ai.reportData.province.range)!"暂无"}</#if></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%在全省大概什么位置？%'
  AND html_content LIKE '%ai.reportData.province.range%';

-- 2) 2.4 换算过程：scoreRank 硬数据（总分→位次→省排名百分比），缺失显"暂无"
UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '<p class="text-sm text-sub">${(ai.reportData.conversion.rank)!"-"} → 校内百分位 ${(ai.reportData.conversion.schoolPct)!"-"} → 预估全省占比 ${(ai.reportData.conversion.output)!"-"}<br>${(ai.reportData.conversion.note)!"结合本校近三年毕业生去向映射"}</p>',
  '<p class="text-sm text-sub"><#if scoreRank?? && scoreRank.score?? && scoreRank.score?has_content>总分 ${scoreRank.score}<#else>总分 暂无</#if> → <#if scoreRank?? && scoreRank.rank?? && scoreRank.rank?has_content>位次 ${scoreRank.rank}<#else>位次 暂无</#if> → <#if scoreRank?? && scoreRank.provinceRankPercent?? && scoreRank.provinceRankPercent?has_content>省排名前 ${scoreRank.provinceRankPercent}<#else>省排名 暂无</#if><br>${(ai.reportData.conversion.note)!"校排 → 校内百分位 → 省排占比换算（数据服务优先，缺数据显示暂无）"}</p>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%ai.reportData.conversion.rank%';