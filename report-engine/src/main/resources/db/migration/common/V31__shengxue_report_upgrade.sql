-- V31: 升学评估报告模板接入（A2/G1/G2/G3）
-- 依据: 《升学评估接入模板引擎-实施计划》TASK-204
-- 结构: 模板表加 agent_config 列 + 4 份 FreeMarker html + agent_config + data_source_config + 状态
-- 说明: version 列复用现有 varchar(20)，存 '1.0'；A2/G1/G2/G3 为全新 INSERT（当前库无这些模板码）。
-- 回滚: 见 V31_rollback.sql；备份见 V31_backup.sql。

-- 1) 模板表加 agent_config 列（幂等：已存在则跳过）
SET @has_agent_config = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 't_report_template' AND COLUMN_NAME = 'agent_config'
);
SET @ddl = IF(@has_agent_config = 0,
  'ALTER TABLE t_report_template ADD COLUMN agent_config JSON NULL COMMENT ''Agent编排配置(GenericAgentOrchestrator)''',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2) 公共 CSS + 报告头（深蓝头卡片式，对齐 zhiyuan_E1 风格，精简版）
SET @css = '<style>
  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:100%; background:#fff; }
  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .rh-title { color:#fff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .sec { margin-top:26px; }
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
</style>';

SET @header = '<div class="report-header">
  <div class="rh-title">${reportTitle!"升学评估报告"}</div>
  <div class="rh-sub">点点升学 · 升学评估 | ${(student.enrollArea)!"-"} · ${(student.grade)!"-"}</div>
</div>';

-- 3) 通用正文（4 模板共用；各板块按 ${ai.xxx??} 判空，缺 agent 输出自然隐藏）
SET @body = '
<#assign deg = "__AGENT_DEGRADED__">

<!-- 学生信息 -->
<div class="sec"><div class="sec-title">学生信息</div>
<div class="card"><table class="kv-table">
<tr><td class="kv-label">姓名</td><td class="kv-value">${(student.name)!"-"}</td>
    <td class="kv-label">地区</td><td class="kv-value">${(student.enrollArea)!"-"}</td></tr>
<tr><td class="kv-label">年级</td><td class="kv-value">${(student.grade)!"-"}</td>
    <td class="kv-label">学校</td><td class="kv-value">${(student.highSchoolName)!"-"}</td></tr>
<tr><td class="kv-label">选科</td><td class="kv-value" colspan="3">${(student.primarySubject)!"-"}<#if (student.secondarySubject)?? && student.secondarySubject != "">+${student.secondarySubject}</#if></td></tr>
<tr><td class="kv-label">总分</td><td class="kv-value">${(student.totalScore)!"-"}</td>
    <td class="kv-label">班级/年级排名</td><td class="kv-value">${(student.classRank)!"-"} / ${(student.gradeRank)!"-"}</td></tr>
</table></div></div>

<!-- 院校定位（依赖 sxpg 快照 或 ai.positioningText） -->
<#if sxpg?? && (sxpg.currentLevel)??>
<div class="sec"><div class="sec-title">院校定位</div>
<div class="card">
  <#if sxpg.currentLevel??><span class="tag">当前层级 ${sxpg.currentLevel} ${sxpg.currentLevelName!"-"}</span></#if>
  <#if sxpg.nextLevel??><span class="tag">下一层级 ${sxpg.nextLevel} ${sxpg.nextLevelName!"-"}</span></#if>
  <#if sxpg.defeatedProvincialPercent??><span class="tag">预计击败全省 ${sxpg.defeatedProvincialPercent}% 考生</span></#if>
  <#if sxpg.recommendedSchools?? && sxpg.recommendedSchools?is_sequence>
    <#list sxpg.recommendedSchools as s><span class="tag" style="background:#ecfdf5;color:#059669;">推荐 ${s}</span></#list>
  </#if>
  <#if sxpg.positionedAt??><div class="note-box">本定位基于 ${sxpg.positionedAt} 时点的评估数据。</div></#if>
</div></div>
<#elseif ai?? && ai.positioningText??>
  <div class="sec"><div class="sec-title">院校定位</div>
  <#if ai.positioningText == deg><div class="degraded">该板块暂未生成。</div>
  <#else><div class="card text-justify">${ai.positioningText}</div></#if></div>
</#if>

<!-- 成绩分析 -->
<div class="sec"><div class="sec-title">成绩分析</div>
<#if ai?? && ai.scoreAnalysis?? && ai.scoreAnalysis != deg><div class="card text-justify">${ai.scoreAnalysis}</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div>

<!-- 政策解读 -->
<div class="sec"><div class="sec-title">政策解读</div>
<#if ai?? && ai.policy?? && ai.policy != deg><div class="card text-justify">${ai.policy}</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div>

<!-- 选科分析 / 选科策略前瞻（高一挂 sxpg_subject_preview 输出同键） -->
<div class="sec"><div class="sec-title">选科分析</div>
<#if ai?? && ai.subjectAnalysis?? && ai.subjectAnalysis != deg><div class="card text-justify">${ai.subjectAnalysis}</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div>

