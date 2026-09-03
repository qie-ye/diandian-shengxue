-- V134: shengxue_G1 2.4 换算卡改造为 d1-report 目标样式（「这个结论靠谱吗？」模块视觉升级）
-- 依据: 用户拍板 —— 参照 d1-report 前端原型（index.html/styles.css/app.js/mock.js），
--       将当前「明细表 + 换算说明 + 要点框」改造为目标样式：
--       ① 主标题：本卡内 card-title 字号放大（conv-card 作用域，不覆盖全局 .card-title）；
--       ② 换算链路三步：蓝色圆形徽章数字 + 步骤间灰色竖线，每步「输入 → 箭头 → 输出」左右布局，输出蓝色高亮；
--       ③ 数据来源：绿色对勾圆形图标 + 卡片式列表（标题含灰色类型标签 + 描述），新增 .conv-section-title 小节标题；
--       ④ 底部要点框：沿用 .so-what（蓝左边条 + 浅蓝底），新增 .conv-point::before 渲染「要点」标签（仅本卡，不动 2.1 结构形态卡）。
-- 数据口径不变（硬数据优先 → AI 兜底，V87/V107/V110/V111/V128 既定逻辑）：
--   - 总分/校排名：scoreRank（8084 数据服务）优先，缺失回退 scores[0]（exam0.totalScore/schoolRank），与 V111 完全一致；
--   - convPct（要点百分比）：优先 ai.reportData.conversion.output，缺失回退 scoreRank.provinceRankPercent（补「前 」前缀）——与 V128 完全一致；
--   - 要点文案动态化：真实学生名 ${student.name}（缺失兜底「该生」）+ 真实换算百分比 convPct（缺失兜底「暂无」），
--     不硬编码原型示例值（小舟 / 12.96%）；
--   - 数据来源卡第一项描述按数据命中状态切换（位次库已同步 / 校史模型估算），保持「AI 不产数」口径可见。
-- 实现说明（重要）:
--   1) 换行风格：线上模板该卡片区域的明细表 6 行由 V111（CRLF 文件）注入，行间为 CRLF；本迁移 2c 步整块替换
--      该表（含 </tbody></table>，避免逐行删除误伤模板内其他 data-table 的 </tbody></table>），旧锚点按 CRLF 字节写入；
--   2) 其余锚点均为单行文本（行内不含换行），对行尾 CRLF/LF 差异免疫；被替换行删除后残留空行属正常空白（HTML/FreeMarker 均忽略）。
-- 作用范围: 仅 shengxue_G1（2.4 换算过程卡 + 模板 style 新增 conv-* 样式）。
-- 幂等: 每步精确 REPLACE + 存在性守卫（已应用后再次执行 0 匹配空转）。
-- 回滚: V134_rollback.sql（从 report_template_backup_v134 恢复模板全文 + 版本号）。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v134 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V134 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v134 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v134 b WHERE b.template_code = t_report_template.template_code);

