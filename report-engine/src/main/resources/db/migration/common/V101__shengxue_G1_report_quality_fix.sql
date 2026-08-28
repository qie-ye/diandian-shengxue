-- V101: shengxue_G1 报告质量修复（省控线真实数据 + 提分卡改名与 Top-4）
-- 依据: 用户拍板 ——
--  ① 省控线卡片「这条赛道是什么格局？」改用报告页传递的省份（province_control 按省份查，无需 gkInfoId），
--     不再依赖 score_rank.provinceControlLines（其按学生档案 gkInfoId 查，档案省份与报告页省份不一致时
--     会查空）。链路: ① provinceControl.items（真实省控线，按报告页省份）→
--     ② scoreRank.provinceControlLines（8084 近3年）→ ③ ai.reportData.baseline（AI 参考线）→ ④ 暂无。
--  ② 提分卡「15-25 分从哪来？」改名「提分从哪来」，固定展示进步空间最大的前 4 科：
--     多于 4 条时只展示前 4（进步空间小的不展示）；不足 4 条时 AI 补齐最优的 4 条（见提示词 v8）。
-- 说明: 本迁移幂等 —— 对已应用 V85/V86 的库自动跳过对应步骤（存在性守卫）。
-- 回滚: V101_rollback.sql（从 report_template_backup_v101 恢复模板全文/数据源配置；提示词从 v7 版本表恢复 + 删 v8）。

-- 0) 备份模板全文 + 数据源配置（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v101 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V101 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v101 (template_code, html_content, data_source_config, version)
SELECT template_code, html_content, data_source_config, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v101 b WHERE b.template_code = t_report_template.template_code);

-- 1) 数据源：新增 province_control（按省份查真实省控线，report-engine 会从请求 context.province 透传）
UPDATE t_report_template
SET data_source_config = '{"sources": [
      {"type": "BUILTIN", "function": "getCurrentDate", "resultKey": "generateDate"},
      {"type": "REMOTE", "dataView": "score_weight_result", "resultKey": "scoreWeightResult"},
      {"type": "REMOTE", "dataView": "score_rank", "resultKey": "scoreRank"},
      {"type": "REMOTE", "dataView": "province_control", "resultKey": "provinceControl"}
    ]}'
WHERE template_code = 'shengxue_G1'
  AND (data_source_config IS NULL OR data_source_config NOT LIKE '%province_control%');

-- 2) 模板 2.2：真实省控线优先（provinceControl.items）→ score_rank 近3年 → AI 参考线 → 暂无
--    目标为「本省近3年省控线」旧块（V86 未生效的库）；V86 已生效的库（已含 provinceControl.items）跳过。
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#-- 2.2 全省数据基线 -->
<div class="card"><div class="card-header"><div><div class="card-title">这条赛道是什么格局？</div><div class="card-sub">本省近3年省控线</div></div><span class="tag tag-info">免费</span></div>
<#if scoreRank?? && scoreRank.provinceControlLines?? && scoreRank.provinceControlLines?is_sequence && (scoreRank.provinceControlLines?size > 0)>
<table class="data-table"><thead><tr><th>年份</th><th>选科</th><th>批次</th><th>省控线</th><th>对应位次</th></tr></thead><tbody>
<#list scoreRank.provinceControlLines as l><tr><td>${l.year!"暂无"}</td><td>${l.typeName!"暂无"}</td><td>${l.batchName!"暂无"}</td><td>${l.score!"暂无"}</td><td>${l.rank!"暂无"}</td></tr></#list>
</tbody></table>
<#else><div class="degraded">暂无省控线数据。</div></#if>',
'<#-- 2.2 全省数据基线 -->
<div class="card"><div class="card-header"><div><div class="card-title">这条赛道是什么格局？</div><div class="card-sub">本省省控线（真实数据，缺失时智能体生成参考线）</div></div><span class="tag tag-info">免费</span></div>
<#assign ctrlLines=[]>
<#if provinceControl?? && provinceControl.items?? && provinceControl.items?is_sequence && (provinceControl.items?size > 0)><#assign ctrlLines=provinceControl.items>
<#elseif scoreRank?? && scoreRank.provinceControlLines?? && scoreRank.provinceControlLines?is_sequence && (scoreRank.provinceControlLines?size > 0)><#assign ctrlLines=scoreRank.provinceControlLines></#if>
<#if ctrlLines?size gt 0>
<#assign hasType=(ctrlLines[0].typeName??)>
<table class="data-table"><thead><tr><th>年份</th><#if hasType><th>选科</th></#if><th>批次</th><th>省控线</th><th>对应位次</th></tr></thead><tbody>
<#list ctrlLines as l><tr><td>${(l.year)!"暂无"}</td><#if hasType><td>${(l.typeName)!"暂无"}</td></#if><td>${(l.batchName)!"暂无"}</td><td>${(l.score)!"暂无"}</td><td>${(l.rank)!"暂无"}</td></tr></#list>
</tbody></table>
<#elseif ai.reportData?? && ai.reportData?is_hash && ai.reportData.baseline?? && ai.reportData.baseline?is_sequence && (ai.reportData.baseline?size > 0)>
<div class="text-sm text-sub mb-8">省控线数据暂缺，以下为智能体按公开政策生成的参考线。</div>
<table class="data-table"><thead><tr><th>年份</th><th>特控线</th><th>本科线</th></tr></thead><tbody>
<#list ai.reportData.baseline as b><tr><td>${(b.year)!"暂无"}</td><td>${(b.special)!"暂无"}</td><td>${(b.undergraduate)!"暂无"}</td></tr></#list>
</tbody></table>
<#else><div class="degraded">暂无省控线数据。</div></#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%本省近3年省控线%'
  AND html_content NOT LIKE '%provinceControl.items%';