<!-- 院校推荐 -->
<div class="sec"><div class="sec-title">院校推荐</div>
<#if ai?? && ai.collegeRecommend?? && ai.collegeRecommend != deg><div class="card text-justify">${ai.collegeRecommend}</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div>

<!-- 升学建议 -->
<div class="sec"><div class="sec-title">升学建议</div>
<#if ai?? && ai.advice?? && ai.advice != deg><div class="card text-justify">${ai.advice}</div>
<#else><div class="degraded">该板块暂未生成。</div></#if></div>

<!-- 历史成绩 -->
<#if scores?? && scores?is_sequence && (scores?size gt 0)>
<div class="sec"><div class="sec-title">历史成绩</div>
<div class="card"><table class="data-table">
<tr><th>考试</th><th>总分</th><th>班级排名</th><th>年级排名</th></tr>
<#list scores as s><tr>
  <td>${s.examName!"-"}</td><td>${s.totalScore!"-"}</td>
  <td>${s.classRank!"-"}</td><td>${s.schoolRank!"-"}</td>
</tr></#list>
</table></div></div>
</#if>

<div class="footer-note">点点升学 · 升学评估报告 | 本报告基于历史数据与公开信息生成，仅供参考</div>
';

-- 4) 插入 4 个模板（html 共用 @header+@body）
INSERT IGNORE INTO t_report_template
  (template_code, template_name, category, html_content, version, status, version_gray_percent, agent_gray_percent, agent_config, data_source_config)
VALUES
('shengxue_A2', '升学评估-预测详细', 'EVALUATION',
 CONCAT('<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"升学评估报告"}</title>', @css, '</head><body><div class="page">', @header, @body, '</div></body></html>'),
 '1.0', 2, 100, 100,
 '{"orchestrator":"generic_parallel","agents":[
   {"agentCode":"sxpg_positioning","outputKey":"positioningText","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_score_analysis","outputKey":"scoreAnalysis","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_policy","outputKey":"policy","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_subject_analysis","outputKey":"subjectAnalysis","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_college_recommend","outputKey":"collegeRecommend","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_advice","outputKey":"advice","timeoutSeconds":45,"fallback":"MARKER"}
 ]}',
 '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),

('shengxue_G1', '升学评估-高一起始定位', 'EVALUATION',
 CONCAT('<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"升学评估报告"}</title>', @css, '</head><body><div class="page">', @header, @body, '</div></body></html>'),
 '1.0', 2, 100, 100,
 '{"orchestrator":"generic_parallel","agents":[
   {"agentCode":"sxpg_positioning","outputKey":"positioningText","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_score_analysis","outputKey":"scoreAnalysis","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_subject_preview","outputKey":"subjectAnalysis","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_policy","outputKey":"policy","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_advice","outputKey":"advice","timeoutSeconds":45,"fallback":"MARKER"}
 ]}',
 '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),

('shengxue_G2', '升学评估-高二选科竞争力', 'EVALUATION',
 CONCAT('<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"升学评估报告"}</title>', @css, '</head><body><div class="page">', @header, @body, '</div></body></html>'),
 '1.0', 2, 100, 100,
 '{"orchestrator":"generic_parallel","agents":[
   {"agentCode":"sxpg_positioning","outputKey":"positioningText","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_score_analysis","outputKey":"scoreAnalysis","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_policy","outputKey":"policy","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_subject_analysis","outputKey":"subjectAnalysis","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_college_recommend","outputKey":"collegeRecommend","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_advice","outputKey":"advice","timeoutSeconds":45,"fallback":"MARKER"}
 ]}',
 '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}'),

('shengxue_G3', '升学评估-高三模考冲稳保', 'EVALUATION',
 CONCAT('<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"升学评估报告"}</title>', @css, '</head><body><div class="page">', @header, @body, '</div></body></html>'),
 '1.0', 2, 100, 100,
 '{"orchestrator":"generic_parallel","agents":[
   {"agentCode":"sxpg_positioning","outputKey":"positioningText","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_score_analysis","outputKey":"scoreAnalysis","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_policy","outputKey":"policy","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_subject_analysis","outputKey":"subjectAnalysis","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_college_recommend","outputKey":"collegeRecommend","timeoutSeconds":45,"fallback":"MARKER"},
   {"agentCode":"sxpg_advice","outputKey":"advice","timeoutSeconds":45,"fallback":"MARKER"}
 ]}',
  '{"sources":[{"type":"BUILTIN","function":"getCurrentDate","resultKey":"generateDate"}]}');

-- 5) 幂等刷新已存在模板的 html_content（INSERT IGNORE 在模板已存在时不更新，此处强制刷新）
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><title>${reportTitle!"升学评估报告"}</title>', @css, '</head><body><div class="page">', @header, @body, '</div></body></html>'
) WHERE template_code IN ('shengxue_A2', 'shengxue_G1', 'shengxue_G2', 'shengxue_G3');
