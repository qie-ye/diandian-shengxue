-- V107: shengxue_G1 三卡打磨 —— 省控线卡口径收窄 / 提分卡文案与分段 / 规则卡 details 化免 JS 展开
-- 依据: 用户验收反馈（2026-08-29，报告 1167）三处问题：
--  ① 省控线卡「这条赛道是什么格局」：
--     a. 副标题改为数据来源说明（点点升学资料库，说明数据真实性），去掉「缺失时智能体生成参考线」营销腔前置；
--     b. 专科线（专科批）暂不展示（核心过滤条件去掉专科批，副标题不再提专科线）；
--     c. 批次展示值「特殊类型招生控制线」改「特控线」（与卡片副标题口径一致，表格不再拥挤）；
--     d. 批次列表头/单元格加 nowrap（改短后批次列不换行，视觉更宽松）。
--  ② 提分卡「提分从哪来」：
--     a. 标题补问号 → 「提分从哪里来？」；
--     b. 副标题去掉「（未分科 9 科 / 分科 6 科）」括号说明；
--     c. 底部取舍备注由全部科目 note 连缀成一大段 → 按科目分段（<p><strong>科目</strong>：note</p>）。
--  ③ 规则卡「新高考怎么考、怎么招？」点击展开无效：
--     根因：管理端「报告预览」用 srcdoc iframe sandbox="allow-same-origin"（无 allow-scripts）加载报告，
--     iframe 内一切 JS 被禁 → D1COLLAPSE 点击监听未绑定。修复：折叠组件改原生 <details>/<summary>，
--     展开/收起零 JS 可用（任何嵌入环境、无脚本环境均有效）；D1COLLAPSE JS 降级为「点击展开/收起」提示文案切换。
-- 配套（同版本发布）: ReportPrintCssInjector / ChromiumPrintCssInjector 增补 details 打印兜底
-- （chromium 打印对未 [open] details 用 UA content-visibility:hidden 藏内容，需作者样式强制展开）。
-- 幂等: 精确 REPLACE + 存在性守卫（锚点均唯一命中 2.15 模板；REPLACE 自身幂等）。
-- 回滚: V107_rollback.sql（从 report_template_backup_v107 恢复模板全文/数据源配置）。

-- 0) 备份模板全文 + 数据源配置（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v107 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V107 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v107 (template_code, html_content, data_source_config, version)
SELECT template_code, html_content, data_source_config, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v107 b WHERE b.template_code = t_report_template.template_code);

-- ============ ① 省控线卡（2.2） ============

-- 1a) 副标题 → 数据来源说明（专科线不展示，口径同步收窄为本科线/特控线）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'本省近三年省控线（本科线/专科线/特控线，真实数据，缺失时智能体生成参考线）',
'数据来源：点点升学资料库（本科线/特控线为各省考试院公开真实数据，缺失时智能体生成参考线）')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%本省近三年省控线（本科线/专科线/特控线%';

-- 1b) 过滤条件去掉专科批（专科线暂不展示）+ 注释同步
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#-- 最新三年 × 本科线/专科线/特控线（引擎双源拼接已过滤；score_rank 兜底数据未经引擎过滤，此处兜底过滤） -->
<#assign coreLines=[]>
<#assign maxYear=0>
<#list ctrlLines as l>
<#if (l.batchName)?? && (l.batchName == "本科批" || l.batchName == "专科批" || l.batchName?contains("特殊类型")) && (l.year)??>',
'<#-- 最新三年 × 本科线/特控线（专科线暂不展示；引擎双源拼接已过滤；score_rank 兜底数据未经引擎过滤，此处兜底过滤） -->
<#assign coreLines=[]>
<#assign maxYear=0>
<#list ctrlLines as l>
<#if (l.batchName)?? && (l.batchName == "本科批" || l.batchName?contains("特殊类型")) && (l.year)??>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%l.batchName == "专科批"%';

