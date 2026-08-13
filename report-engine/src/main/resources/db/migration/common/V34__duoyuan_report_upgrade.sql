-- V34: 多元升学 4 份报告模板接入（duoyuan_C1/C2/C3/C4 新建）
-- 板块清单依据产品《多元升学.txt》+ 线上 gk_helper_questions（TASK-001 已核对，10/11/12/2174 一一对应）
-- reportId 映射: 10->duoyuan_C1 / 11->duoyuan_C2 / 12->duoyuan_C3 / 2174->duoyuan_C4
-- 回滚: V34_rollback.sql；备份: V34_backup.sql
-- 注意: 线上 t_report_template 无 duoyuan_*（2026-08-12 已核），纯 INSERT；Flyway 自动配置不生效，须手工执行 + 手工写 flyway history

INSERT INTO t_report_template
  (template_code, template_name, category, html_content, version, status, version_gray_percent, agent_gray_percent, agent_config, data_source_config)
VALUES
('duoyuan_C1', '多元升学-高一高中升学战略路径全景报告', 'MULTI', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"高一 · 高中升学战略路径全景报告"}</title><style>
  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:100%; background:#fff; }
  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .rh-title { color:#fff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .sec { margin-top:26px; page-break-inside:auto; }
  .sec-title { font-size:15px; font-weight:bold; color:#1f2937; padding-left:10px; border-left:4px solid #2563eb; }
  .sec-title2 { font-size:13px; font-weight:bold; color:#2563eb; margin-top:14px; }
  .card { border:1px solid #e5e9f0; border-radius:10px; padding:14px 16px; margin-top:10px; background:#fff; }
  .text-justify { text-align:justify; }
  .kv-table { width:100%; border-collapse:collapse; margin-top:10px; }
  .kv-table td { padding:8px 12px; border-bottom:1px solid #eef1f6; font-size:12px; }
  .kv-label { color:#6b7280; width:100px; }
  .kv-value { font-weight:bold; color:#1f2937; }
  .data-table { width:100%; border-collapse:collapse; margin-top:10px; }
  .data-table th { background:#f1f5f9; padding:8px 12px; text-align:left; font-size:12px; color:#475569; font-weight:bold; border-bottom:1px solid #e2e8f0; }
  .data-table td { padding:8px 12px; font-size:12px; border-bottom:1px solid #e2e8f0; color:#333; }
  .tag { display:inline-block; font-size:11px; color:#2563eb; background:#eff6ff; border-radius:4px; padding:2px 10px; margin:6px 6px 0 0; }
  .note-box { margin-top:10px; background:#eff6ff; border-radius:8px; padding:8px 12px; font-size:11px; color:#3b6fd4; }
  .degraded { background:#fff7ed; border:1px solid #fdba74; border-radius:8px; padding:12px 14px; margin-top:10px; font-size:12px; color:#c2410c; }
  .hl-blue { color:#2563eb; font-weight:bold; }
  .footer-note { margin-top:30px; text-align:center; color:#9ca3af; font-size:10px; border-top:1px solid #eef1f6; padding-top:12px; }
</style></head><body><div class="page"><div class="report-header">
  <div class="rh-title">${reportTitle!"高一 · 高中升学战略路径全景报告"}</div>
  <div class="rh-sub">点点升学 · 多元升学 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
</div>
<#assign deg = "__AGENT_DEGRADED__"><div class="sec"><div class="sec-title">学生基本信息</div>
<div class="card"><table class="kv-table">
<tr><td class="kv-label">姓名</td><td class="kv-value">${(student.name)!"-"}</td>
    <td class="kv-label">地区</td><td class="kv-value">${(student.enrollArea)!"-"}</td></tr>
<tr><td class="kv-label">年级</td><td class="kv-value">${(student.grade)!"-"}</td>
    <td class="kv-label">学校</td><td class="kv-value">${(student.highSchoolName)!"-"}</td></tr>
<tr><td class="kv-label">当前选科</td><td class="kv-value" colspan="3">${(student.primarySubject)!"-"}<#if (student.secondarySubject)?? && student.secondarySubject != "">+${student.secondarySubject}</#if></td></tr>
<tr><td class="kv-label">总分</td><td class="kv-value">${(student.totalScore)!"-"}</td>
    <td class="kv-label">班级/年级排名</td><td class="kv-value">${(student.classRank)!"-"} / ${(student.gradeRank)!"-"}</td></tr>
</table>
<#if !(student.primarySubject??) || student.primarySubject == ""><div class="note-box">暂无选科数据，本报告仅供参考。</div></#if>
</div></div><div class="sec"><div class="sec-title">一、为什么要从高一了解多元升学</div>
<div class="card text-justify">高考不止一条路，全国已有超过 20 种升学方式。不同路径对学生的要求不同，早了解可以早准备、扬长避短。很多路径的准备工作从高一或高二就开始了，错过无法弥补。</div></div><div class="sec"><div class="sec-title">二、本报告使用建议</div>
<div class="card text-justify">建议家长和学生一起阅读，标记感兴趣的路径。高一阶段以了解为主，高二开始聚焦 1 到 2 条主攻路径。无论选择哪条路径，校内成绩始终是核心。</div></div><div class="sec"><div class="sec-title">三、主流升学路径介绍</div>
<div class="card text-justify">
<b>普通高考</b>：适合所有学生，高三准备，凭高考成绩录取，推荐度最高。<br/>
<b>强基计划</b>：适合基础学科拔尖、有竞赛经历的学生，高一高二准备，录取方式为高考+校测，推荐度高。<br/>
<b>综合评价</b>：适合综合素质优秀、有特长的学生，高一高二准备，录取方式为高考+校测，推荐度高。<br/>
<b>港澳高校</b>：适合英语好、适应多元文化的学生，高二高三准备，录取方式为高考+面试，推荐度中等。<br/>
<b>中外合作办学</b>：适合英语好、家庭经济条件较好的学生，高三准备，录取方式为高考+校测或语言成绩，推荐度中等。<br/>
<b>艺术类或体育类</b>：适合有艺术或体育特长的学生，高一高二准备，录取方式为专业统考+高考，推荐度视特长而定。
</div></div><div class="sec"><div class="sec-title">四、多元升学路径全景扫描</div><#if ai?? && ai.overviewText?? && ai.overviewText != "${deg}"><div class="card text-justify">${ai.overviewText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">五、自我定位分析</div><#if ai?? && ai.scoreText?? && ai.scoreText != "${deg}"><div class="card text-justify">${ai.scoreText}</div><#else><div class="degraded">该板块暂未生成。</div></#if><#if ai?? && ai.profileText?? && ai.profileText != "${deg}"><div class="card text-justify" style="margin-top:10px;">${ai.profileText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">六、高一阶段可以做什么 + 家长行动清单</div><#if ai?? && ai.planText?? && ai.planText != "${deg}"><div class="card text-justify">${ai.planText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 多元升学 · 高一 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "dysx_pathway_overview", "outputKey": "overviewText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_profile_analysis", "outputKey": "profileText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_score_analysis", "outputKey": "scoreText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_plan", "outputKey": "planText", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),
('duoyuan_C2', '多元升学-高二目标升学路径深度规划与准备报告', 'MULTI', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"高二 · 目标升学路径深度规划与准备报告"}</title><style>
  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:100%; background:#fff; }
  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .rh-title { color:#fff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .sec { margin-top:26px; page-break-inside:auto; }
  .sec-title { font-size:15px; font-weight:bold; color:#1f2937; padding-left:10px; border-left:4px solid #2563eb; }
  .sec-title2 { font-size:13px; font-weight:bold; color:#2563eb; margin-top:14px; }
  .card { border:1px solid #e5e9f0; border-radius:10px; padding:14px 16px; margin-top:10px; background:#fff; }
  .text-justify { text-align:justify; }
  .kv-table { width:100%; border-collapse:collapse; margin-top:10px; }
  .kv-table td { padding:8px 12px; border-bottom:1px solid #eef1f6; font-size:12px; }
  .kv-label { color:#6b7280; width:100px; }
  .kv-value { font-weight:bold; color:#1f2937; }
  .data-table { width:100%; border-collapse:collapse; margin-top:10px; }
  .data-table th { background:#f1f5f9; padding:8px 12px; text-align:left; font-size:12px; color:#475569; font-weight:bold; border-bottom:1px solid #e2e8f0; }
  .data-table td { padding:8px 12px; font-size:12px; border-bottom:1px solid #e2e8f0; color:#333; }
  .tag { display:inline-block; font-size:11px; color:#2563eb; background:#eff6ff; border-radius:4px; padding:2px 10px; margin:6px 6px 0 0; }
  .note-box { margin-top:10px; background:#eff6ff; border-radius:8px; padding:8px 12px; font-size:11px; color:#3b6fd4; }
  .degraded { background:#fff7ed; border:1px solid #fdba74; border-radius:8px; padding:12px 14px; margin-top:10px; font-size:12px; color:#c2410c; }
  .hl-blue { color:#2563eb; font-weight:bold; }
  .footer-note { margin-top:30px; text-align:center; color:#9ca3af; font-size:10px; border-top:1px solid #eef1f6; padding-top:12px; }
</style></head><body><div class="page"><div class="report-header">
  <div class="rh-title">${reportTitle!"高二 · 目标升学路径深度规划与准备报告"}</div>
  <div class="rh-sub">点点升学 · 多元升学 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
</div>
<#assign deg = "__AGENT_DEGRADED__"><div class="sec"><div class="sec-title">学生基本信息</div>
<div class="card"><table class="kv-table">
<tr><td class="kv-label">姓名</td><td class="kv-value">${(student.name)!"-"}</td>
    <td class="kv-label">地区</td><td class="kv-value">${(student.enrollArea)!"-"}</td></tr>
<tr><td class="kv-label">年级</td><td class="kv-value">${(student.grade)!"-"}</td>
    <td class="kv-label">学校</td><td class="kv-value">${(student.highSchoolName)!"-"}</td></tr>
<tr><td class="kv-label">当前选科</td><td class="kv-value" colspan="3">${(student.primarySubject)!"-"}<#if (student.secondarySubject)?? && student.secondarySubject != "">+${student.secondarySubject}</#if></td></tr>
<tr><td class="kv-label">总分</td><td class="kv-value">${(student.totalScore)!"-"}</td>
    <td class="kv-label">班级/年级排名</td><td class="kv-value">${(student.classRank)!"-"} / ${(student.gradeRank)!"-"}</td></tr>
</table>
<#if !(student.primarySubject??) || student.primarySubject == ""><div class="note-box">暂无选科数据，本报告仅供参考。</div></#if>
</div></div><div class="sec"><div class="sec-title">多元升学预测结果</div>
<#if dysx?? && (dysx.recommendedPathway)??>
<div class="card">
  <#if dysx.recommendedPathway??><span class="tag">推荐路径 <b>${dysx.recommendedPathway}</b></span></#if>
  <#if dysx.matchDegree??><span class="tag">匹配度 ${dysx.matchDegree}</span></#if>
  <#if dysx.recommendationEvaluation??><div class="note-box">${dysx.recommendationEvaluation}</div></#if>
  <#if dysx.assessedAt??><div class="note-box">本预测基于 ${dysx.assessedAt} 时点的评估数据。</div></#if>
</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">一、学生情况速览</div><#if ai?? && ai.scoreText?? && ai.scoreText != "${deg}"><div class="card text-justify">${ai.scoreText}</div><#else><div class="degraded">该板块暂未生成。</div></#if><#if ai?? && ai.profileText?? && ai.profileText != "${deg}"><div class="card text-justify" style="margin-top:10px;">${ai.profileText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">二、适合的升学路径推荐</div><#if ai?? && ai.pathwayText?? && ai.pathwayText != "${deg}"><div class="card text-justify">${ai.pathwayText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">三、主攻路径详解（申请条件/材料清单/时间节点/成功关键）</div><#if ai?? && ai.policyText?? && ai.policyText != "${deg}"><div class="card text-justify">${ai.policyText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">四、高二/高三阶段准备计划 + 关键时间节点</div><#if ai?? && ai.planText?? && ai.planText != "${deg}"><div class="card text-justify">${ai.planText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">五、家长行动指南 + 下一步行动清单</div><#if ai?? && ai.planText?? && ai.planText != "${deg}"><div class="card text-justify">${ai.planText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 多元升学 · 高二 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "dysx_pathway_interp", "outputKey": "pathwayText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_profile_analysis", "outputKey": "profileText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_score_analysis", "outputKey": "scoreText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_policy", "outputKey": "policyText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_plan", "outputKey": "planText", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),
('duoyuan_C3', '多元升学-高三多元升学申请策略与行动清单', 'MULTI', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"高三 · 多元升学申请策略与行动清单"}</title><style>
  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:100%; background:#fff; }
  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .rh-title { color:#fff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .sec { margin-top:26px; page-break-inside:auto; }
  .sec-title { font-size:15px; font-weight:bold; color:#1f2937; padding-left:10px; border-left:4px solid #2563eb; }
  .sec-title2 { font-size:13px; font-weight:bold; color:#2563eb; margin-top:14px; }
  .card { border:1px solid #e5e9f0; border-radius:10px; padding:14px 16px; margin-top:10px; background:#fff; }
  .text-justify { text-align:justify; }
  .kv-table { width:100%; border-collapse:collapse; margin-top:10px; }
  .kv-table td { padding:8px 12px; border-bottom:1px solid #eef1f6; font-size:12px; }
  .kv-label { color:#6b7280; width:100px; }
  .kv-value { font-weight:bold; color:#1f2937; }
  .data-table { width:100%; border-collapse:collapse; margin-top:10px; }
  .data-table th { background:#f1f5f9; padding:8px 12px; text-align:left; font-size:12px; color:#475569; font-weight:bold; border-bottom:1px solid #e2e8f0; }
  .data-table td { padding:8px 12px; font-size:12px; border-bottom:1px solid #e2e8f0; color:#333; }
  .tag { display:inline-block; font-size:11px; color:#2563eb; background:#eff6ff; border-radius:4px; padding:2px 10px; margin:6px 6px 0 0; }
  .note-box { margin-top:10px; background:#eff6ff; border-radius:8px; padding:8px 12px; font-size:11px; color:#3b6fd4; }
  .degraded { background:#fff7ed; border:1px solid #fdba74; border-radius:8px; padding:12px 14px; margin-top:10px; font-size:12px; color:#c2410c; }
  .hl-blue { color:#2563eb; font-weight:bold; }
  .footer-note { margin-top:30px; text-align:center; color:#9ca3af; font-size:10px; border-top:1px solid #eef1f6; padding-top:12px; }
</style></head><body><div class="page"><div class="report-header">
  <div class="rh-title">${reportTitle!"高三 · 多元升学申请策略与行动清单"}</div>
  <div class="rh-sub">点点升学 · 多元升学 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
</div>
<#assign deg = "__AGENT_DEGRADED__"><div class="sec"><div class="sec-title">学生基本信息</div>
<div class="card"><table class="kv-table">
<tr><td class="kv-label">姓名</td><td class="kv-value">${(student.name)!"-"}</td>
    <td class="kv-label">地区</td><td class="kv-value">${(student.enrollArea)!"-"}</td></tr>
<tr><td class="kv-label">年级</td><td class="kv-value">${(student.grade)!"-"}</td>
    <td class="kv-label">学校</td><td class="kv-value">${(student.highSchoolName)!"-"}</td></tr>
<tr><td class="kv-label">当前选科</td><td class="kv-value" colspan="3">${(student.primarySubject)!"-"}<#if (student.secondarySubject)?? && student.secondarySubject != "">+${student.secondarySubject}</#if></td></tr>
<tr><td class="kv-label">总分</td><td class="kv-value">${(student.totalScore)!"-"}</td>
    <td class="kv-label">班级/年级排名</td><td class="kv-value">${(student.classRank)!"-"} / ${(student.gradeRank)!"-"}</td></tr>
</table>
<#if !(student.primarySubject??) || student.primarySubject == ""><div class="note-box">暂无选科数据，本报告仅供参考。</div></#if>
</div></div><div class="sec"><div class="sec-title">多元升学预测结果</div>
<#if dysx?? && (dysx.recommendedPathway)??>
<div class="card">
  <#if dysx.recommendedPathway??><span class="tag">推荐路径 <b>${dysx.recommendedPathway}</b></span></#if>
  <#if dysx.matchDegree??><span class="tag">匹配度 ${dysx.matchDegree}</span></#if>
  <#if dysx.recommendationEvaluation??><div class="note-box">${dysx.recommendationEvaluation}</div></#if>
  <#if dysx.assessedAt??><div class="note-box">本预测基于 ${dysx.assessedAt} 时点的评估数据。</div></#if>
</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">一、你的情况速览</div><#if ai?? && ai.scoreText?? && ai.scoreText != "${deg}"><div class="card text-justify">${ai.scoreText}</div><#else><div class="degraded">该板块暂未生成。</div></#if><#if ai?? && ai.profileText?? && ai.profileText != "${deg}"><div class="card text-justify" style="margin-top:10px;">${ai.profileText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">二、全年申请时间总览</div>
<div class="card text-justify">
9-12月：强基/综评准备，港澳申请中，专项资格预审；1-2月：强基准备，综评简章发布，港澳申请冲刺；3月：强基简章发布，综评报名开始；4月：强基网上报名，综评集中报名，专项资格审核；5月：强基/综评报名截止，专项资格公示；6月：各路径高考+校测/面试；7月：各路径陆续录取。
</div></div><div class="sec"><div class="sec-title">三、强基/综评/港澳/专项 各路径申请指南</div><#if ai?? && ai.policyText?? && ai.policyText != "${deg}"><div class="card text-justify">${ai.policyText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">四、组合策略推荐 + 时间分配原则</div><#if ai?? && ai.pathwayText?? && ai.pathwayText != "${deg}"><div class="card text-justify">${ai.pathwayText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">五、快速自查清单 + 常见问题</div>
<div class="card text-justify">
<b>强基计划</b>：已注册阳光高考网 / 已确定目标院校 / 已完成个人陈述 / 已报名 / 已提交材料。<br/>
<b>综合评价</b>：已确定目标院校2-4所 / 已注册报名系统 / 已完成个人陈述 / 已整理材料 / 已报名。<br/>
<b>港澳高校</b>：已确认截止日期 / 已准备语言成绩 / 已完成英文陈述 / 已准备推荐信 / 已申请。<br/>
<b>专项计划</b>：已确认资格 / 已申报 / 已提交材料 / 已确认审核通过。<br/>
<b>通用</b>：已关注官方平台 / 已标记截止时间 / 已备份电子材料。<br/>
<b>常见问题</b>：高三还没准备来得及吗？来得及，强基/综评/专项集中报名期在3-5月；成绩一般有必要报吗？综评对一本线边缘学生性价比最高；多条路径同时申请精力够吗？材料可复用、报名时间可错开，以1-2条为主；哪里获取准确信息？阳光高考网、各高校本科招生网、本省教育考试院官网。
</div></div><div class="sec"><div class="sec-title">六、家长行动清单</div><#if ai?? && ai.planText?? && ai.planText != "${deg}"><div class="card text-justify">${ai.planText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 多元升学 · 高三 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "dysx_pathway_interp", "outputKey": "pathwayText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_profile_analysis", "outputKey": "profileText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_score_analysis", "outputKey": "scoreText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_policy", "outputKey": "policyText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_plan", "outputKey": "planText", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),
('duoyuan_C4', '多元升学-测一测孩子适合哪条升学路径', 'MULTI', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"测一测 · 孩子适合哪条升学路径？"}</title><style>
  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:100%; background:#fff; }
  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .rh-title { color:#fff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .sec { margin-top:26px; page-break-inside:auto; }
  .sec-title { font-size:15px; font-weight:bold; color:#1f2937; padding-left:10px; border-left:4px solid #2563eb; }
  .sec-title2 { font-size:13px; font-weight:bold; color:#2563eb; margin-top:14px; }
  .card { border:1px solid #e5e9f0; border-radius:10px; padding:14px 16px; margin-top:10px; background:#fff; }
  .text-justify { text-align:justify; }
  .kv-table { width:100%; border-collapse:collapse; margin-top:10px; }
  .kv-table td { padding:8px 12px; border-bottom:1px solid #eef1f6; font-size:12px; }
  .kv-label { color:#6b7280; width:100px; }
  .kv-value { font-weight:bold; color:#1f2937; }
  .data-table { width:100%; border-collapse:collapse; margin-top:10px; }
  .data-table th { background:#f1f5f9; padding:8px 12px; text-align:left; font-size:12px; color:#475569; font-weight:bold; border-bottom:1px solid #e2e8f0; }
  .data-table td { padding:8px 12px; font-size:12px; border-bottom:1px solid #e2e8f0; color:#333; }
  .tag { display:inline-block; font-size:11px; color:#2563eb; background:#eff6ff; border-radius:4px; padding:2px 10px; margin:6px 6px 0 0; }
  .note-box { margin-top:10px; background:#eff6ff; border-radius:8px; padding:8px 12px; font-size:11px; color:#3b6fd4; }
  .degraded { background:#fff7ed; border:1px solid #fdba74; border-radius:8px; padding:12px 14px; margin-top:10px; font-size:12px; color:#c2410c; }
  .hl-blue { color:#2563eb; font-weight:bold; }
  .footer-note { margin-top:30px; text-align:center; color:#9ca3af; font-size:10px; border-top:1px solid #eef1f6; padding-top:12px; }
</style></head><body><div class="page"><div class="report-header">
  <div class="rh-title">${reportTitle!"测一测 · 孩子适合哪条升学路径？"}</div>
  <div class="rh-sub">点点升学 · 多元升学 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
</div>
<#assign deg = "__AGENT_DEGRADED__"><div class="sec"><div class="sec-title">学生基本信息</div>
<div class="card"><table class="kv-table">
<tr><td class="kv-label">姓名</td><td class="kv-value">${(student.name)!"-"}</td>
    <td class="kv-label">地区</td><td class="kv-value">${(student.enrollArea)!"-"}</td></tr>
<tr><td class="kv-label">年级</td><td class="kv-value">${(student.grade)!"-"}</td>
    <td class="kv-label">学校</td><td class="kv-value">${(student.highSchoolName)!"-"}</td></tr>
<tr><td class="kv-label">当前选科</td><td class="kv-value" colspan="3">${(student.primarySubject)!"-"}<#if (student.secondarySubject)?? && student.secondarySubject != "">+${student.secondarySubject}</#if></td></tr>
<tr><td class="kv-label">总分</td><td class="kv-value">${(student.totalScore)!"-"}</td>
    <td class="kv-label">班级/年级排名</td><td class="kv-value">${(student.classRank)!"-"} / ${(student.gradeRank)!"-"}</td></tr>
</table>
<#if !(student.primarySubject??) || student.primarySubject == ""><div class="note-box">暂无选科数据，本报告仅供参考。</div></#if>
</div></div><div class="sec"><div class="sec-title">一、测评结果</div>
<#if dysx?? && (dysx.recommendedPathway)??>
<div class="card">
  <#if dysx.recommendedPathway??><div class="note-box"><span class="hl-blue">推荐路径 1：${dysx.recommendedPathway}</span></div></#if>
  <#if dysx.matchDegree??><span class="tag">匹配度 ${dysx.matchDegree}</span></#if>
  <#if dysx.recommendationEvaluation??><div class="note-box">${dysx.recommendationEvaluation}</div></#if>
  <#if dysx.assessedAt??><div class="note-box">本测评基于 ${dysx.assessedAt} 时点的评估数据。</div></#if>
</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">二、个人画像分析</div><#if ai?? && ai.profileText?? && ai.profileText != "${deg}"><div class="card text-justify">${ai.profileText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">三、逐条解读（为什么适合/匹配点/注意事项）</div><#if ai?? && ai.pathwayText?? && ai.pathwayText != "${deg}"><div class="card text-justify">${ai.pathwayText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">四、路径对比</div><div class="degraded">该板块暂未生成。</div></div><div class="sec"><div class="sec-title">五、下一步行动建议（按当前年级）</div><#if ai?? && ai.planText?? && ai.planText != "${deg}"><div class="card text-justify">${ai.planText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 多元升学 · 测评 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "dysx_pathway_interp", "outputKey": "pathwayText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_profile_analysis", "outputKey": "profileText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "dysx_plan", "outputKey": "planText", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}');