-- 1) CSS：新增换算链路/数据来源/要点标签样式（锚：V111 追加的 .conv-table 首列规则；仅追加，不覆盖全局变量）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.conv-table td:first-child{width:110px;white-space:nowrap;color:var(--text-sub)}',
'.conv-table td:first-child{width:110px;white-space:nowrap;color:var(--text-sub)}
.conv-section-title{font-size:13px;font-weight:700;color:var(--text);margin:16px 0 8px;padding-left:8px;border-left:3px solid var(--info)}
.conv-flow{display:flex;flex-direction:column;gap:0}
.conv-step{display:flex;gap:12px;position:relative;padding-bottom:16px}
.conv-step::before{content:"";position:absolute;left:15px;top:32px;bottom:-4px;width:2px;background:var(--border)}
.conv-step.last::before{display:none}
.conv-step.last{padding-bottom:0}
.conv-step-num{flex:0 0 32px;width:32px;height:32px;border-radius:50%;background:var(--info);color:#fff;display:grid;place-items:center;font-size:14px;font-weight:800;z-index:1}
.conv-step-body{flex:1;padding-top:2px}
.conv-step-title{font-size:14px;font-weight:700;color:var(--text);margin-bottom:4px}
.conv-step-io{display:flex;align-items:center;gap:6px;flex-wrap:wrap;font-size:12px}
.conv-step-input{color:var(--text-sub)}
.conv-step-arrow{color:var(--text-muted);font-weight:700}
.conv-step-output{color:var(--info);font-weight:700}
.conv-step-method{font-size:11px;color:var(--text-muted);margin-top:2px}
.conv-source-list{display:flex;flex-direction:column;gap:8px}
.conv-source-item{display:flex;gap:10px;align-items:flex-start;padding:10px;background:#F8FAFC;border:1px solid var(--border);border-radius:var(--radius-sm)}
.conv-source-icon{flex:0 0 20px;width:20px;height:20px;border-radius:50%;background:var(--success-bg);color:var(--success);display:grid;place-items:center}
.conv-source-icon svg{width:12px;height:12px}
.conv-source-body{flex:1}
.conv-source-name{font-size:13px;font-weight:700;color:var(--text)}
.conv-source-type{font-size:10px;font-weight:600;color:var(--text-sub);background:#F1F5F9;padding:1px 6px;border-radius:999px;margin-left:6px}
.conv-source-desc{margin-top:2px}
.conv-card .card-title{font-size:18px;line-height:1.4}
.conv-point::before{content:"要点";display:block;font-size:11px;font-weight:800;color:var(--info);margin-bottom:2px;letter-spacing:.1em}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.conv-table td:first-child%'
  AND html_content NOT LIKE '%.conv-flow%';

-- 2a) 卡片开标签：加 conv-card 作用域类（本卡标题放大用）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="card"><div class="card-header"><div><div class="card-title">这个结论靠谱吗？</div><div class="card-sub">校排 → 省排占比换算全过程</div></div></div>',
'<div class="card conv-card"><div class="card-header"><div><div class="card-title">这个结论靠谱吗？</div><div class="card-sub">校排 → 省排占比换算全过程</div></div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%这个结论靠谱吗？%'
  AND html_content NOT LIKE '%conv-card%';

-- 2b) 数据映射：exam0 后追加 cScore（总分）/ cRank（校排名）映射变量（硬数据优先 → scores[0] 兜底 → 暂无）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#assign exam0=""><#if scores?? && scores?is_sequence && (scores?size > 0)><#assign exam0=scores[0]></#if>',
'<#assign exam0=""><#if scores?? && scores?is_sequence && (scores?size > 0)><#assign exam0=scores[0]></#if>
<#assign cScore="暂无"><#assign cRank="暂无">
<#if scoreRank?? && scoreRank.score?? && scoreRank.score?has_content><#assign cScore=scoreRank.score><#elseif exam0?is_hash && (exam0.totalScore)?? && exam0.totalScore?has_content><#assign cScore=exam0.totalScore></#if>
<#if scoreRank?? && scoreRank.rank?? && scoreRank.rank?has_content><#assign cRank=scoreRank.rank><#elseif exam0?is_hash && (exam0.schoolRank)?? && exam0.schoolRank?has_content><#assign cRank=exam0.schoolRank></#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<#assign exam0=""><#if scores?? && scores?is_sequence%'
  AND html_content NOT LIKE '%cScore%';

-- 2c) 换算链路（三步） + 数据来源（卡片式列表）：整块替换明细表（含 </tbody></table>，避免误伤其他表）
--     注意：旧锚点行间换行为 CRLF（V111 注入），此处保留 CRLF 字节；如需核对可见 V111 原文件。
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<table class="data-table conv-table"><tbody>
<tr><td>考试总分</td><td><#if scoreRank?? && scoreRank.score?? && scoreRank.score?has_content>${scoreRank.score}<#elseif exam0?is_hash && (exam0.totalScore)?? && exam0.totalScore?has_content>${exam0.totalScore}<#else>暂无</#if></td></tr>
<tr><td>校排名</td><td><#if scoreRank?? && scoreRank.rank?? && scoreRank.rank?has_content>${scoreRank.rank}<#elseif exam0?is_hash && (exam0.schoolRank)?? && exam0.schoolRank?has_content>${exam0.schoolRank}<#else>暂无（未填写）</#if></td></tr>
<tr><td>班排名</td><td><#if exam0?is_hash && (exam0.classRank)?? && exam0.classRank?has_content>${exam0.classRank}<#else>暂无（未填写）</#if></td></tr>
<tr><td>全省排名占比</td><td><#if scoreRank?? && scoreRank.provinceRankPercent?? && scoreRank.provinceRankPercent?has_content>前 ${scoreRank.provinceRankPercent}<#else>暂无（待校排名与全省数据换算）</#if></td></tr>
</tbody></table>',
'<div class="conv-flow">
<div class="conv-step">
<div class="conv-step-num">1</div>
<div class="conv-step-body">
<div class="conv-step-title">位次查询</div>
<div class="conv-step-io"><span class="conv-step-input">成绩 ${cScore} 分，校排名 ${cRank}</span><span class="conv-step-arrow">→</span><span class="conv-step-output">全省位次（一分一段表反查）</span></div>
<div class="conv-step-method">按省份 + 年份 + 选科类别，凭成绩在当年一分一段表中定位全省对应位次</div>
</div>
</div>
<div class="conv-step">
<div class="conv-step-num">2</div>
<div class="conv-step-body">
<div class="conv-step-title">确定全省考生总数</div>
<div class="conv-step-io"><span class="conv-step-input">同年同省同选科一分一段表</span><span class="conv-step-arrow">→</span><span class="conv-step-output">全省考生总数（最低分对应位次）</span></div>
<div class="conv-step-method">取该省 + 年份 + 选科类别最低分对应位次作为分母；当年未出分则回退近 3 年</div>
</div>
</div>
<div class="conv-step last">
<div class="conv-step-num">3</div>
<div class="conv-step-body">
<div class="conv-step-title">计算排名百分比</div>
<div class="conv-step-io"><span class="conv-step-input">考生位次 ÷ 全省考生总数</span><span class="conv-step-arrow">→</span><span class="conv-step-output">全省排名百分比（保留 2 位小数）</span></div>
<div class="conv-step-method">位次 ÷ 总数 × 100，数值越小越靠前</div>
</div>
</div>
</div>
<div class="conv-section-title">数据来源</div>
<div class="conv-source-list">
<div class="conv-source-item">
<div class="conv-source-icon"><svg xmlns="http://www.w3.org/2000/svg" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"/><polyline points="22 4 12 14.01 9 11.01"/></svg></div>
<div class="conv-source-body">
<div class="conv-source-name">一分一段表<span class="conv-source-type">位次库</span></div>
<div class="conv-source-desc text-xs text-sub"><#if scoreRank?? && scoreRank.provinceRankPercent?? && scoreRank.provinceRankPercent?has_content>已同步位次库数据，按省份 + 年份 + 选科类别反查位次<#else>未命中位次库时，按校内排名与历史去向模型换算（近似）</#if></div>
</div>
</div>
<div class="conv-source-item">
<div class="conv-source-icon"><svg xmlns="http://www.w3.org/2000/svg" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"/><polyline points="22 4 12 14.01 9 11.01"/></svg></div>
<div class="conv-source-body">
<div class="conv-source-name">省份控制线<span class="conv-source-type">批次线口径</span></div>
<div class="conv-source-desc text-xs text-sub">特控线 / 本科线等批次线数据，口径与位次回退年份一致</div>
</div>
</div>
<div class="conv-source-item">
<div class="conv-source-icon"><svg xmlns="http://www.w3.org/2000/svg" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"/><polyline points="22 4 12 14.01 9 11.01"/></svg></div>
<div class="conv-source-body">
<div class="conv-source-name">${(student.enrollArea)!"本省"}教育考试院<span class="conv-source-type">官方数据源</span></div>
<div class="conv-source-desc text-xs text-sub">一分一段表及分数线原始发布渠道</div>
</div>
</div>
</div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<table class="data-table conv-table"><tbody>%'
  AND html_content NOT LIKE '%.conv-flow%';