-- 1c+1d) 表头批次列加 nowrap；批次值「特殊类型招生控制线」展示为「特控线」+ 单元格 nowrap
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<table class="data-table"><thead><tr><th>年份</th><#if hasType><th>科类</th></#if><th>批次</th><th>分数线</th><th>对应位次</th></tr></thead><tbody>
<#list lines as l><tr><td>${(l.year)!"暂无"}</td><#if hasType><td>${(l.typeName)!"暂无"}</td></#if><td>${(l.batchName)!"暂无"}</td><td>${(l.score)!"暂无"}</td><td>${(l.rank)!"暂无"}</td></tr></#list>',
'<table class="data-table"><thead><tr><th>年份</th><#if hasType><th>科类</th></#if><th class="nowrap">批次</th><th>分数线</th><th>对应位次</th></tr></thead><tbody>
<#list lines as l><tr><td>${(l.year)!"暂无"}</td><#if hasType><td>${(l.typeName)!"暂无"}</td></#if><td class="nowrap"><#if l.batchName?? && l.batchName?contains("特殊类型")>特控线<#else>${(l.batchName)!"暂无"}</#if></td><td>${(l.score)!"暂无"}</td><td>${(l.rank)!"暂无"}</td></tr></#list>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<th>批次</th><th>分数线</th>%';

-- ============ ② 提分卡（3.4） ============

-- 2a) 标题补问号
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="card-title">提分从哪来</div>',
'<div class="card-title">提分从哪里来？</div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%>提分从哪来<%';

-- 2b) 副标题去括号说明
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'按各科提分空间排序，弱科优先 · 全科展示（未分科 9 科 / 分科 6 科）',
'按各科提分空间排序，弱科优先 · 全科展示')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%（未分科 9 科 / 分科 6 科）%';

-- 2c) 底部取舍备注按科目分段
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="mt-16 text-sm text-sub gain-note"><#list ai.reportData.priority as pr><#if pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div></div>',
'<div class="mt-16 text-sm text-sub gain-note"><#list ai.reportData.priority as pr><#if pr.note?? && pr.note?has_content><p class="gain-note-item"><strong>${pr.subject}</strong>：${pr.note}</p></#if></#list></div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%gain-note"><#list ai.reportData.priority as pr%';

-- ============ ③ 规则卡（2.5） details 化 ============

-- 3a) 折叠结构 div → 原生 details/summary（header 开标签 + body 开标签）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="collapse"><div class="collapse-header"><span>${(student.enrollArea)!"本省"}考生模式与投档规则<#if gkMode?has_content>：<span class="rule-badge">${gkMode}</span></#if></span><span class="collapse-hint">点击展开</span><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body">',
'<details class="collapse"><summary class="collapse-header"><span>${(student.enrollArea)!"本省"}考生模式与投档规则<#if gkMode?has_content>：<span class="rule-badge">${gkMode}</span></#if></span><span class="collapse-hint">点击展开</span><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></summary>
<div class="collapse-body">')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<div class="collapse"><div class="collapse-header"><span>${(student.enrollArea)%';

-- 3b) 闭标签 details 化
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="rule-footnote">以省考试院最新公布的填报规则为准</div>
</div></div></div>',
'<div class="rule-footnote">以省考试院最新公布的填报规则为准</div>
</div></details></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%</div></div></div>%'
  AND html_content LIKE '%<details class="collapse">%';

-- 3c) CSS：body 不再用 max-height 隐藏（details 原生控制显隐）+ summary 去默认三角
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.collapse-body{max-height:0;overflow:hidden;transition:max-height .35s ease;background:var(--surface)}',
'.collapse-body{background:var(--surface)}
summary.collapse-header{list-style:none}
summary.collapse-header::-webkit-details-marker{display:none}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.collapse-body{max-height:0;overflow:hidden%';

-- 3d) CSS：open 态 padding / 箭头旋转选择器兼容 details[open]
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.collapse.open .collapse-body{max-height:1200px;padding:0 16px 16px}',
'.collapse[open] .collapse-body,.collapse.open .collapse-body{padding:0 16px 16px}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.collapse.open .collapse-body{max-height:1200px%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.collapse.open .collapse-header svg{transform:rotate(180deg)}',
'.collapse[open] .collapse-header svg,.collapse.open .collapse-header svg{transform:rotate(180deg)}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.collapse.open .collapse-header svg%';

