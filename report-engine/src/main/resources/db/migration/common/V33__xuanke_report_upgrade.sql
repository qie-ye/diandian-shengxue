-- V33: 选科沙盘 4 份报告模板接入（B1/B2 线上不存在按新建处理 + B3/B4 新建）
-- 板块清单依据产品《选科沙盘.txt》+ 线上 gk_helper_questions 标题（TASK-001 已核对）
-- 回滚: V33_rollback.sql；备份: V33_backup.sql

INSERT INTO t_report_template
  (template_code, template_name, category, html_content, version, status, version_gray_percent, agent_gray_percent, agent_config, data_source_config)
VALUES
('xuanke_B1', '选科沙盘-高一上选科准备与潜力评估', 'SUBJECT', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"高一上选科准备与潜力评估报告"}</title><style>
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
  <div class="rh-title">${reportTitle!"高一上 · 选科准备与潜力评估报告"}</div>
  <div class="rh-sub">点点升学 · 选科沙盘 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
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
</div></div><div class="sec"><div class="sec-title">一、学科能力评估</div><#if ai?? && ai.abilityText?? && ai.abilityText != "${deg}"><div class="card text-justify">${ai.abilityText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">二、选科组合推荐与专业覆盖率</div><div class="sec"><div class="sec-title">选科沙盘预测结果</div>
<#if xkpt?? && (xkpt.recommendedCombination)??>
<div class="card">
  <#if xkpt.recommendedCombination??><span class="tag">推荐组合 ${xkpt.recommendedCombination}</span></#if>
  <#if xkpt.majorCoverage??><span class="tag">专业覆盖率 ${xkpt.majorCoverage}%</span></#if>
  <#if xkpt.subjectType??><span class="tag">所属类型 ${xkpt.subjectType}</span></#if>
  <#if xkpt.advantageousMajorDirections??><span class="tag">优势专业方向 ${xkpt.advantageousMajorDirections}</span></#if>
  <#if xkpt.assessedAt??><div class="note-box">本预测基于 ${xkpt.assessedAt} 时点的评估数据。</div></#if>
</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">2.1 组合推荐解读</div><#if ai?? && ai.combinationText?? && ai.combinationText != "${deg}"><div class="card text-justify">${ai.combinationText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div></div><div class="sec"><div class="sec-title">三、优势与挑战分析</div><#if ai?? && ai.combinationText?? && ai.combinationText != "${deg}"><div class="card text-justify">${ai.combinationText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">四、高一下学期前行动建议</div><#if ai?? && ai.advice?? && ai.advice != "${deg}"><div class="card text-justify">${ai.advice}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 选科沙盘 · 高一上 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "xkpt_ability_assess", "outputKey": "abilityText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xkpt_combination_recommend", "outputKey": "combinationText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xkpt_advice", "outputKey": "advice", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),
('xuanke_B2', '选科沙盘-高一下选科决策模拟沙盘', 'SUBJECT', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"高一下选科决策模拟沙盘报告"}</title><style>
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
  <div class="rh-title">${reportTitle!"高一下 · 选科决策模拟沙盘报告"}</div>
  <div class="rh-sub">点点升学 · 选科沙盘 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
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
</div></div><div class="sec"><div class="sec-title">选科沙盘预测结果</div>
<#if xkpt?? && (xkpt.recommendedCombination)??>
<div class="card">
  <#if xkpt.recommendedCombination??><span class="tag">推荐组合 ${xkpt.recommendedCombination}</span></#if>
  <#if xkpt.majorCoverage??><span class="tag">专业覆盖率 ${xkpt.majorCoverage}%</span></#if>
  <#if xkpt.subjectType??><span class="tag">所属类型 ${xkpt.subjectType}</span></#if>
  <#if xkpt.advantageousMajorDirections??><span class="tag">优势专业方向 ${xkpt.advantageousMajorDirections}</span></#if>
  <#if xkpt.assessedAt??><div class="note-box">本预测基于 ${xkpt.assessedAt} 时点的评估数据。</div></#if>
