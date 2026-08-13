-- V35: 学情诊断 4 份报告模板接入（xueqing_D1/D2/D3/D4 新建）
-- 板块清单依据产品《学情诊断.txt》（2026-08-13 定版，4 份）+ 线上 gk_helper_questions（TASK-001 已核对，13/19/20/2175 一一对应）
-- reportId 映射: 13->xueqing_D1(高一·学业适应性诊断) / 19->xueqing_D2(高二·目标差距诊断) / 20->xueqing_D3(高三·冲刺提分方案) / 2175->xueqing_D4(测一测·短板学科诊断)
-- agent_config 双向核对（outputKey 全集 = 模板渲染 ai.* 变量全集）：
--   D1: scoreText + diagnosisText + improveText + planText（4）
--   D2: scoreText + gapText + improveText + planText（4）
--   D3: scoreText + improveText + planText（3）
--   D4: scoreText + weaknessText + improveText + majorText + planText（5，v1.2 短板定位 + 产品拍板加 xqzd_improve）
-- 回滚: V35_rollback.sql；备份: V35_backup.sql
-- 注意: 线上 t_report_template 无 xueqing_*（2026-08-12 已核），纯 INSERT；Flyway 自动配置不生效，须手工执行 + 手工写 flyway history

INSERT INTO t_report_template
  (template_code, template_name, category, html_content, version, status, version_gray_percent, agent_gray_percent, agent_config, data_source_config)
