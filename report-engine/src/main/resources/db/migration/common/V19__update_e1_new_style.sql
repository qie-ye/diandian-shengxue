-- V19: 志愿分析报告 E1  v1.0 — 基础版（11编号区块, 深蓝报告头, 内联SVG折线图, 评分卡）
-- 数据键: student/ai/recommendation/recommendMajors/majorHistory/strategyGuide
-- v1.0 特性: 卡片8/9依赖数据服务 industries/jobs 字段（缺失时整节跳过），无 AI 兜底

UPDATE t_report_template SET
  version = '1.0',
  html_content = '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"志愿填报分析报告"}</title><!-- THEME_CSS --><style>
  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:794px; margin:0 auto; background:#ffffff; padding:28px 26px 40px 26px; }

  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .report-header .rh-title { color:#ffffff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .report-header .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .rh-badge { position:absolute; right:20px; top:20px; padding:3px 14px; border-radius:14px; font-size:12px; font-weight:bold; }
  .badge-ok { background:#22c55e; color:#fff; }
  .badge-risk { background:#f59e0b; color:#fff; }
  .badge-pending { background:#64748b; color:#fff; }

  .sec { margin-top:26px; page-break-inside:auto; }
  .card, .zny-card, .score-card, .chart-box { page-break-inside:avoid; }
  .sec-title-table { width:100%; border-collapse:collapse; }
  .sec-icon { width:26px; height:26px; border-radius:6px; color:#fff; font-size:13px; font-weight:bold; text-align:center; line-height:26px; }
  .sec-name { font-size:15px; font-weight:bold; color:#1f2937; padding-left:8px; }
  .sec-badge { display:inline-block; font-size:11px; color:#3b82f6; border:1px solid #93c5fd; border-radius:10px; padding:1px 10px; background:#eff6ff; line-height:18px; }

  .card { border:1px solid #e5e9f0; border-radius:10px; padding:14px 16px; margin-top:10px; background:#fff; }
  .text-justify { text-align:justify; }
  .hl-blue { color:#2563eb; font-weight:bold; }

  .check-item { margin-top:10px; }
  .check-table { width:100%; border-collapse:collapse; }
  .check-icon { width:22px; height:22px; border-radius:11px; color:#fff; text-align:center; line-height:22px; font-size:12px; font-weight:bold; }
  .ci-ok { background:#22c55e; } .ci-warn { background:#f59e0b; } .ci-risk { background:#ef4444; }
  .check-head { font-size:13px; font-weight:bold; color:#1f2937; padding-left:8px; }
  .check-body { margin:6px 0 0 30px; padding:8px 12px; background:#f8fafc; border:1px solid #eef1f6; border-radius:8px; color:#555; font-size:12px; }

  .major-head-table { width:100%; border-collapse:collapse; }
  .major-top { display:inline-block; background:#2563eb; color:#fff; border-radius:4px; font-size:12px; font-weight:bold; padding:2px 8px; white-space:nowrap; }
  .major-name { font-size:14px; font-weight:bold; color:#111827; padding-left:10px; }
  .major-cat { font-size:11px; color:#6b7280; padding-left:8px; }
  .major-freq { font-size:11px; color:#2563eb; text-align:right; }
  .sub-title-table { width:100%; border-collapse:collapse; margin-top:12px; }
  .sub-icon { width:20px; height:20px; border-radius:10px; color:#fff; text-align:center; line-height:20px; font-size:11px; }
  .sub-title { font-size:13px; font-weight:bold; color:#1f2937; padding-left:6px; }
  .quote-box { margin:8px 0 0 26px; padding:8px 12px; background:#f8fafc; border-left:3px solid #2563eb; border-radius:0 8px 8px 0; color:#555; font-size:12px; }

  .chart-box { border:1px solid #eef1f6; border-radius:10px; padding:12px; margin-top:10px; background:#fff; }
  .chart-legend { text-align:center; font-size:11px; color:#555; margin-bottom:6px; }
  .legend-dot { display:inline-block; width:16px; height:3px; border-radius:2px; vertical-align:middle; margin:0 4px 2px 12px; }

  .mdata-head-table { width:100%; border-collapse:collapse; }
  .mdata-dot { width:10px; height:10px; border-radius:5px; }
  .mdata-name { font-size:13px; font-weight:bold; padding-left:8px; color:#1f2937; }
  .mdata-tag { font-size:11px; color:#16a34a; border:1px solid #bbf7d0; background:#f0fdf4; border-radius:8px; padding:1px 8px; text-align:right; white-space:nowrap; }
  .data-3col { width:100%; border-collapse:collapse; margin-top:8px; }
  .data-3col td { width:33%; text-align:center; padding:4px 0; }
  .data-label { font-size:11px; color:#9ca3af; }
  .data-value { font-size:13px; font-weight:bold; color:#1f2937; }
  .note-box { margin-top:10px; background:#eff6ff; border-radius:8px; padding:8px 12px; font-size:11px; color:#3b6fd4; line-height:1.7; }

  .bar-row { margin-top:10px; }
  .bar-label-table { width:100%; border-collapse:collapse; }
  .bar-label { font-size:12px; color:#374151; }
  .bar-pct { font-size:12px; color:#6b7280; text-align:right; }
  .bar-track { background:#f1f3f7; border-radius:6px; height:12px; margin-top:4px; }
  .bar-fill { height:12px; border-radius:6px; }

  .job-grid { width:100%; border-collapse:separate; border-spacing:8px 8px; margin:2px -8px 0 -8px; }
  .job-cell { width:50%; vertical-align:top; }
  .job-card { border:1px solid #e5e9f0; border-radius:10px; padding:12px 14px; background:#fff; height:100%; }
  .job-name { font-size:13px; font-weight:bold; color:#1f2937; }
  .job-badge { font-size:10px; color:#2563eb; background:#eff6ff; border-radius:4px; padding:1px 6px; margin-left:6px; white-space:nowrap; }
  .job-salary { font-size:13px; font-weight:bold; color:#dc2626; margin-top:6px; }
  .job-req { font-size:11px; color:#6b7280; margin-left:8px; }
  .job-desc { font-size:11px; color:#555; margin-top:4px; line-height:1.6; }
  .tag { display:inline-block; font-size:10px; color:#4b5563; background:#f3f4f6; border-radius:4px; padding:0 6px; margin:6px 4px 0 0; line-height:16px; }

  .zny-card { border:1px solid #e5e9f0; border-radius:10px; margin-top:12px; background:#fff; }
  .zny-head { padding:12px 14px 8px 14px; }
  .zny-head-table { width:100%; border-collapse:collapse; }
  .zny-level { border-radius:6px; color:#fff; font-size:12px; font-weight:bold; padding:3px 10px; white-space:nowrap; }
  .zny-school { font-size:15px; font-weight:bold; color:#1f2937; padding-left:10px; }
  .zny-prob { font-size:12px; font-weight:bold; text-align:right; white-space:nowrap; }
  .zny-major { margin:0 14px; background:#f8fafc; border-radius:8px; padding:6px 12px; font-size:12px; color:#374151; }
  .rank-table { width:100%; border-collapse:collapse; margin-top:6px; }
  .rank-table td { text-align:center; border:1px solid #eef1f6; padding:5px 2px; background:#fff; }
  .rank-label { font-size:10px; color:#9ca3af; }
  .rank-value { font-size:12px; font-weight:bold; color:#1f2937; }
  .rank-cur .rank-value { color:#2563eb; }
  .zny-analysis { margin:8px 14px 12px 14px; font-size:11px; color:#6b7280; line-height:1.7; }
  .zny-body { padding:10px 14px 12px 14px; border-top:1px dashed #eef1f6; }

  .score-card { background:#1f3d7a; border-radius:12px; padding:20px 18px; margin-top:10px; color:#fff; text-align:center; }
  .score-title { font-size:14px; letter-spacing:1px; color:#dbe4f5; }
  .score-grade { font-size:26px; font-weight:bold; color:#ffd34d; margin-top:4px; }
  .score-3col { width:100%; border-collapse:separate; border-spacing:8px 0; margin-top:14px; }
  .score-3col td { width:33%; background:#2a4d92; border-radius:8px; padding:10px 6px; text-align:center; vertical-align:middle; }
  .score-num { font-size:15px; font-weight:bold; color:#ffffff; }
  .score-cap { font-size:10px; color:#b9c8e8; margin-top:2px; }
  .concl-num { width:20px; height:20px; border-radius:10px; background:#2563eb; color:#fff; font-size:11px; text-align:center; line-height:20px; font-weight:bold; }
  .tip-icon { width:20px; height:20px; border-radius:4px; background:#2563eb; color:#fff; font-size:11px; text-align:center; line-height:20px; }
  .footer-note { margin-top:30px; text-align:center; color:#9ca3af; font-size:10px; border-top:1px solid #eef1f6; padding-top:12px; }

  .fallback-card { background:#fff; border:1px solid #e5e9f0; border-radius:10px; padding:20px; margin-top:12px; page-break-inside:avoid; }
  .fallback-text { font-size:13px; color:#94a3b8; text-align:center; padding:12px 0; }
  .fallback-table { width:100%; border-collapse:collapse; margin-top:12px; }
  .fallback-table th { background:#f1f5f9; padding:8px 12px; text-align:left; font-size:12px; color:#475569; font-weight:bold; border-bottom:1px solid #e2e8f0; }
  .fallback-table td { padding:8px 12px; font-size:12px; border-bottom:1px solid #e2e8f0; color:#333; }
</style></head><body><div class="page">

<#assign prov = (province!"-")>
<#assign subj = (subjectCombination!"-")>
<#assign tScore = (student.score!"-")>
<#assign rnk = (student.rank!"-")>
<#assign palette = ["#2563eb","#0ea5e9","#22c55e","#f59e0b","#ef4444"]>
<#function isOk expected text> <#local kw = (text!"")?split("[，,]","r")?first?trim> <#return kw == expected> </#function>
<#function fmtWan v> <#local n = (v!0)?number> <#if n lte 0><#return "-"><#else><#return (n/10000)?string("0.0") + "万"></#if> </#function>

<#-- ============ 报告头 ============ -->
<div class="report-header">
  <div class="rh-title">高考志愿填报分析报告</div>
  <div class="rh-sub">点点升学 · 智能志愿诊断引擎 | ${prov} · ${subj} | ${tScore}分 · 全省${rnk}名</div>
  <#if ai?? && ai.meta??>
    <#if ai.meta.overall == "ALL_FAILED" || ai.meta.rationality == "FALLBACK">
      <div class="rh-badge badge-pending">待人工复核</div>
    <#else>
      <#assign evalText = (ai.overallEvaluation!"") + ((ai.conclusionAdvice.overallSummary)!"")>
      <#assign isRisk = evalText?matches(".*(风险|不合理|危险|严重|问题).*")>
      <div class="rh-badge ${isRisk?then("badge-risk","badge-ok")}">${isRisk?then("存在风险","结构合理")}</div>
    </#if>
  <#else>
    <div class="rh-badge badge-pending">数据速览</div>
  </#if>
</div>

<#-- ============ 灰度提示 ============ -->
<#if !ai??>
  <div class="fallback-card"><div class="fallback-text">AI 分析正在灰度开放中，当前为您展示数据速览版报告</div></div>
</#if>

<#assign hasRationality = (ai?? && ai.meta?? && ai.meta.rationality == "OK")>
<#assign hasEmployment = (ai?? && ai.meta?? && ai.meta.employment == "OK")>
<#assign hasRecommend  = (ai?? && ai.meta?? && ai.meta.recommend == "OK")>

<#-- ============ 区块1-4: 合理性诊断 (Agent1) ============ -->
<#if !ai?? || ai.meta.rationality != "SKIPPED">
  <#if hasRationality>

  <!-- 1. 填报合理性解读 -->
  <div class="sec">
    <table class="sec-title-table"><tr>
      <td style="width:26px;"><div class="sec-icon" style="background:#2563eb;">文</div></td>
      <td class="sec-name">1. 填报合理性解读</td>
      <td style="text-align:right;"><span class="sec-badge">总体评估</span></td>
    </tr></table>
    <div class="card text-justify">${ai.overallEvaluation!""}</div>
  </div>

  <!-- 2. 填报合理性 6 条 -->
  <#if ai.rationalityCheck??>
  <#assign rc = ai.rationalityCheck>
  <div class="sec">
    <table class="sec-title-table"><tr>
      <td style="width:26px;"><div class="sec-icon" style="background:#2563eb;">✓</div></td>
      <td class="sec-name">2. 填报合理性 6 条</td>
      <td style="text-align:right;"><span class="sec-badge">逐项核查</span></td>
    </tr></table>
    <#macro checkRow ok text>
      <div class="check-item">
        <table class="check-table"><tr>
          <td style="width:22px;"><div class="check-icon ${ok?then("ci-ok","ci-risk")}">${ok?then("√","×")}</div></td>
          <td class="check-head">${text}</td>
        </tr></table>
      </div>
    </#macro>
    <#if rc.subjectMatch??><@checkRow ok=isOk("匹配",rc.subjectMatch) text=rc.subjectMatch/></#if>
    <#if rc.tierReasonable??><@checkRow ok=isOk("合理",rc.tierReasonable) text=rc.tierReasonable/></#if>
    <#if rc.lackSafeVolunteer??><@checkRow ok=isOk("安全",rc.lackSafeVolunteer) text=rc.lackSafeVolunteer/></#if>
    <#if rc.noAdjustmentSelected??><@checkRow ok=isOk("已勾选",rc.noAdjustmentSelected) text=rc.noAdjustmentSelected/></#if>
    <#if rc.majorFocused??><@checkRow ok=isOk("聚焦",rc.majorFocused) text=rc.majorFocused/></#if>
    <#if rc.tooConcentratedRegion??><@checkRow ok=isOk("分散",rc.tooConcentratedRegion) text=rc.tooConcentratedRegion/></#if>
  </div>
  </#if>

  <!-- 3. 成绩位次解读 -->
  <#if ai.scoreRankAnalysis??>
  <div class="sec">
    <table class="sec-title-table"><tr>
      <td style="width:26px;"><div class="sec-icon" style="background:#2563eb;">名</div></td>
      <td class="sec-name">3. 成绩位次解读</td>
      <td style="text-align:right;"><span class="sec-badge">位次分析</span></td>
    </tr></table>
    <div class="card text-justify">
      考生本省高考总分为 <span class="hl-blue">${tScore} 分</span>，全省排位为 <span class="hl-blue">${rnk}</span> 名。<br/>
      ${ai.scoreRankAnalysis.levelEvaluation!""}
    </div>
  </div>
  </#if>

  <!-- 4. 填报批次解读 -->
  <#if ai.batchInfo??>
  <div class="sec">
    <table class="sec-title-table"><tr>
      <td style="width:26px;"><div class="sec-icon" style="background:#2563eb;">批</div></td>
      <td class="sec-name">4. 填报批次解读</td>
      <td style="text-align:right;"><span class="sec-badge">批次规则</span></td>
    </tr></table>
    <div class="card text-justify">
      <#if strategyGuide?? && strategyGuide.provincialNote??>${strategyGuide.provincialNote}<br/></#if>
      ${ai.batchInfo.suggestion!""}
    </div>
  </div>
  </#if>

  <#else>
  <div class="fallback-card">
    <div class="fallback-text">${(ai.fallback.rationality)!"志愿合理性分析暂不可用。"}</div>
    <table class="fallback-table">
      <tr><th>序号</th><th>院校</th><th>专业</th><th>类型</th></tr>
      <#if majorHistory?? && majorHistory.majors??><#list majorHistory.majors as m><tr>
        <td>${m_index + 1}</td><td>${m.collegeName!"-"}</td><td>${m.majorName!"-"}</td><td>${m.cwbType!"-"}</td>
      </tr></#list></#if>
    </table>
  </div>
  </#if>
</#if>

<#-- ============ 区块5: 专业解读 (Agent2b + recommendMajors) ============ -->
<#if recommendMajors?? && recommendMajors.majors?? && recommendMajors.majors?is_sequence && (recommendMajors.majors?size gt 0)>
<#assign topMajors = recommendMajors.majors>
<div class="sec">
  <table class="sec-title-table"><tr>
    <td style="width:26px;"><div class="sec-icon" style="background:#2563eb;">专</div></td>
    <td class="sec-name">5. 专业解读</td>
    <td style="text-align:right;"><span class="sec-badge">TOP${topMajors?size} 高频专业</span></td>
  </tr></table>
  <div class="text-justify" style="margin-top:8px; color:#555;">
    针对考生志愿表中出现频率最高的前 ${topMajors?size} 大核心专业，结合高考招生体检指导意见及考生个人条件、职业意向进行一对一深度个性化解读：
  </div>
  <#list topMajors as m>
  <#assign insight = {}>
  <#if ai?? && ai.majorInsights??>
    <#list ai.majorInsights as mi>
      <#if (mi.majorName!"") == (m.majorName!"")><#assign insight = mi></#if>
    </#list>
  </#if>
  <#assign freq = 0>
  <#if majorHistory?? && majorHistory.majors??>
    <#list majorHistory.majors as mh><#if (mh.majorName!"") == (m.majorName!"")><#assign freq = freq + 1></#if></#list>
  </#if>
  <div class="card">
    <table class="major-head-table"><tr>
      <td style="width:44px;"><span class="major-top">TOP ${m_index + 1}</span></td>
      <td class="major-name">${m.majorName!"-"}</td>
      <td class="major-cat">${m.matchReason!""}</td>
      <td class="major-freq"><#if freq gt 0>志愿表中出现 <b>${freq}</b> 次</#if></td>
    </tr></table>
    <#if insight?size gt 0>
      <#if insight.visionText??>
      <table class="sub-title-table"><tr>
        <td style="width:20px;"><div class="sub-icon" style="background:#2563eb;">视</div></td>
        <td class="sub-title">视力与体检要求解读</td>
      </tr></table>
      <div class="quote-box">${insight.visionText}</div>
      </#if>
      <#if insight.bodyText??>
      <table class="sub-title-table"><tr>
        <td style="width:20px;"><div class="sub-icon" style="background:#0ea5e9;">身</div></td>
        <td class="sub-title">身高与体能适应性</td>
      </tr></table>
      <div class="quote-box">${insight.bodyText}</div>
      </#if>
      <#if insight.intentText??>
      <table class="sub-title-table"><tr>
        <td style="width:20px;"><div class="sub-icon" style="background:#22c55e;">意</div></td>
        <td class="sub-title">个人意向匹配度</td>
      </tr></table>
      <div class="quote-box">${insight.intentText}</div>
      </#if>
      <#if insight.evalText??>
      <div class="quote-box" style="border-left-color:#22c55e; background:#f0fdf4;">
        <span style="color:#16a34a; font-weight:bold;">&#9670; 个性化评价：</span>${insight.evalText}
      </div>
      </#if>
    <#else>
      <div class="quote-box">该专业个性化解读暂未生成，以下为通用信息，仅供参考。</div>
    </#if>
  </div>
  </#list>
</div>

<#-- ============ 区块6-9: 就业市场 (Agent2 + 数据服务) ============ -->
<#if !ai?? || ai.meta.employment != "SKIPPED">
  <#if hasEmployment>

  <!-- 6. 薪酬趋势 -->
  <div class="sec">
    <table class="sec-title-table"><tr>
      <td style="width:26px;"><div class="sec-icon" style="background:#2563eb;">薪</div></td>
      <td class="sec-name">6. 薪酬趋势</td>
      <td style="text-align:right;"><span class="sec-badge">折线图对比</span></td>
    </tr></table>
    <div class="text-justify" style="margin-top:8px; color:#555;">从考生志愿表中提取TOP${topMajors?size}高频专业，对比应届起薪、毕业三年及五年薪资水平：</div>
    <#if ai.salaryChart??>
    <#assign sc = ai.salaryChart>
    <div class="chart-box">
      <div class="chart-legend">
        <#list sc.lines as l><span class="legend-dot" style="background:${l.color};"></span>${l.name}</#list>
      </div>
      <svg width="${sc.width}" height="${sc.height}" viewBox="0 0 ${sc.width} ${sc.height}" xmlns="http://www.w3.org/2000/svg">
        <#list sc.yTicks as t>
        <line x1="60" y1="${t.y}" x2="680" y2="${t.y}" stroke="#e5e9f0" stroke-width="1"/>
        <text x="45" y="${t.y + 4}" font-size="10" fill="#9ca3af" text-anchor="end">${t.label}</text>
        </#list>
        <#list sc.xLabels as xl>
        <text x="${xl.x}" y="${sc.xLabelY}" font-size="11" fill="#6b7280" text-anchor="middle">${xl.label}</text>
        </#list>
        <#list sc.lines as l>
        <polyline points="${l.points}" fill="none" stroke="${l.color}" stroke-width="2.5"/>
        <#list l.dots as d><circle cx="${d.x}" cy="${d.y}" r="4" fill="${l.color}"/></#list>
        </#list>
      </svg>
    </div>
    <#elseif ai.chart_salary_png??>
    <div class="chart-box"><img src="data:image/png;base64,${ai.chart_salary_png}" style="width:100%;display:block" alt="薪酬趋势图"/></div>
    </#if>
    <#list topMajors as m>
    <div class="card">
      <table class="mdata-head-table"><tr>
        <td style="width:12px;"><div class="mdata-dot" style="background:${palette[m_index % 5]};"></div></td>
        <td class="mdata-name">${m.majorName!"-"}</td>
        <td style="text-align:right;">
          <#if (m.avgSalary!0)?number gt 0 && (m.avgFiveSalary!0)?number gt 0>
          <span class="mdata-tag">五年增幅 +${(((m.avgFiveSalary?number / m.avgSalary?number) - 1) * 100)?round}%</span>
          </#if>
        </td>
      </tr></table>
      <table class="data-3col"><tr>
        <td><div class="data-label">应届起薪(年薪)</div><div class="data-value">${fmtWan(m.avgSalary!0)}</div></td>
        <td><div class="data-label">毕业三年(年薪)</div><div class="data-value">${fmtWan(m.avgThreeSalary!0)}</div></td>
        <td><div class="data-label">毕业五年(年薪)</div><div class="data-value">${fmtWan(m.avgFiveSalary!0)}</div></td>
      </tr></table>
    </div>
    </#list>
    <div class="note-box">*数据来源：全国高校毕业生薪酬监测指数报告，三年/五年薪资为按复合增长率推算的估算值，仅供参考。</div>
  </div>

  <!-- 7. 就业趋势 -->
  <div class="sec">
    <table class="sec-title-table"><tr>
      <td style="width:26px;"><div class="sec-icon" style="background:#2563eb;">业</div></td>
      <td class="sec-name">7. 就业趋势</td>
      <td style="text-align:right;"><span class="sec-badge">折线图对比</span></td>
    </tr></table>
    <div class="text-justify" style="margin-top:8px; color:#555;">按志愿表TOP${topMajors?size}高频专业，展示近三年就业率与行业招聘热度变化：</div>
    <#if ai.empChart??>
    <#assign ec = ai.empChart>
    <div class="chart-box">
      <div class="chart-legend">
        <#list ec.lines as l><span class="legend-dot" style="background:${l.color};"></span>${l.name}</#list>
      </div>
      <svg width="${ec.width}" height="${ec.height}" viewBox="0 0 ${ec.width} ${ec.height}" xmlns="http://www.w3.org/2000/svg">
        <#list ec.yTicks as t>
        <line x1="60" y1="${t.y}" x2="680" y2="${t.y}" stroke="#e5e9f0" stroke-width="1"/>
        <text x="45" y="${t.y + 4}" font-size="10" fill="#9ca3af" text-anchor="end">${t.label}</text>
        </#list>
        <#list ec.xLabels as xl>
        <text x="${xl.x}" y="${ec.xLabelY}" font-size="11" fill="#6b7280" text-anchor="middle">${xl.label}</text>
        </#list>
        <#list ec.lines as l>
        <polyline points="${l.points}" fill="none" stroke="${l.color}" stroke-width="2.5"/>
        <#list l.dots as d><circle cx="${d.x}" cy="${d.y}" r="4" fill="${l.color}"/></#list>
        </#list>
      </svg>
    </div>
    <#elseif ai.chart_employment_png??>
    <div class="chart-box"><img src="data:image/png;base64,${ai.chart_employment_png}" style="width:100%;display:block" alt="就业趋势图"/></div>
    </#if>
    <#list topMajors as m>
    <div class="card">
      <table class="mdata-head-table"><tr>
        <td style="width:12px;"><div class="mdata-dot" style="background:${palette[m_index % 5]};"></div></td>
        <td class="mdata-name">${m.majorName!"-"} <span style="font-size:11px; color:#6b7280; font-weight:normal;">就业率: <b style="color:${palette[m_index % 5]};">${m.employmentRate!"-"}</b></span></td>
        <td style="text-align:right;"><#if m.empGrowth??><span class="mdata-tag">近三年 增长 ${m.empGrowth}</span></#if></td>
      </tr></table>
    </div>
    </#list>
    <#if ai.employmentTrend?? && ai.employmentTrend.overallTrend??>
    <div class="note-box">*${ai.employmentTrend.overallTrend}</div>
    </#if>
  </div>

  <!-- 8. 就业行业分布 -->
  <#if topMajors?filter(m -> m.industries?? && (m.industries?size gt 0))?size gt 0>
  <div class="sec">
    <table class="sec-title-table"><tr>
      <td style="width:26px;"><div class="sec-icon" style="background:#2563eb;">行</div></td>
      <td class="sec-name">8. 就业行业分布</td>
      <td style="text-align:right;"><span class="sec-badge">行业去向图解</span></td>
    </tr></table>
    <div class="text-justify" style="margin-top:8px; color:#555;">展示TOP${topMajors?size}高频专业毕业生入职的主流行业结构分布：</div>
    <#list topMajors as m>
      <#if m.industries?? && (m.industries?size gt 0)>
      <div class="card">
        <table class="mdata-head-table"><tr>
          <td class="mdata-name" style="padding-left:0;">【${m.majorName!"-"}】毕业去向分布</td>
          <td style="text-align:right; font-size:11px; color:#6b7280;">100% 统计分布</td>
        </tr></table>
        <#list m.industries as ind>
        <div class="bar-row">
          <table class="bar-label-table"><tr>
            <td class="bar-label">${ind.name!""}</td><td class="bar-pct">${ind.pct!0}%</td>
          </tr></table>
          <div class="bar-track"><div class="bar-fill" style="width:${ind.pct!0}%; background:${palette[ind_index % 5]};"></div></div>
        </div>
        </#list>
      </div>
      </#if>
    </#list>
  </div>
  </#if>

  <!-- 9. 适合的职位 -->
  <div class="sec">
    <table class="sec-title-table"><tr>
      <td style="width:26px;"><div class="sec-icon" style="background:#2563eb;">职</div></td>
      <td class="sec-name">9. 适合的职位</td>
      <td style="text-align:right;"><span class="sec-badge">${topMajors?size}专业 × 职位方向</span></td>
    </tr></table>
    <div class="text-justify" style="margin-top:8px; color:#555;">从志愿表TOP${topMajors?size}专业出发，每个专业对口精选最具潜力的主流岗位：</div>
    <#list topMajors as m>
    <div style="margin-top:8px; font-size:12px; color:#2563eb; font-weight:bold;">【${m.majorName!"-"}】对口推荐岗位</div>
      <#if m.jobs?? && (m.jobs?size gt 0)>
      <table class="job-grid">
        <#list m.jobs?chunk(2) as row>
        <tr>
          <#list row as j>
          <td class="job-cell">
            <div class="job-card">
              <div class="job-name">${j.name!""}<#if j.badge??><span class="job-badge">${j.badge}</span></#if></div>
              <#if j.salary??><div class="job-salary">${j.salary}<#if j.demand??><span class="job-req">需求: ${j.demand}</span></#if></div></#if>
              <#if j.desc??><div class="job-desc">${j.desc}</div></#if>
              <#if j.tags??><div><#list j.tags as t><span class="tag">${t}</span></#list></div></#if>
            </div>
          </td>
          </#list>
          <#if row?size == 1><td class="job-cell"></td></#if>
        </tr>
        </#list>
      </table>
      <#elseif m.careers?? && (m.careers?size gt 0)>
      <div style="margin-top:6px;"><#list m.careers as c><span class="tag" style="font-size:12px; line-height:22px;">${c}</span></#list></div>
      </#if>
    </#list>
  </div>

  <#else>
  <div class="fallback-card">
    <div class="fallback-text">${(ai.fallback.employment)!"就业市场分析暂不可用。以下为您选择的专业方向基本信息，供人工参考。"}</div>
  </div>
  </#if>
</#if>
</#if>

<#-- ============ 区块10-11: 推荐总结 (Agent3) ============ -->
<#if !ai?? || ai.meta.recommend != "SKIPPED">
  <#if hasRecommend>

  <!-- 10. 最有机会投档志愿 -->
  <#if recommendation??>
  <div class="sec">
    <table class="sec-title-table"><tr>
      <td style="width:26px;"><div class="sec-icon" style="background:#2563eb;">投</div></td>
      <td class="sec-name">10. 最有机会投档志愿</td>
      <td style="text-align:right;"><span class="sec-badge">冲稳保梯队</span></td>
    </tr></table>
    <div class="text-justify" style="margin-top:8px; color:#555;">
      系统根据考生志愿表中的【冲】、【稳】、【保】三个层次，各提取一所投档成功率最高且最匹配的院校专业，
      结合近年最低录取位次与考生当前位次做精准对比分析：
    </div>
    <#macro znyCard rv level levelColor>
      <#assign ar = (rv.admissionRate!"0")?number>
      <#assign hist = []>
      <#if majorHistory?? && majorHistory.majors??>
        <#list majorHistory.majors as mh>
          <#if (mh.collegeName!"") == (rv.universityName!"") && (mh.majorName!"") == (rv.majorName!"") && mh.history??>
            <#assign hist = mh.history>
          </#if>
        </#list>
      </#if>
      <div class="zny-card">
        <div class="zny-head">
          <table class="zny-head-table"><tr>
            <td style="width:64px;"><span class="zny-level" style="background:${levelColor};">${level} · 层次标杆</span></td>
            <td class="zny-school">${rv.universityName!"-"}</td>
            <td class="zny-prob" style="color:${levelColor};">录取概率约 <#if ar lt 1>${(ar * 100)?round}<#else>${ar}</#if>%</td>
          </tr></table>
        </div>
        <div class="zny-major">投档意向专业：<b>${rv.majorName!"-"}</b></div>
        <div class="zny-body">
          <div style="font-size:11px; color:#6b7280;">考生当前位次与近年录取位次对比
            <span style="float:right;">考生高考位次: <b style="color:#2563eb;">${rnk} 名</b></span>
          </div>
          <#if hist?size gt 0>
          <table class="rank-table"><tr>
            <#list hist as h>
              <#if h_index lt 3>
              <td<#if h_index == 0> class="rank-cur"</#if>><div class="rank-label">${h.year!""}年最低位次</div><div class="rank-value">${h.minRank!"-"}</div></td>
              </#if>
            </#list>
          </tr></table>
          </#if>
          <div class="zny-analysis">位次对比分析：${rv.comment!""}</div>
        </div>
      </div>
    </#macro>
    <#if recommendation.rush?? && recommendation.rush?is_hash><@znyCard rv=recommendation.rush level="冲" levelColor="#ef4444"/></#if>
    <#if recommendation.steady?? && recommendation.steady?is_hash><@znyCard rv=recommendation.steady level="稳" levelColor="#2563eb"/></#if>
    <#if recommendation.safety?? && recommendation.safety?is_hash><@znyCard rv=recommendation.safety level="保" levelColor="#22c55e"/></#if>
  </div>
  </#if>

  <!-- 11. 总结与核心建议 -->
  <#if ai.conclusionAdvice??>
  <#assign ca = ai.conclusionAdvice>
  <div class="sec">
    <table class="sec-title-table"><tr>
      <td style="width:26px;"><div class="sec-icon" style="background:#2563eb;">结</div></td>
      <td class="sec-name">11. 总结与核心建议</td>
      <td style="text-align:right;"><span class="sec-badge">终审评估</span></td>
    </tr></table>

    <div class="score-card">
      <div class="score-title">高考志愿表综合评分与评估结果</div>
      <div class="score-grade">综合评级：${ca.grade!"评估中"}</div>
      <table class="score-3col"><tr>
        <td><div class="score-num">${tScore} 分 / ${rnk}</div><div class="score-cap">考生成绩 / 全省位次</div></td>
        <td><div class="score-num"><#if student.beatPercent??>超越 ${student.beatPercent}% 考生<#else>-</#if></div><div class="score-cap">全省竞争力水位</div></td>
        <td><div class="score-num">${batch!"-"}</div><div class="score-cap">目标院校梯队定位</div></td>
      </tr></table>
      <div style="margin-top:14px; font-size:11px; color:#dbe4f5; line-height:1.7; text-align:justify;">
        专家总评：${ca.overallSummary!""}
      </div>
    </div>

    <#if ca.conclusions?? && (ca.conclusions?size gt 0)>
    <div style="margin-top:14px; font-size:13px; font-weight:bold; color:#1f2937;">
      <span style="color:#2563eb;">●</span> 关键性诊断结论
    </div>
    <#list ca.conclusions as c>
    <div class="check-item">
      <table class="check-table"><tr>
        <td style="width:20px;"><div class="concl-num">${c_index + 1}</div></td>
        <td class="check-head">${c.title!""}</td>
      </tr></table>
      <div class="check-body">${c.text!""}</div>
    </div>
    </#list>
    </#if>

    <div style="margin-top:14px; font-size:13px; font-weight:bold; color:#1f2937;">
      <span style="display:inline-block;width:16px;height:16px;border-radius:4px;background:#f59e0b;color:#fff;text-align:center;line-height:16px;font-size:10px;font-weight:bold;margin-right:4px;">!</span> 关键性提交与操作建议
    </div>
    <#if ca.tips?? && (ca.tips?size gt 0)>
      <#list ca.tips as t>
      <div class="check-item">
        <table class="check-table"><tr>
          <td style="width:20px;"><div class="tip-icon">✓</div></td>
          <td class="check-head" style="color:#2563eb;">${t.title!""}</td>
        </tr></table>
        <div class="check-body">${t.text!""}</div>
      </div>
      </#list>
    <#elseif ca.suggestions??>
      <#if ca.suggestions?is_sequence>
        <#list ca.suggestions as s>
          <#if s?trim?length gt 0>
          <div class="check-item">
            <table class="check-table"><tr>
              <td style="width:20px;"><div class="tip-icon">✓</div></td>
              <td class="check-head" style="color:#2563eb;">${s?trim}</td>
            </tr></table>
          </div>
          </#if>
        </#list>
      <#else>
        <#list (ca.suggestions!"")?split(";","r") as s>
          <#if s?trim?length gt 0>
          <div class="check-item">
            <table class="check-table"><tr>
              <td style="width:20px;"><div class="tip-icon">✓</div></td>
              <td class="check-head" style="color:#2563eb;">${s?trim}</td>
            </tr></table>
          </div>
          </#if>
        </#list>
      </#if>
    </#if>
  </div>
  </#if>

  <#else>
  <div class="fallback-card">
    <div class="fallback-text">${(ai.fallback.recommend)!"录取趋势与总结暂不可用。以下为您填报的志愿列表汇总，供人工参考。"}</div>
    <table class="fallback-table">
      <tr><th>序号</th><th>院校</th><th>专业</th><th>类型</th></tr>
      <#if majorHistory?? && majorHistory.majors??><#list majorHistory.majors as m><tr>
        <td>${m_index + 1}</td><td>${m.collegeName!"-"}</td><td>${m.majorName!"-"}</td><td>${m.cwbType!"-"}</td>
      </tr></#list></#if>
    </table>
  </div>
  </#if>
</#if>

<div class="footer-note">
  点点升学 · 志愿填报分析报告 | 本报告基于历史录取数据与公开就业数据生成，仅供志愿填报参考
</div>

</div></body></html>'
WHERE template_code = 'zhiyuan_E1';
