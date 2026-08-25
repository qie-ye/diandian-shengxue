-- V69 回滚: 恢复 shengxue_G1 数据源配置 v2.1 + 模板 2.2/2.5 原文案
-- 1) 数据源配置回滚（去掉 score_rank）
UPDATE t_report_template t
JOIN report_ds_config_backup_v69 b ON b.template_code = t.template_code
SET t.data_source_config = b.data_source_config,
    t.version = '2.1'
WHERE t.template_code = 'shengxue_G1';

DELETE FROM report_ds_config_backup_v69 WHERE template_code = 'shengxue_G1';

-- 2) 模板 2.2 反向替换
UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '<div class="card-header"><div><div class="card-title">这条赛道是什么格局？</div><div class="card-sub">本省近3年省控线</div></div><span class="tag tag-info">免费</span></div>
<#if scoreRank?? && scoreRank.provinceControlLines?? && scoreRank.provinceControlLines?is_sequence && (scoreRank.provinceControlLines?size > 0)>
<table class="data-table"><thead><tr><th>年份</th><th>选科</th><th>批次</th><th>省控线</th><th>对应位次</th></tr></thead><tbody>
<#list scoreRank.provinceControlLines as l><tr><td>${l.year!\"暂无\"}</td><td>${l.typeName!\"暂无\"}</td><td>${l.batchName!\"暂无\"}</td><td>${l.score!\"暂无\"}</td><td>${l.rank!\"暂无\"}</td></tr></#list>
</tbody></table>
<#else><div class="degraded">暂无省控线数据。</div></#if>',
  '<div class="card-header"><div><div class="card-title">这条赛道是什么格局？</div><div class="card-sub">广东省物理类分数线（2023-2026）</div></div><span class="tag tag-info">免费</span></div>
<#if ai.reportData.baseline?? && ai.reportData.baseline?is_sequence && (ai.reportData.baseline?size > 0)>
<table class="data-table"><thead><tr><th>年份</th><th>特控线</th><th>本科线</th></tr></thead><tbody>
<#list ai.reportData.baseline as b><tr><td>${b.year}</td><td>${b.special}</td><td>${b.undergraduate}</td></tr></#list>
</tbody></table>
<#else><div class="degraded">基线数据暂不可用。</div></#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%本省近3年省控线%';

-- 3) 模板 2.5 反向替换
UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '<div class="collapse"><div class="collapse-header">${(scoreRank.provinceRule.gkMode)!\"\"}模式与投档规则<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body"><table class="data-table"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>
<tr><td>高考模式</td><td>${(scoreRank.provinceRule.gkMode)!\"暂无\"}</td></tr>
<tr><td>投档模式</td><td>${(scoreRank.provinceRule.admissionMode)!\"暂无\"}</td></tr>
<tr><td>志愿数量</td><td>最多可填 ${(scoreRank.provinceRule.aspirationNum)!\"暂无\"} 个志愿，每志愿 ${(scoreRank.provinceRule.majorNum)!\"暂无\"} 个专业</td></tr>
<tr><td>调剂建议</td><td>${(scoreRank.provinceRule.isAdjust?? && scoreRank.provinceRule.isAdjust)?string(\"建议服从调剂\",\"不建议服从调剂\")}</td></tr>
</tbody></table></div></div>',
  '<div class="collapse"><div class="collapse-header">广东"3+1+2"模式与赋分规则<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body"><table class="data-table"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>
<tr><td>广东模式"3+1+2"</td><td>语数外统考 + 物理/历史二选一 + 化学生物政治地理四选二</td></tr>
<tr><td>等级赋分</td><td>四选二科目按排名赋分，不按卷面分</td></tr>
<tr><td>批次与投档</td><td>本科批按"院校专业组"平行志愿投档</td></tr>
</tbody></table></div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%模式与投档规则%';