-- 3e) D1COLLAPSE JS 降级为提示文案切换（details 原生 toggle 负责展开收起）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<script>/*D1COLLAPSE*/document.querySelectorAll(".collapse .collapse-header").forEach(function(h){h.addEventListener("click",function(){h.closest(".collapse").classList.toggle("open");});});</script>',
'<script>/*D1COLLAPSE*/document.querySelectorAll("details.collapse").forEach(function(d){var h=d.querySelector(".collapse-hint");if(h){d.addEventListener("toggle",function(){h.textContent=d.open?"点击收起":"点击展开";});}});</script>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%/*D1COLLAPSE*/document.querySelectorAll(".collapse .collapse-header")%';

-- ============ ④ 兴趣密码卡（2.6）固定展示三个类型 ============

-- 4a) 老逻辑只解析前两个字符（主导型/次导型），且不支持 "R / A / C" 带分隔码格式
--     （真库 interest.hollandCode="R / A / C"，substring(1,2) 取到空格 → 只显示 1 条）。
--     改为正则提取全部 RIASEC 字母、固定展示三个（主导型/次导型/第三型）；未传/无有效字母显示暂无。
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#if hCode?has_content>
<#assign mainCode=hCode?substring(0,1)>
<#assign subCode=(hCode?length gt 1)?then(hCode?substring(1,2),"")>
<div class="card"><div class="card-header"><div><div class="card-title">孩子的兴趣密码是什么？</div><div class="card-sub">霍兰德六型测评结果（代码 ${hCode}）</div></div><span class="tag tag-info">已解锁</span></div>
<div class="insight-list">
<#if riasecMap[mainCode]??>
<#assign mainParts=riasecMap[mainCode]?split("|")>
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg></div><div class="insight-body"><div class="insight-label">主导型</div><div class="insight-value">${mainParts[0]}（${mainCode}）</div><div class="insight-note">${mainParts[1]}</div></div></div>
</#if>
<#if subCode?has_content && riasecMap[subCode]??>
<#assign subParts=riasecMap[subCode]?split("|")>
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg></div><div class="insight-body"><div class="insight-label">次导型</div><div class="insight-value">${subParts[0]}（${subCode}）</div><div class="insight-note">${subParts[1]}</div></div></div>
</#if>
</div></div>
<#else>
<div class="card"><div class="card-header"><div><div class="card-title">孩子的兴趣密码是什么？</div><div class="card-sub">霍兰德六型测评结果</div></div><span class="tag tag-info">已解锁</span></div>
<div class="degraded">暂无兴趣测评数据。</div></div>
</#if>',
'<#-- 固定展示三个类型（兼容 "RIA" 与 "R / A / C" 两种码格式），未传/无有效字母显示暂无 -->
<#assign codes=[]>
<#if hCode?has_content><#assign hMatches=hCode?matches("[RIASEC]")><#list hMatches as m><#if codes?size < 3><#assign codes=codes+[m]></#if></#list></#if>
<#if codes?size gt 0>
<div class="card"><div class="card-header"><div><div class="card-title">孩子的兴趣密码是什么？</div><div class="card-sub">霍兰德六型测评结果（代码 ${hCode}）</div></div><span class="tag tag-info">已解锁</span></div>
<div class="insight-list">
<#list codes as c>
<#assign cParts=riasecMap[c]?split("|")>
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg></div><div class="insight-body"><div class="insight-label"><#if c?index == 0>主导型<#elseif c?index == 1>次导型<#else>第三型</#if></div><div class="insight-value">${cParts[0]}（${c}）</div><div class="insight-note">${cParts[1]}</div></div></div>
</#list>
</div></div>
<#else>
<div class="card"><div class="card-header"><div><div class="card-title">孩子的兴趣密码是什么？</div><div class="card-sub">霍兰德六型测评结果</div></div><span class="tag tag-info">已解锁</span></div>
<div class="degraded">暂无兴趣测评数据。</div></div>
</#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<#assign mainCode=hCode?substring(0,1)>%';

