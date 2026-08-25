-- V72: shengxue_G1 2.1 段位结构图恢复示例效果 — 段位条 + 雷达图（6科/9科两版，按数据科目数自动启用）
-- 背景: 示例 D1 报告 2.1 为「段位条 + SVG雷达图」；V57 降级为成绩表。用户要求恢复，并做两版：
--       按传给引擎的数据（科目数）灵活启用 —— 科目数 ≤6 用 6 科版雷达图，>6 用 9 科版雷达图，
--       另一版不展示（互斥）。
-- 实现: ① 归一化嵌套 scores[].scores[] → segList（subject/score/full/tier，只取有 tier 的科目用于雷达图）；
--       ② 段位条: 每科一行 T1-T7 七格高亮，科目数不限；
--       ③ 雷达图: radarCount = 有 tier 科目数；radarCount ≤6 → 6科版(6顶点) / >6 → 9科版(9顶点)；
--          9 科版为 FreeMarker 预计算坐标（中心130,130 R=80，40度 间隔，cos/sin 预置常量）。
--       ④ 降级: 无任何科目 -> "暂无科目成绩数据"；有科目无 tier -> "各科段位待 8084 分段后展示"。
-- 幂等: 精确 REPLACE 替换 2.1 整块（旧: V59 成绩表版 subHasTier）。
-- 回滚: V72_rollback.sql（从 report_template_backup_v72 恢复全文 + 版本号）。

-- 0) 备份当前模板全文（幂等，仅首执行时备份）
CREATE TABLE IF NOT EXISTS report_template_backup_v72 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V72 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v72 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v72 b WHERE b.template_code = t_report_template.template_code);

UPDATE t_report_template
SET version = '2.4'
WHERE template_code = 'shengxue_G1';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '<#if scores?? && scores?is_sequence && (scores?size > 0)>
<#assign subCnt=0><#assign subHasTier=false><#list scores as exam><#assign subCnt=subCnt + (exam.scores![])?size><#list exam.scores![] as it><#if it?? && it.tier?? && it.tier?has_content><#assign subHasTier=true></#if></#list></#list>
<#if subCnt gt 0>
<table class="data-table"><thead><tr><th>科目</th><th>得分</th><#if subHasTier><th>段位</th></#if></tr></thead><tbody>
<#list scores as exam><#list exam.scores![] as it><#if it?? && it.subjectName??><tr><td>${it.subjectName}</td><td>${it.score}</td><#if subHasTier><td><#if it.tier?? && it.tier?has_content><span class="tier tier-${it.tier?lower_case}">${it.tier}</span><#else>-</#if></td></#if></tr></#if></#list></#list>
</tbody></table>
<#else><div class="degraded">暂无科目成绩数据。</div></#if>
<#else><div class="degraded">暂无科目成绩数据。</div></#if>',
  '<#if scores?? && scores?is_sequence && (scores?size > 0)>