-- 3) 模板 3.4：提分卡改名「提分从哪来」+ 固定展示前 4 科
--    分支 A：V85 未生效的库（旧卡片「15-25 分从哪来？」，SIT 当前状态）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#-- 3.4 提分性价比 -->
<#if ai.reportData.priority?? && ai.reportData.priority?is_sequence>
<div class="card"><div class="card-title mb-12">15-25 分从哪来？</div>
<table class="data-table"><thead><tr><th>优先级</th><th>科目</th><th>现状→目标</th><th>提分</th></tr></thead><tbody>
<#list ai.reportData.priority as pr><tr><td>${pr.rank}</td><td><strong>${pr.subject}</strong></td><td>${pr.from} → ${pr.to}</td><td>${pr.points}</td></tr></#list>
</tbody></table>
<div class="mt-16 text-sm text-sub"><#list ai.reportData.priority as pr><#if pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div></div>
</#if>',
'<#-- 3.4 提分性价比 -->
<#if ai.reportData.priority?? && ai.reportData.priority?is_sequence && (ai.reportData.priority?size > 0)>
<div class="card"><div class="card-header"><div><div class="card-title">提分从哪来</div><div class="card-sub">按各科提分空间排序，弱科优先 · 展示进步空间最大的 4 科</div></div><span class="tag tag-info">已解锁</span></div>
<table class="data-table gain-table"><thead><tr><th>优先级</th><th>科目</th><th>现状→目标</th><th>提分</th></tr></thead><tbody>
<#list ai.reportData.priority as pr><#if pr?index < 4><tr><td><span class="gain-rank">${(pr.rank)!"-"}</span></td><td><strong>${(pr.subject)!"-"}</strong></td><td>${(pr.from)!"-"} → ${(pr.to)!"-"}</td><td class="gain-pts">${(pr.points)!"-"}</td></tr></#if></#list>
</tbody></table>
<div class="mt-16 text-sm text-sub gain-note"><#list ai.reportData.priority as pr><#if pr?index < 4 && pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div></div>
</#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%15-25 分从哪来？%'
  AND html_content NOT LIKE '%提分从哪来%';

