-- V76: shengxue_G1 2.6 兴趣密码改为前端霍兰德 hollandCode + 静态 RIASEC 映射
-- 背景: 用户拍板 ① 兴趣密码应放前端拿的霍兰德六型结果（非 AI 编的 ai.reportData.interest）；
--       ② 霍兰德六型释义是标准固定的，用静态 RIASEC 映射（主导=第1码、次导=第2码）。
--       前端升学评估链路已改：submitEngineShengxue 传 interest.hollandCode（V-index3.js/buildSxpgSnapshot）。
-- 实现: 2.6 改读 interest.hollandCode（如 "RIA"），静态映射 R/I/A/S/E/C：
--       R 现实型(动手实操/工具机械)、I 研究型(探索分析/钻研)、A 艺术型(创造表达/审美)、
--       S 社会型(助人交往/沟通)、E 企业型(领导说服/经营)、C 常规型(条理执行/细致)。
--       主导=第1码、次导=第2码；无 hollandCode 时显示"暂无兴趣测评数据"。
-- 幂等: 精确 REPLACE 2.6 整块（旧: ai.reportData.interest）。
-- 回滚: V76_rollback.sql（从 report_template_backup_v76 恢复全文 + 版本号）。

-- 0) 备份
CREATE TABLE IF NOT EXISTS report_template_backup_v76 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V76 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v76 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v76 b WHERE b.template_code = t_report_template.template_code);

UPDATE t_report_template
SET version = '2.6'
WHERE template_code = 'shengxue_G1';

-- 1) 2.6 兴趣密码：改读前端 interest.hollandCode（静态 RIASEC）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '<#-- 2.6 兴趣测评 -->
<#if ai.reportData.interest??>
<div class="card"><div class="card-header"><div><div class="card-title">孩子的兴趣密码是什么？</div><div class="card-sub">霍兰德六型测评结果</div></div><span class="tag tag-info">已解锁</span></div>
<div class="insight-list">
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg></div><div class="insight-body"><div class="insight-label">主导型</div><div class="insight-value">${(ai.reportData.interest.main)!"-"}</div><div class="insight-note">${(ai.reportData.interest.mainDesc)!"-"}</div></div></div>
<div class="insight-item"><div class="insight-icon info"><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg></div><div class="insight-body"><div class="insight-label">次导型</div><div class="insight-value">${(ai.reportData.interest.sub)!"-"}</div><div class="insight-note">${(ai.reportData.interest.subDesc)!"-"}</div></div></div>
</div></div>
</#if>',
  '<#-- 2.6 兴趣测评：前端霍兰德 hollandCode → 静态 RIASEC -->
<#assign hCode=""><#if interest?? && interest.hollandCode??><#assign hCode=interest.hollandCode></#if>
<#assign riasecMap={
  "R":"现实型|动手实操、工具机械、户外活动",
  "I":"研究型|探索分析、钻研难题、独立思考",
  "A":"艺术型|创造表达、审美想象、自由创作",
  "S":"社会型|助人交往、沟通理解、团队协作",
  "E":"企业型|领导说服、经营策划、目标导向",
  "C":"常规型|条理执行、细致规范、秩序井然"
}>
<#if hCode?has_content>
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
</#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%ai.reportData.interest??%';