<#assign segList=[]><#list scores as exam><#list exam.scores![] as it><#if it?? && it.subjectName??><#assign segList=segList + [it]></#if></#list></#list>
<#if segList?size gt 0>
<#assign hasAnyTier=false><#list segList as s><#if s.tier?? && s.tier?has_content><#assign hasAnyTier=true></#if></#list>
<#if hasAnyTier>
<div class="seg-chart"><#list segList as s><#if s.tier?? && s.tier?has_content>
<#assign tn=s.tier?replace("T","")?number>
<div class="seg-row"><div class="seg-name">${s.subjectName}</div><div class="seg-score">${s.score}<#if s.full?? && s.full?has_content>/${s.full}</#if></div><div class="seg-track"><#list 1..7 as i><div class="seg-cell seg-c${i}<#if i==tn> on</#if>">T${i}</div></#list></div><div class="seg-tag seg-t${tn}">${s.tier}</div></div>
</#if></#list></div>
<#assign radarList=[]><#list segList as s><#if s.tier?? && s.tier?has_content><#assign radarList=radarList+[s]></#if></#list>
<#assign radarCount=radarList?size>
<#if radarCount gt 0>
<div class="chart-wrap"><svg viewBox="0 0 260 260" style="width:100%;max-width:320px;margin:0 auto;display:block">
<#if radarCount lte 6>
<#-- ================= 6科版雷达图（6 顶点，V51 坐标） ================= -->
<polygon points="130,50 199.28,90 199.28,170 130,210 60.72,170 60.72,90" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,61.43 188.5,95.71 188.5,164.29 130,198.57 71.5,164.29 71.5,95.71" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,72.86 177.71,101.43 177.71,158.57 130,187.14 82.29,158.57 82.29,101.43" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,84.29 166.93,107.14 166.93,152.86 130,175.71 93.07,152.86 93.07,107.14" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,95.71 156.14,112.86 156.14,147.14 130,164.29 103.86,147.14 103.86,112.86" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,107.14 145.36,118.57 145.36,141.43 130,152.86 114.64,141.43 114.64,118.57" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,118.57 134.57,121.21 134.57,138.79 130,141.43 125.43,138.79 125.43,121.21" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<line x1="130" y1="50" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="199.28" y1="90" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="199.28" y1="170" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="130" y1="210" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="60.72" y1="170" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="60.72" y1="90" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<#list 0..radarList?size-1 as i><#assign s=radarList[i]>
<#if i==0><text x="130" y="44" text-anchor="middle" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==1><text x="208" y="96" text-anchor="start" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==2><text x="208" y="178" text-anchor="start" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==3><text x="130" y="224" text-anchor="middle" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==4><text x="52" y="178" text-anchor="end" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==5><text x="52" y="96" text-anchor="end" font-size="11" fill="#64748B">${s.subjectName}</text>
</#if></#list>
<#assign cx=130 cy=130 R=80>
<#assign curPts=""><#assign targetPts="">
<#list 0..radarList?size-1 as i><#assign s=radarList[i]><#assign tn=s.tier?replace("T","")?number><#assign r=R*(8-tn)/7>
<#assign targetTn=((tn-1) gt 0)?then(tn-1,1)><#assign tr=R*(8-targetTn)/7>
<#if i==0><#assign curPts=curPts + "${cx},${cy-r} "><#assign targetPts=targetPts + "${cx},${cy-tr} ">
<#elseif i==1><#assign curPts=curPts + "${cx+r*0.866},${cy-r*0.5} "><#assign targetPts=targetPts + "${cx+tr*0.866},${cy-tr*0.5} ">
<#elseif i==2><#assign curPts=curPts + "${cx+r*0.866},${cy+r*0.5} "><#assign targetPts=targetPts + "${cx+tr*0.866},${cy+tr*0.5} ">
<#elseif i==3><#assign curPts=curPts + "${cx},${cy+r} "><#assign targetPts=targetPts + "${cx},${cy+tr} ">
<#elseif i==4><#assign curPts=curPts + "${cx-r*0.866},${cy+r*0.5} "><#assign targetPts=targetPts + "${cx-tr*0.866},${cy+tr*0.5} ">
<#elseif i==5><#assign curPts=curPts + "${cx-r*0.866},${cy-r*0.5} "><#assign targetPts=targetPts + "${cx-tr*0.866},${cy-tr*0.5} ">
</#if></#list>
<#else>
<#-- ================= 9科版雷达图（9 顶点，预计算坐标 R=80, 40度 间隔） ================= -->
<polygon points="130,50 181.44,68.72 208.8,116.08 199.28,170 157.36,205.2 102.64,205.2 60.72,170 51.2,116.08 78.56,68.72" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,61.43 174.09,77.49 197.54,117.93 189.37,164.29 153.45,194.44 106.55,194.44 70.63,164.29 62.46,117.93 85.91,77.49" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,72.86 166.75,86.25 186.27,119.79 179.47,158.57 149.55,183.69 110.45,183.69 80.53,158.57 73.73,119.79 93.25,86.25" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,84.29 159.4,95.02 175.01,121.64 169.58,152.86 145.64,172.94 114.36,172.94 90.42,152.86 84.99,121.64 100.6,95.02" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,95.71 152.05,103.78 163.75,123.49 159.68,147.14 141.73,162.19 118.27,162.19 100.32,147.14 96.25,123.49 107.95,103.78" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,107.14 144.7,112.55 152.49,125.35 149.79,141.43 137.82,151.44 122.18,151.44 110.21,141.43 107.51,125.35 115.3,112.55" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<polygon points="130,118.57 137.36,121.31 141.22,127.2 139.89,135.71 133.91,140.69 126.09,140.69 120.11,135.71 118.78,127.2 122.64,121.31" fill="none" stroke="#E2E8F0" stroke-width="1"/>
<line x1="130" y1="50" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="181.44" y1="68.72" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="208.8" y1="116.08" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="199.28" y1="170" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="157.36" y1="205.2" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="102.64" y1="205.2" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="60.72" y1="170" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="51.2" y1="116.08" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<line x1="78.56" y1="68.72" x2="130" y2="130" stroke="#E2E8F0" stroke-width="1"/>
<#list 0..radarList?size-1 as i><#assign s=radarList[i]>
<#if i==0><text x="130" y="44" text-anchor="middle" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==1><text x="190" y="68" text-anchor="start" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==2><text x="214" y="112" text-anchor="start" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==3><text x="206" y="178" text-anchor="start" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==4><text x="162" y="212" text-anchor="middle" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==5><text x="98" y="212" text-anchor="middle" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==6><text x="54" y="178" text-anchor="end" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==7><text x="46" y="112" text-anchor="end" font-size="11" fill="#64748B">${s.subjectName}</text>
<#elseif i==8><text x="70" y="68" text-anchor="end" font-size="11" fill="#64748B">${s.subjectName}</text>
</#if></#list>
<#assign cx=130 cy=130 R=80>
<#assign curPts=""><#assign targetPts="">
<#list 0..radarList?size-1 as i><#assign s=radarList[i]><#assign tn=s.tier?replace("T","")?number><#assign r=R*(8-tn)/7>
<#assign targetTn=((tn-1) gt 0)?then(tn-1,1)><#assign tr=R*(8-targetTn)/7>
<#if i==0><#assign curPts=curPts + "${cx},${cy-r} "><#assign targetPts=targetPts + "${cx},${cy-tr} ">
<#elseif i==1><#assign curPts=curPts + "${cx+r*0.6428},${cy-r*0.766} "><#assign targetPts=targetPts + "${cx+tr*0.6428},${cy-tr*0.766} ">
<#elseif i==2><#assign curPts=curPts + "${cx+r*0.9848},${cy-r*0.1736} "><#assign targetPts=targetPts + "${cx+tr*0.9848},${cy-tr*0.1736} ">
<#elseif i==3><#assign curPts=curPts + "${cx+r*0.866},${cy+r*0.5} "><#assign targetPts=targetPts + "${cx+tr*0.866},${cy+tr*0.5} ">
<#elseif i==4><#assign curPts=curPts + "${cx+r*0.342},${cy+r*0.9397} "><#assign targetPts=targetPts + "${cx+tr*0.342},${cy+tr*0.9397} ">
<#elseif i==5><#assign curPts=curPts + "${cx-r*0.342},${cy+r*0.9397} "><#assign targetPts=targetPts + "${cx-tr*0.342},${cy+tr*0.9397} ">
<#elseif i==6><#assign curPts=curPts + "${cx-r*0.866},${cy+r*0.5} "><#assign targetPts=targetPts + "${cx-tr*0.866},${cy+tr*0.5} ">
<#elseif i==7><#assign curPts=curPts + "${cx-r*0.9848},${cy-r*0.1736} "><#assign targetPts=targetPts + "${cx-tr*0.9848},${cy-tr*0.1736} ">
<#elseif i==8><#assign curPts=curPts + "${cx-r*0.6428},${cy-r*0.766} "><#assign targetPts=targetPts + "${cx-tr*0.6428},${cy-tr*0.766} ">
</#if></#list>
</#if>
<polygon points="${curPts}" fill="rgba(37, 99, 235, 0.15)" stroke="#2563EB" stroke-width="2"/>
<polygon points="${targetPts}" fill="none" stroke="#C9D2DE" stroke-width="2" stroke-dasharray="4,3"/>
<#list 0..radarList?size-1 as i><#assign s=radarList[i]><#if (radarCount lte 6)><#assign tn=s.tier?replace("T","")?number><#assign r=R*(8-tn)/7>
<#if i==0><circle cx="${cx}" cy="${cy-r}" r="4" fill="#2563EB"/>
<#elseif i==1><circle cx="${cx+r*0.866}" cy="${cy-r*0.5}" r="4" fill="#2563EB"/>
<#elseif i==2><circle cx="${cx+r*0.866}" cy="${cy+r*0.5}" r="4" fill="#2563EB"/>
<#elseif i==3><circle cx="${cx}" cy="${cy+r}" r="4" fill="#2563EB"/>
<#elseif i==4><circle cx="${cx-r*0.866}" cy="${cy+r*0.5}" r="4" fill="#2563EB"/>
<#elseif i==5><circle cx="${cx-r*0.866}" cy="${cy-r*0.5}" r="4" fill="#2563EB"/>
</#if>
<#else><#assign tn=s.tier?replace("T","")?number><#assign r=R*(8-tn)/7>
<#if i==0><circle cx="${cx}" cy="${cy-r}" r="4" fill="#2563EB"/>
<#elseif i==1><circle cx="${cx+r*0.6428}" cy="${cy-r*0.766}" r="4" fill="#2563EB"/>
<#elseif i==2><circle cx="${cx+r*0.9848}" cy="${cy-r*0.1736}" r="4" fill="#2563EB"/>
<#elseif i==3><circle cx="${cx+r*0.866}" cy="${cy+r*0.5}" r="4" fill="#2563EB"/>
<#elseif i==4><circle cx="${cx+r*0.342}" cy="${cy+r*0.9397}" r="4" fill="#2563EB"/>
<#elseif i==5><circle cx="${cx-r*0.342}" cy="${cy+r*0.9397}" r="4" fill="#2563EB"/>
<#elseif i==6><circle cx="${cx-r*0.866}" cy="${cy+r*0.5}" r="4" fill="#2563EB"/>
<#elseif i==7><circle cx="${cx-r*0.9848}" cy="${cy-r*0.1736}" r="4" fill="#2563EB"/>
<#elseif i==8><circle cx="${cx-r*0.6428}" cy="${cy-r*0.766}" r="4" fill="#2563EB"/>
</#if>
</#if></#list>
</svg>
<div class="chart-cap"><span><i style="background:var(--primary)"></i>当前段位</span><span><i style="background:#C9D2DE"></i>冲 L2 目标段位</span></div></div>
</#if>
<#else><div class="degraded">各科段位待 8084 分段后展示。</div></#if>
<#else><div class="degraded">暂无科目成绩数据。</div></#if>
<#else><div class="degraded">暂无科目成绩数据。</div></#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%subHasTier%';