-- ============ ⑤ 换算卡（2.4）数据拼装：8084 score_rank 优先 + 前端 scores 兜底 ============
-- 现状: 卡片只读 8084 score_rank（score/rank/provinceRankPercent），而 G1 高一学生 gk_user_info
--       的 score/regional_rank 基本不填（手填字段，升学评估表单不采集）→ 卡片恒为「总分 暂无 → 位次 暂无 → 省排名 暂无」。
--       前端成绩数据里考试级 totalScore/schoolRank/classRank 结构齐备（totalScore 恒有，schoolRank 部分学生有）。
--       改为逐字段拼装：总分 = 8084 score → 前端 scores[0].totalScore → 暂无；
--                       位次 = 8084 rank → 前端 scores[0].schoolRank（标注「校排名」口径）→ 暂无；
--                       省排名前 X% = 8084 provinceRankPercent（一分一段表反推，前端无此数据）→ 暂无。
--       不虚构不估算：前端没有的仍然显示暂无，只是把已有数据先展示出来。

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<p class="text-sm text-sub"><#if scoreRank?? && scoreRank.score?? && scoreRank.score?has_content>总分 ${scoreRank.score}<#else>总分 暂无</#if> → <#if scoreRank?? && scoreRank.rank?? && scoreRank.rank?has_content>位次 ${scoreRank.rank}<#else>位次 暂无</#if> → <#if scoreRank?? && scoreRank.provinceRankPercent?? && scoreRank.provinceRankPercent?has_content>省排名前 ${scoreRank.provinceRankPercent}<#else>省排名 暂无</#if><br>${(ai.reportData.conversion.note)!"校排 → 校内百分位 → 省排占比换算（数据服务优先，缺数据显示暂无）"}</p>',
'<p class="text-sm text-sub"><#assign exam0=""><#if scores?? && scores?is_sequence && (scores?size > 0)><#assign exam0=scores[0]></#if>总分 <#if scoreRank?? && scoreRank.score?? && scoreRank.score?has_content>${scoreRank.score}<#elseif exam0?is_hash && (exam0.totalScore)?? && exam0.totalScore?has_content>${exam0.totalScore}<#else>暂无</#if> → <#if scoreRank?? && scoreRank.rank?? && scoreRank.rank?has_content>位次 ${scoreRank.rank}<#elseif exam0?is_hash && (exam0.schoolRank)?? && exam0.schoolRank?has_content>校排名 ${exam0.schoolRank}<#else>位次 暂无</#if> → <#if scoreRank?? && scoreRank.provinceRankPercent?? && scoreRank.provinceRankPercent?has_content>省排名前 ${scoreRank.provinceRankPercent}<#else>省排名 暂无</#if><br>${(ai.reportData.conversion.note)!"校排 → 校内百分位 → 省排占比换算（数据服务优先，缺数据显示暂无）"}</p>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<#if scoreRank?? && scoreRank.score?? && scoreRank.score?has_content>总分 ${scoreRank.score}%';

-- ============ CSS 增补（批次列 nowrap + 提分备注分段样式） ============

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.rule-footnote{margin-top:8px;font-size:12px;color:var(--text-sub)}',
'.rule-footnote{margin-top:8px;font-size:12px;color:var(--text-sub)}
.nowrap{white-space:nowrap}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.rule-footnote{margin-top:8px%'
  AND html_content NOT LIKE '%.nowrap{white-space:nowrap}%';

UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.gain-note{border-top:1px dashed #E5E9F0;padding-top:10px}',
'.gain-note{border-top:1px dashed #E5E9F0;padding-top:10px}
.gain-note p{margin:0 0 8px;line-height:1.7}
.gain-note p:last-child{margin:0}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.gain-note{border-top:1px dashed #E5E9F0;padding-top:10px}%'
  AND html_content NOT LIKE '%.gain-note p{margin:0 0 8px%';

-- 版本号 +1（V106 定版 2.15 → 2.16）
UPDATE t_report_template
SET version = '2.16'
WHERE template_code = 'shengxue_G1';
