-- V104: shengxue_G1 省控线卡「这条赛道是什么格局」三类批次 × 最新三年
-- 依据: 用户拍板 —— 展示本科线(本科批)/专科线(专科批)/特控线(特殊类型招生控制线)三类、最新三年数据。
--       引擎侧(RemoteHttpAdapter.mergeAndTrim)已做双源拼接+同口径过滤，模板侧同步改造：
--       ① 表格按「最新三年 × 三类批次」兜底过滤（score_rank 兜底链路的数据未经引擎过滤，需模板侧过滤）；
--       ② 合并数据带科类标签(typeName 物理类/历史类)时展示「科类」列（原「选科」），无科类自动隐藏；
--       ③ 措辞更新：card-sub 注明近三年与三类批次，「省控线」列头改「分数线」（涵盖专科线）。
--       AI 参考线兜底链(ai.reportData.baseline)保持不变。
-- 幂等: 精确 REPLACE + 存在性守卫（本省省控线（真实数据 → 近三年省控线）。
-- 回滚: V104_rollback.sql（从 report_template_backup_v104 恢复模板全文/数据源配置）。

-- 0) 备份模板全文 + 数据源配置（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v104 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V104 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v104 (template_code, html_content, data_source_config, version)
SELECT template_code, html_content, data_source_config, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v104 b WHERE b.template_code = t_report_template.template_code);

-- 1) 模板 2.2：三类批次 × 最新三年 + 科类列 + 措辞更新
UPDATE t_report_template
SET html_content = REPLACE(html_content,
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
<#else><div class="degraded">暂无省控线数据。</div></#if>
<div class="mt-12 text-sm text-sub">上本科越来越容易，上好大学还是那么难。中段分数，一分压倒上千人。</div></div>
',
'<#-- 2.2 全省数据基线 -->
<div class="card"><div class="card-header"><div><div class="card-title">这条赛道是什么格局？</div><div class="card-sub">本省近三年省控线（本科线/专科线/特控线，真实数据，缺失时智能体生成参考线）</div></div><span class="tag tag-info">免费</span></div>
<#assign ctrlLines=[]>
<#if provinceControl?? && provinceControl.items?? && provinceControl.items?is_sequence && (provinceControl.items?size > 0)><#assign ctrlLines=provinceControl.items>
<#elseif scoreRank?? && scoreRank.provinceControlLines?? && scoreRank.provinceControlLines?is_sequence && (scoreRank.provinceControlLines?size > 0)><#assign ctrlLines=scoreRank.provinceControlLines></#if>
<#-- 最新三年 × 本科线/专科线/特控线（引擎双源拼接已过滤；score_rank 兜底数据未经引擎过滤，此处兜底过滤） -->
<#assign coreLines=[]>
<#assign maxYear=0>
<#list ctrlLines as l>
<#if (l.batchName)?? && (l.batchName == "本科批" || l.batchName == "专科批" || l.batchName?contains("特殊类型")) && (l.year)??>
<#assign ys="${l.year}">
<#if ys?length gte 4><#assign y=ys?substring(0,4)?number><#if y gt maxYear><#assign maxYear=y></#if><#assign coreLines=coreLines + [l]></#if>
</#if>
</#list>
<#assign lines=[]>
<#list coreLines as l>
<#assign ys="${l.year}">
<#if ys?substring(0,4)?number gte maxYear - 2><#assign lines=lines + [l]></#if>
</#list>
<#if lines?size gt 0>
<#assign hasType=false>
<#list lines as l><#if (l.typeName)??><#assign hasType=true></#if></#list>
<table class="data-table"><thead><tr><th>年份</th><#if hasType><th>科类</th></#if><th>批次</th><th>分数线</th><th>对应位次</th></tr></thead><tbody>
<#list lines as l><tr><td>${(l.year)!"暂无"}</td><#if hasType><td>${(l.typeName)!"暂无"}</td></#if><td>${(l.batchName)!"暂无"}</td><td>${(l.score)!"暂无"}</td><td>${(l.rank)!"暂无"}</td></tr></#list>
</tbody></table>
<#elseif ai.reportData?? && ai.reportData?is_hash && ai.reportData.baseline?? && ai.reportData.baseline?is_sequence && (ai.reportData.baseline?size > 0)>
<div class="text-sm text-sub mb-8">省控线数据暂缺，以下为智能体按公开政策生成的参考线。</div>
<table class="data-table"><thead><tr><th>年份</th><th>特控线</th><th>本科线</th></tr></thead><tbody>
<#list ai.reportData.baseline as b><tr><td>${(b.year)!"暂无"}</td><td>${(b.special)!"暂无"}</td><td>${(b.undergraduate)!"暂无"}</td></tr></#list>
</tbody></table>
<#else><div class="degraded">暂无省控线数据。</div></#if>
<div class="mt-12 text-sm text-sub">上本科越来越容易，上好大学还是那么难。中段分数，一分压倒上千人。</div></div>
')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%本省省控线（真实数据，缺失时智能体生成参考线）%';

-- 2) 模板版本号 +1（V103 定版 2.12 → 2.13）
UPDATE t_report_template
SET version = '2.13'
WHERE template_code = 'shengxue_G1';
