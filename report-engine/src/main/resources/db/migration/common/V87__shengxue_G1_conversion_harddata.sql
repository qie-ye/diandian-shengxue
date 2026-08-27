-- V87: shengxue_G1 2.4 校排→省排换算卡改读 8084 score_rank 硬数据优先（AI 估算兜底）
-- 依据: 用户拍板（可选优化）—— 换算卡不再纯 AI 生成，改为：
--       ① 优先 scoreRank 硬数据：provinceRankPercent（真实全省占比，来自一分一段表）+ score/rank（总分/位次）；
--       ② 回退 ai.reportData.conversion（AI 估算，标注"结合本校近三年毕业生去向映射"）；
--       ③ 再回退"换算结果暂不可用"。
-- 说明: 与并发的 V83 evi_03_conversion 组件（ctx.scoreRank 硬数据优先）口径一致；符合"AI 不产数"原则。
--       该卡位于 2.2-2.6 AI 板块内（外层 #if ai.reportData?? 存在时才会渲染），硬数据分支仍受外层 gate 约束。
-- 幂等: 精确 REPLACE + 存在性守卫（%scoreRank.provinceRankPercent%）。
-- 回滚: V87_rollback.sql（从 report_template_backup_v87 恢复全文 + 版本号）。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v87 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V87 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v87 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v87 b WHERE b.template_code = t_report_template.template_code);

-- 1) 2.4 换算卡：硬数据优先 → AI 兜底 → 暂无
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="card"><div class="card-header"><div><div class="card-title">这个结论靠谱吗？</div><div class="card-sub">校排 → 省排占比换算全过程</div></div><span class="tag tag-info">已解锁</span></div>
<p class="text-sm text-sub">${(ai.reportData.conversion.rank)!"-"} → 校内百分位 ${(ai.reportData.conversion.schoolPct)!"-"} → 预估全省占比 ${(ai.reportData.conversion.output)!"-"}<br>${(ai.reportData.conversion.note)!"结合本校近三年毕业生去向映射"}</p></div>',
'<div class="card"><div class="card-header"><div><div class="card-title">这个结论靠谱吗？</div><div class="card-sub">校排 → 省排占比换算全过程</div></div><span class="tag tag-info">已解锁</span></div>
<#if scoreRank?? && ((scoreRank.provinceRankPercent?? && scoreRank.provinceRankPercent?has_content) || (scoreRank.rank?? && scoreRank.rank?has_content) || (scoreRank.score?? && scoreRank.score?has_content))>
<p class="text-sm text-sub">总分 ${(scoreRank.score)!"-"}<#if scoreRank.rank?? && scoreRank.rank?has_content> → 位次 ${scoreRank.rank}</#if><#if scoreRank.provinceRankPercent?? && scoreRank.provinceRankPercent?has_content> → 全省排名前 ${scoreRank.provinceRankPercent}（数据服务）</#if><br><span class="text-xs text-sub">校排→省排换算基于位次库（一分一段表）真实数据</span></p>
<#elseif ai.reportData?? && ai.reportData?is_hash && ai.reportData.conversion??>
<p class="text-sm text-sub">${(ai.reportData.conversion.rank)!"-"} → 校内百分位 ${(ai.reportData.conversion.schoolPct)!"-"} → 预估全省占比 ${(ai.reportData.conversion.output)!"-"}<br>${(ai.reportData.conversion.note)!"结合本校近三年毕业生去向映射"}</p>
<#else><div class="degraded">换算结果暂不可用。</div></#if>
</div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%这个结论靠谱吗？%'
  AND html_content NOT LIKE '%scoreRank.provinceRankPercent%';

-- 2) 版本号 +1（V86 定版 2.9 → 3.0）
UPDATE t_report_template
SET version = '3.0'
WHERE template_code = 'shengxue_G1';