VALUES
('xueqing_D1', '学情诊断-高一学业适应性诊断报告', 'XQZD', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"高一 · 学业适应性诊断报告"}</title><style>
  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:100%; background:#fff; }
  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .rh-title { color:#fff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .sec { margin-top:26px; page-break-inside:auto; }
  .sec-title { font-size:15px; font-weight:bold; color:#1f2937; padding-left:10px; border-left:4px solid #2563eb; }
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
  .footer-note { margin-top:30px; text-align:center; color:#9ca3af; font-size:10px; border-top:1px solid #eef1f6; padding-top:12px; }
</style></head><body><div class="page"><div class="report-header">
  <div class="rh-title">${reportTitle!"高一 · 学业适应性诊断报告"}</div>
  <div class="rh-sub">点点升学 · 学情诊断 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
</div>
<#assign deg = "__AGENT_DEGRADED__"><div class="sec"><div class="sec-title">学生基本信息</div>
<div class="card"><table class="kv-table">
<tr><td class="kv-label">姓名</td><td class="kv-value">${(student.name)!"-"}</td>
    <td class="kv-label">地区</td><td class="kv-value">${(student.enrollArea)!"-"}</td></tr>
<tr><td class="kv-label">年级</td><td class="kv-value">${(student.grade)!"-"}</td>
    <td class="kv-label">学校</td><td class="kv-value">${(student.highSchoolName)!"-"}</td></tr>
<tr><td class="kv-label">高中档位</td><td class="kv-value">${(student.gradeLevel)!"-"}</td>
    <td class="kv-label">家长规划能力</td><td class="kv-value">${(student.parentAbility)!"-"}</td></tr>
<tr><td class="kv-label">当前选科</td><td class="kv-value" colspan="3">${(student.primarySubject)!"-"}<#if (student.secondarySubject)?? && student.secondarySubject != "">+${student.secondarySubject}</#if></td></tr>
<tr><td class="kv-label">总分</td><td class="kv-value">${(student.totalScore)!"-"}</td>
    <td class="kv-label">班级/年级排名</td><td class="kv-value">${(student.classRank)!"-"} / ${(student.gradeRank)!"-"}</td></tr>
</table>
<#if (student.mainDifficulty)?? && student.mainDifficulty != ""><div class="note-box">学生主要困扰：${student.mainDifficulty}</div></#if>
<#if !(student.primarySubject??) || student.primarySubject == ""><div class="note-box">暂无选科数据，本报告仅供参考。</div></#if>
</div></div><div class="sec"><div class="sec-title">一、学业现状分析</div><#if ai?? && ai.scoreText?? && ai.scoreText != "${deg}"><div class="card text-justify">${ai.scoreText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">二、学情诊断</div><#if ai?? && ai.diagnosisText?? && ai.diagnosisText != "${deg}"><div class="card text-justify">${ai.diagnosisText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">三、提升策略</div><#if ai?? && ai.improveText?? && ai.improveText != "${deg}"><div class="card text-justify">${ai.improveText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">四、行动建议 + 家长指南</div><#if ai?? && ai.planText?? && ai.planText != "${deg}"><div class="card text-justify">${ai.planText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div>
<#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>考试日期</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.examDate!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 学情诊断 · 高一 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "xqzd_score_analysis", "outputKey": "scoreText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_diagnosis", "outputKey": "diagnosisText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_improve", "outputKey": "improveText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_plan", "outputKey": "planText", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),
('xueqing_D2', '学情诊断-高二学业目标差距诊断报告', 'XQZD', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"高二 · 学业目标差距诊断报告"}</title><style>
  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:100%; background:#fff; }
  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .rh-title { color:#fff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .sec { margin-top:26px; page-break-inside:auto; }
  .sec-title { font-size:15px; font-weight:bold; color:#1f2937; padding-left:10px; border-left:4px solid #2563eb; }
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
  .footer-note { margin-top:30px; text-align:center; color:#9ca3af; font-size:10px; border-top:1px solid #eef1f6; padding-top:12px; }
</style></head><body><div class="page"><div class="report-header">
  <div class="rh-title">${reportTitle!"高二 · 学业目标差距诊断报告"}</div>
  <div class="rh-sub">点点升学 · 学情诊断 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
</div>
<#assign deg = "__AGENT_DEGRADED__"><div class="sec"><div class="sec-title">学生基本信息</div>
<div class="card"><table class="kv-table">
<tr><td class="kv-label">姓名</td><td class="kv-value">${(student.name)!"-"}</td>
    <td class="kv-label">地区</td><td class="kv-value">${(student.enrollArea)!"-"}</td></tr>
<tr><td class="kv-label">年级</td><td class="kv-value">${(student.grade)!"-"}</td>
    <td class="kv-label">学校</td><td class="kv-value">${(student.highSchoolName)!"-"}</td></tr>
<tr><td class="kv-label">高中档位</td><td class="kv-value">${(student.gradeLevel)!"-"}</td>
    <td class="kv-label">家长规划能力</td><td class="kv-value">${(student.parentAbility)!"-"}</td></tr>
<tr><td class="kv-label">当前选科</td><td class="kv-value" colspan="3">${(student.primarySubject)!"-"}<#if (student.secondarySubject)?? && student.secondarySubject != "">+${student.secondarySubject}</#if></td></tr>
<tr><td class="kv-label">总分</td><td class="kv-value">${(student.totalScore)!"-"}</td>
    <td class="kv-label">班级/年级排名</td><td class="kv-value">${(student.classRank)!"-"} / ${(student.gradeRank)!"-"}</td></tr>
</table>
<#if (student.mainDifficulty)?? && student.mainDifficulty != ""><div class="note-box">学生主要困扰：${student.mainDifficulty}</div></#if>
<#if !(student.primarySubject??) || student.primarySubject == ""><div class="note-box">暂无选科数据，本报告仅供参考。</div></#if>
</div></div><div class="sec"><div class="sec-title">一、成绩与学科分析</div><#if ai?? && ai.scoreText?? && ai.scoreText != "${deg}"><div class="card text-justify">${ai.scoreText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">二、目标差距分析</div><#if ai?? && ai.gapText?? && ai.gapText != "${deg}"><div class="card text-justify">${ai.gapText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">三、提升策略</div><#if ai?? && ai.improveText?? && ai.improveText != "${deg}"><div class="card text-justify">${ai.improveText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">四、行动建议 + 下一步清单</div><#if ai?? && ai.planText?? && ai.planText != "${deg}"><div class="card text-justify">${ai.planText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div>
<#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>考试日期</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.examDate!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 学情诊断 · 高二 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "xqzd_score_analysis", "outputKey": "scoreText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_gap", "outputKey": "gapText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_improve", "outputKey": "improveText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_plan", "outputKey": "planText", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),
('xueqing_D3', '学情诊断-高三冲刺阶段精准提分方案', 'XQZD', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"高三 · 冲刺阶段精准提分方案"}</title><style>
  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:100%; background:#fff; }
  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .rh-title { color:#fff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .sec { margin-top:26px; page-break-inside:auto; }
  .sec-title { font-size:15px; font-weight:bold; color:#1f2937; padding-left:10px; border-left:4px solid #2563eb; }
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
  .footer-note { margin-top:30px; text-align:center; color:#9ca3af; font-size:10px; border-top:1px solid #eef1f6; padding-top:12px; }
</style></head><body><div class="page"><div class="report-header">
  <div class="rh-title">${reportTitle!"高三 · 冲刺阶段精准提分方案"}</div>
  <div class="rh-sub">点点升学 · 学情诊断 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
</div>
<#assign deg = "__AGENT_DEGRADED__"><div class="sec"><div class="sec-title">学生基本信息</div>
<div class="card"><table class="kv-table">
<tr><td class="kv-label">姓名</td><td class="kv-value">${(student.name)!"-"}</td>
    <td class="kv-label">地区</td><td class="kv-value">${(student.enrollArea)!"-"}</td></tr>
<tr><td class="kv-label">年级</td><td class="kv-value">${(student.grade)!"-"}</td>
    <td class="kv-label">学校</td><td class="kv-value">${(student.highSchoolName)!"-"}</td></tr>
<tr><td class="kv-label">高中档位</td><td class="kv-value">${(student.gradeLevel)!"-"}</td>
    <td class="kv-label">家长规划能力</td><td class="kv-value">${(student.parentAbility)!"-"}</td></tr>
<tr><td class="kv-label">当前选科</td><td class="kv-value" colspan="3">${(student.primarySubject)!"-"}<#if (student.secondarySubject)?? && student.secondarySubject != "">+${student.secondarySubject}</#if></td></tr>
<tr><td class="kv-label">总分</td><td class="kv-value">${(student.totalScore)!"-"}</td>
    <td class="kv-label">班级/年级排名</td><td class="kv-value">${(student.classRank)!"-"} / ${(student.gradeRank)!"-"}</td></tr>
</table>
<#if (student.mainDifficulty)?? && student.mainDifficulty != ""><div class="note-box">学生主要困扰：${student.mainDifficulty}</div></#if>
<#if !(student.primarySubject??) || student.primarySubject == ""><div class="note-box">暂无选科数据，本报告仅供参考。</div></#if>
</div></div><div class="sec"><div class="sec-title">一、成绩与学科分析（冲刺前现状）</div><#if ai?? && ai.scoreText?? && ai.scoreText != "${deg}"><div class="card text-justify">${ai.scoreText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">二、冲刺提分方案</div><#if ai?? && ai.improveText?? && ai.improveText != "${deg}"><div class="card text-justify">${ai.improveText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">三、行动建议 + 冲刺清单</div><#if ai?? && ai.planText?? && ai.planText != "${deg}"><div class="card text-justify">${ai.planText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div>
<#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>考试日期</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.examDate!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 学情诊断 · 高三 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "xqzd_score_analysis", "outputKey": "scoreText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_improve", "outputKey": "improveText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_plan", "outputKey": "planText", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),
('xueqing_D4', '学情诊断-测一测哪科拖了孩子后腿', 'XQZD', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"测一测 · 哪科拖了孩子后腿？"}</title><style>
  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:100%; background:#fff; }
  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .rh-title { color:#fff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .sec { margin-top:26px; page-break-inside:auto; }
  .sec-title { font-size:15px; font-weight:bold; color:#1f2937; padding-left:10px; border-left:4px solid #2563eb; }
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
  .footer-note { margin-top:30px; text-align:center; color:#9ca3af; font-size:10px; border-top:1px solid #eef1f6; padding-top:12px; }
</style></head><body><div class="page"><div class="report-header">
  <div class="rh-title">${reportTitle!"测一测 · 哪科拖了孩子后腿？"}</div>
  <div class="rh-sub">点点升学 · 学情诊断 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
</div>
<#assign deg = "__AGENT_DEGRADED__"><div class="sec"><div class="sec-title">学生基本信息</div>
<div class="card"><table class="kv-table">
<tr><td class="kv-label">姓名</td><td class="kv-value">${(student.name)!"-"}</td>
    <td class="kv-label">地区</td><td class="kv-value">${(student.enrollArea)!"-"}</td></tr>
<tr><td class="kv-label">年级</td><td class="kv-value">${(student.grade)!"-"}</td>
    <td class="kv-label">学校</td><td class="kv-value">${(student.highSchoolName)!"-"}</td></tr>
<tr><td class="kv-label">高中档位</td><td class="kv-value">${(student.gradeLevel)!"-"}</td>
    <td class="kv-label">家长规划能力</td><td class="kv-value">${(student.parentAbility)!"-"}</td></tr>
<tr><td class="kv-label">当前选科</td><td class="kv-value" colspan="3">${(student.primarySubject)!"-"}<#if (student.secondarySubject)?? && student.secondarySubject != "">+${student.secondarySubject}</#if></td></tr>
<tr><td class="kv-label">总分</td><td class="kv-value">${(student.totalScore)!"-"}</td>
    <td class="kv-label">班级/年级排名</td><td class="kv-value">${(student.classRank)!"-"} / ${(student.gradeRank)!"-"}</td></tr>
</table>
<#if (student.mainDifficulty)?? && student.mainDifficulty != ""><div class="note-box">学生主要困扰：${student.mainDifficulty}</div></#if>
<#if !(student.primarySubject??) || student.primarySubject == ""><div class="note-box">暂无选科数据，本报告仅供参考。</div></#if>
</div></div><div class="sec"><div class="sec-title">一、学业现状分析</div><#if ai?? && ai.scoreText?? && ai.scoreText != "${deg}"><div class="card text-justify">${ai.scoreText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">二、短板诊断结论</div><#if ai?? && ai.weaknessText?? && ai.weaknessText != "${deg}"><div class="card text-justify">${ai.weaknessText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">三、学科问题深度诊断</div><#if ai?? && ai.weaknessText?? && ai.weaknessText != "${deg}"><div class="card text-justify">${ai.weaknessText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div>
<#if xqzd?? && ((xqzd.beatPeerPercent)?? || (xqzd.assessedAt)??)>
<div class="sec"><div class="sec-title">击败率佐证</div>
<div class="card">
  <#if xqzd.beatPeerPercent??><span class="tag">击败率 ${xqzd.beatPeerPercent}</span></#if>
  <#if xqzd.assessedAt??><div class="note-box">本诊断基于 ${xqzd.assessedAt} 时点的评估数据。</div></#if>
</div></div>
</#if><div class="sec"><div class="sec-title">四、精准提分建议</div><#if ai?? && ai.improveText?? && ai.improveText != "${deg}"><div class="card text-justify">${ai.improveText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">五、专业方向建议</div><#if ai?? && ai.majorText?? && ai.majorText != "${deg}"><div class="card text-justify">${ai.majorText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">六、家长辅助建议 + 下一步行动清单</div><#if ai?? && ai.planText?? && ai.planText != "${deg}"><div class="card text-justify">${ai.planText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div>
<#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>考试日期</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.examDate!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 学情诊断 · 测一测 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "xqzd_score_analysis", "outputKey": "scoreText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_weakness", "outputKey": "weaknessText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_improve", "outputKey": "improveText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_major", "outputKey": "majorText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_plan", "outputKey": "planText", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}');