--    分支 B：V85 已生效的库（标题为 ${totalGain} 分从哪来？，gain-table 已存在）——改名 + Top-4
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="card-title">${(ai.reportData.totalGain)!"15-25"} 分从哪来？</div><div class="card-sub">总提分建议 ${(ai.reportData.totalGain)!"15-25"} 分 · 按各科提分空间排序，弱科优先</div>',
'<div class="card-title">提分从哪来</div><div class="card-sub"><#if ai.reportData.totalGain?? && ai.reportData.totalGain?has_content>总提分建议 ${ai.reportData.totalGain} 分 · </#if>按各科提分空间排序，弱科优先 · 展示进步空间最大的 4 科</div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%${(ai.reportData.totalGain)!"15-25"} 分从哪来？%'
  AND html_content NOT LIKE '%提分从哪来%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#list ai.reportData.priority as pr><tr><td><span class="gain-rank">${(pr.rank)!"-"}</span></td><td><strong>${(pr.subject)!"-"}</strong></td><td>${(pr.from)!"-"} → ${(pr.to)!"-"}</td><td class="gain-pts">${(pr.points)!"-"}</td></tr></#list>',
'<#list ai.reportData.priority as pr><#if pr?index < 4><tr><td><span class="gain-rank">${(pr.rank)!"-"}</span></td><td><strong>${(pr.subject)!"-"}</strong></td><td>${(pr.from)!"-"} → ${(pr.to)!"-"}</td><td class="gain-pts">${(pr.points)!"-"}</td></tr></#if></#list>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%${(ai.reportData.totalGain)!"15-25"} 分从哪来？%'
  AND html_content NOT LIKE '%pr?index < 4%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="mt-16 text-sm text-sub gain-note"><#list ai.reportData.priority as pr><#if pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div></div>',
'<div class="mt-16 text-sm text-sub gain-note"><#list ai.reportData.priority as pr><#if pr?index < 4 && pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%${(ai.reportData.totalGain)!"15-25"} 分从哪来？%'
  AND html_content NOT LIKE '%pr?index < 4%';

-- 4) 模板 CSS：gain-table 样式（分支 A 需要，锚：.action-card 前插入；V85 已加过则跳过）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.action-card{border-left:4px solid var(--primary)}',
'.gain-table th{background:#F1F5F9;color:var(--text-sub);font-weight:600}
.gain-table td{border-bottom:1px dashed #E5E9F0}
.gain-rank{display:inline-flex;align-items:center;justify-content:center;width:22px;height:22px;border-radius:50%;background:var(--primary-light);color:var(--primary);font-weight:700;font-size:13px}
.gain-pts{font-weight:700;color:var(--primary)}
.gain-note{border-top:1px dashed #E5E9F0;padding-top:10px}
.action-card{border-left:4px solid var(--primary)}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.action-card{border-left:4px solid var(--primary)}%'
  AND html_content NOT LIKE '%gain-table th%';

-- 5) 提示词 v8：priority 至少 4 条 + 按进步空间排序取前 4（替换注意事项第 4 条）
UPDATE t_agent_prompt
SET content = REPLACE(content,
'4. priority 按性价比从高到低排序',
'4. priority 至少输出 4 条（rank ①-④ 起，可多于 4 条但模板只展示前 4 条），按各科提分空间/进步空间从大到小排序：进步空间最大的科目排最前；当明显可提分/有进步空间的科目超过 4 个时，只保留进步空间最大的前 4 个科目（其余不再列入，避免占位）；当不足 4 个时，把进步空间次优、仍有提升余地的科目纳入凑足 4 条（不得虚构或夸大提分空间；接近满分 tier=T1 或 score/full≥0.9 的优势科给 0-2 分或不提，不占用前 4 名额，除非确实无其他可提分科目）'),
  version = '8',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%4. priority 按性价比从高到低排序%'
  AND content NOT LIKE '%至少输出 4 条%';

-- 6) 版本表新增 v8（提示词版本归因：内容已升级为 v8）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '8', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v WHERE v.agent_code='xqzd_d1_report' AND v.version='8');

-- 7) 改动日志 PUBLISH 7→8
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '7', '8', '8', 'PRIORITY_TOP4_GAIN', NULL, output_schema, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log c
                  WHERE c.agent_code='xqzd_d1_report' AND c.from_version='7' AND c.to_version='8' AND c.reason='PRIORITY_TOP4_GAIN');

-- 8) 模板版本号 +1（SIT 当前 2.6 → 2.10）
UPDATE t_report_template
SET version = '2.10'
WHERE template_code = 'shengxue_G1';