</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">一、备选选科组合多维对比</div><#if ai?? && ai.compareText?? && ai.compareText != "${deg}"><div class="card text-justify">${ai.compareText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">二、物理 vs 历史 深度分析</div><#if ai?? && ai.compareText?? && ai.compareText != "${deg}"><div class="card text-justify">${ai.compareText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">三、再选科目权衡与沙盘模拟</div><#if ai?? && ai.compareText?? && ai.compareText != "${deg}"><div class="card text-justify">${ai.compareText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">四、最终决策建议</div><#if ai?? && ai.advice?? && ai.advice != "${deg}"><div class="card text-justify">${ai.advice}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 选科沙盘 · 高一下 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "xkpt_combination_compare", "outputKey": "compareText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xkpt_advice", "outputKey": "advice", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),
('xuanke_B3', '选科沙盘-高二选科决策后验证', 'SUBJECT', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"高二选科决策后验证报告"}</title><style>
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
  <div class="rh-title">${reportTitle!"高二 · 选科决策后验证报告"}</div>
  <div class="rh-sub">点点升学 · 选科沙盘 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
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
</div></div><div class="sec"><div class="sec-title">选科沙盘预测结果</div>
<#if xkpt?? && (xkpt.recommendedCombination)??>
<div class="card">
  <#if xkpt.recommendedCombination??><span class="tag">推荐组合 ${xkpt.recommendedCombination}</span></#if>
  <#if xkpt.majorCoverage??><span class="tag">专业覆盖率 ${xkpt.majorCoverage}%</span></#if>
  <#if xkpt.subjectType??><span class="tag">所属类型 ${xkpt.subjectType}</span></#if>
  <#if xkpt.advantageousMajorDirections??><span class="tag">优势专业方向 ${xkpt.advantageousMajorDirections}</span></#if>
  <#if xkpt.assessedAt??><div class="note-box">本预测基于 ${xkpt.assessedAt} 时点的评估数据。</div></#if>
</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">一、选科决策回顾</div><#if ai?? && ai.verifyText?? && ai.verifyText != "${deg}"><div class="card text-justify">${ai.verifyText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">二、后效验证与问题诊断</div><#if ai?? && ai.verifyText?? && ai.verifyText != "${deg}"><div class="card text-justify">${ai.verifyText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">三、调整与优化建议</div><#if ai?? && ai.verifyText?? && ai.verifyText != "${deg}"><div class="card text-justify">${ai.verifyText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">四、未来学习规划</div><#if ai?? && ai.advice?? && ai.advice != "${deg}"><div class="card text-justify">${ai.advice}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 选科沙盘 · 高二 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "xkpt_post_verify", "outputKey": "verifyText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xkpt_advice", "outputKey": "advice", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),
('xuanke_B4', '选科沙盘-测一测最优选科组合', 'SUBJECT', '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"测一测，你的最优选科组合？"}</title><style>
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
  <div class="rh-title">${reportTitle!"测一测 · 你的最优选科组合？"}</div>
  <div class="rh-sub">点点升学 · 选科沙盘 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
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
</div></div><div class="sec"><div class="sec-title">一、测评结果</div><div class="sec"><div class="sec-title">选科沙盘预测结果</div>
<#if xkpt?? && (xkpt.recommendedCombination)??>
<div class="card">
  <#if xkpt.recommendedCombination??><span class="tag">推荐组合 ${xkpt.recommendedCombination}</span></#if>
  <#if xkpt.majorCoverage??><span class="tag">专业覆盖率 ${xkpt.majorCoverage}%</span></#if>
  <#if xkpt.subjectType??><span class="tag">所属类型 ${xkpt.subjectType}</span></#if>
  <#if xkpt.advantageousMajorDirections??><span class="tag">优势专业方向 ${xkpt.advantageousMajorDirections}</span></#if>
  <#if xkpt.assessedAt??><div class="note-box">本预测基于 ${xkpt.assessedAt} 时点的评估数据。</div></#if>
</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">1.1 推荐组合与匹配度</div><#if ai?? && ai.combinationText?? && ai.combinationText != "${deg}"><div class="card text-justify">${ai.combinationText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div></div><div class="sec"><div class="sec-title">二、逐条解读</div><#if ai?? && ai.combinationText?? && ai.combinationText != "${deg}"><div class="card text-justify">${ai.combinationText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">三、物理 vs 历史 选择建议</div><#if ai?? && ai.abilityText?? && ai.abilityText != "${deg}"><div class="card text-justify">${ai.abilityText}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><div class="sec"><div class="sec-title">四、下一步行动建议</div><#if ai?? && ai.advice?? && ai.advice != "${deg}"><div class="card text-justify">${ai.advice}</div><#else><div class="degraded">该板块暂未生成。</div></#if></div><#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if><div class="footer-note">点点升学 · 选科沙盘 · 测评 | 本报告基于历史数据与公开信息生成，仅供参考</div></div></body></html>', '1.0', 2, 100, 100, '{"orchestrator": "generic_parallel", "agents": [{"agentCode": "xkpt_ability_assess", "outputKey": "abilityText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xkpt_combination_recommend", "outputKey": "combinationText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xkpt_advice", "outputKey": "advice", "timeoutSeconds": 45, "fallback": "MARKER"}]}', '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}');