-- 2d) 移除换算说明段（单行锚点；目标样式由要点框替代说明文字）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<p class="text-sm text-sub">换算说明：先由校排名得到校内百分位，再结合全省考生分布折算出全省排名占比。填写校排名后，该结果会自动更新。</p>',
'')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%换算说明：先由校排名得到校内百分位%';

-- 2e) 要点框：加 conv-point 类（渲染「要点」标签），文案与数据口径保持 V128 原样（动态学生名 + 真实百分比）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="so-what">三步换算，结论不是拍脑袋来的。基于一分一段表精确计算，${(student.name)!"该生"}排在全省${(subjectType)!"本省"}<#if convPct?has_content>${convPct}<#else>暂无</#if>——当年数据已同步，无需回退近似。</div></div>',
'<div class="so-what conv-point">三步换算，结论不是拍脑袋来的。基于一分一段表精确计算，${(student.name)!"该生"}排在全省${(subjectType)!"本省"}<#if convPct?has_content>${convPct}<#else>暂无</#if>——当年数据已同步，无需回退近似。</div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%三步换算，结论不是拍脑袋来的%'
  AND html_content NOT LIKE '%conv-point%';

-- 3) 版本号 +1（2.28 → 2.29）
UPDATE t_report_template
SET version = '2.29'
WHERE template_code = 'shengxue_G1';