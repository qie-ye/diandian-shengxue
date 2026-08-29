-- V111: shengxue_G1 省控线表年份合并单元格 + 换算卡结构化重排
-- 依据: 用户拍板 ——
--  ① 「这条赛道是什么格局」表同一年份在多行重复出现（3 年 × 4 行），年份列改为按年合并（rowspan），一年只显示一次；
--  ② 「这个结论靠谱吗」卡片内容太薄（单行 暂无 串联），重排为结构化明细表：
--     考试总分 / 校排名 / 班排名 / 全省排名占比 逐项展示（8084 优先 → 前端 scores 兜底 → 暂无（含原因）），
--     底部附家长可读的换算说明（取代 AI note 透传与内部术语默认值）。
-- 说明: V111 锚点基于 V110 应用后的 2.18 模板（换算卡默认注已被 V110 改为家长可读口径），执行顺序必须 V109 → V110 → V111。
-- 幂等: 精确 REPLACE + 存在性守卫。
-- 回滚: V111_rollback.sql（从 report_template_backup_v111 恢复模板全文/数据源配置）。

-- 0) 备份模板全文 + 数据源配置（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v111 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V111 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v111 (template_code, html_content, data_source_config, version)
SELECT template_code, html_content, data_source_config, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v111 b WHERE b.template_code = t_report_template.template_code);

-- 1) 省控线表：年份列按年合并（rowspan = 该年份行数）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#list lines as l><tr><td>${(l.year)!"暂无"}</td><#if hasType><td>${(l.typeName)!"暂无"}</td></#if><td class="nowrap"><#if l.batchName?? && l.batchName?contains("特殊类型")>特控线<#else>${(l.batchName)!"暂无"}</#if></td><td>${(l.score)!"暂无"}</td><td>${(l.rank)!"暂无"}</td></tr></#list>',
'<#assign yearSeen=[]>
<#list lines as l><#assign ys="${l.year}"><tr><#if !yearSeen?seq_contains(ys)><#assign yearRows=0><#list lines as l2><#if "${l2.year}" == ys><#assign yearRows=yearRows+1></#if></#list><td rowspan="${yearRows}">${(l.year)!"暂无"}</td><#assign yearSeen=yearSeen+[ys]></#if><#if hasType><td>${(l.typeName)!"暂无"}</td></#if><td class="nowrap"><#if l.batchName?? && l.batchName?contains("特殊类型")>特控线<#else>${(l.batchName)!"暂无"}</#if></td><td>${(l.score)!"暂无"}</td><td>${(l.rank)!"暂无"}</td></tr></#list>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<td class="nowrap"><#if l.batchName?? && l.batchName?contains("特殊类型")>特控线%';

-- 2) 换算卡：单行串联 → 结构化明细表 + 换算说明
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<p class="text-sm text-sub"><#assign exam0=""><#if scores?? && scores?is_sequence && (scores?size > 0)><#assign exam0=scores[0]></#if>总分 <#if scoreRank?? && scoreRank.score?? && scoreRank.score?has_content>${scoreRank.score}<#elseif exam0?is_hash && (exam0.totalScore)?? && exam0.totalScore?has_content>${exam0.totalScore}<#else>暂无</#if> → <#if scoreRank?? && scoreRank.rank?? && scoreRank.rank?has_content>位次 ${scoreRank.rank}<#elseif exam0?is_hash && (exam0.schoolRank)?? && exam0.schoolRank?has_content>校排名 ${exam0.schoolRank}<#else>位次 暂无</#if> → <#if scoreRank?? && scoreRank.provinceRankPercent?? && scoreRank.provinceRankPercent?has_content>省排名前 ${scoreRank.provinceRankPercent}<#else>省排名 暂无</#if><br>${(ai.reportData.conversion.note)!"先看校内排名，再折算全省占比；数据缺失时显示暂无"}</p>',
'<#assign exam0=""><#if scores?? && scores?is_sequence && (scores?size > 0)><#assign exam0=scores[0]></#if>
<table class="data-table conv-table"><tbody>
<tr><td>考试总分</td><td><#if scoreRank?? && scoreRank.score?? && scoreRank.score?has_content>${scoreRank.score}<#elseif exam0?is_hash && (exam0.totalScore)?? && exam0.totalScore?has_content>${exam0.totalScore}<#else>暂无</#if></td></tr>
<tr><td>校排名</td><td><#if scoreRank?? && scoreRank.rank?? && scoreRank.rank?has_content>${scoreRank.rank}<#elseif exam0?is_hash && (exam0.schoolRank)?? && exam0.schoolRank?has_content>${exam0.schoolRank}<#else>暂无（未填写）</#if></td></tr>
<tr><td>班排名</td><td><#if exam0?is_hash && (exam0.classRank)?? && exam0.classRank?has_content>${exam0.classRank}<#else>暂无（未填写）</#if></td></tr>
<tr><td>全省排名占比</td><td><#if scoreRank?? && scoreRank.provinceRankPercent?? && scoreRank.provinceRankPercent?has_content>前 ${scoreRank.provinceRankPercent}<#else>暂无（待校排名与全省数据换算）</#if></td></tr>
</tbody></table>
<p class="text-sm text-sub">换算说明：先由校排名得到校内百分位，再结合全省考生分布折算出全省排名占比。填写校排名后，该结果会自动更新。</p>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<#assign exam0=""><#if scores?? && scores?is_sequence%';

-- 3) CSS：换算明细表首列定宽不换行（锚：V107 增补的 .nowrap 规则）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.nowrap{white-space:nowrap}',
'.nowrap{white-space:nowrap}
.conv-table td:first-child{width:110px;white-space:nowrap;color:var(--text-sub)}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.nowrap{white-space:nowrap}%'
  AND html_content NOT LIKE '%.conv-table%';

-- 版本号 +1（V110 定版 2.18 → 2.19）
UPDATE t_report_template
SET version = '2.19'
WHERE template_code = 'shengxue_G1';
