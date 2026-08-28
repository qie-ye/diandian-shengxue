-- V102: shengxue_G1「新高考怎么考、怎么招」折叠修复 + 省份规则 AI 解读 + 按省份取数
-- 依据: 用户拍板 ——
--  ① 2.5 折叠卡片点击展开应展示报告页省份的考试模式与投档规则（V84 折叠交互在此环境未生效：无 D1COLLAPSE JS、
--     「点击展开」提示与省份前缀，折叠详情恒 max-height:0 打不开，视为"忘记做"）；
--  ② 展开内容改为"AI 基于省份规则解读"（ruleNote）+ 保留原始规则表兜底；
--  ③ 规则取数：新增 province_rule 数据源（dataView=province_rule，按报告页省份查，与 province_control 一致），
--     模板优先读 student.provinceRule（Java 已注入：province_rule 数据源 → score_rank.provinceRule 兜底）。
-- 幂等: 精确 REPLACE + 存在性守卫（collapse-hint / D1COLLAPSE / province_rule / 至少输出 4 条→v9 规则）。
-- 回滚: V102_rollback.sql（从 report_template_backup_v102 恢复模板全文/数据源配置；提示词从 v8 版本表恢复 + 删 v9）。

-- 0) 备份模板全文 + 数据源配置（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v102 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V102 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v102 (template_code, html_content, data_source_config, version)
SELECT template_code, html_content, data_source_config, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v102 b WHERE b.template_code = t_report_template.template_code);

-- 1) 数据源：新增 province_rule（按报告页省份查省份招生规则）
UPDATE t_report_template
SET data_source_config = '{"sources": [
      {"type": "BUILTIN", "function": "getCurrentDate", "resultKey": "generateDate"},
      {"type": "REMOTE", "dataView": "score_weight_result", "resultKey": "scoreWeightResult"},
      {"type": "REMOTE", "dataView": "score_rank", "resultKey": "scoreRank"},
      {"type": "REMOTE", "dataView": "province_control", "resultKey": "provinceControl"},
      {"type": "REMOTE", "dataView": "province_rule", "resultKey": "provinceRule"}
    ]}'
WHERE template_code = 'shengxue_G1'
  AND (data_source_config IS NULL OR data_source_config NOT LIKE '%province_rule%');

-- 2) 模板 2.5 折叠 CSS（V84 交互样式：cursor:pointer / 点击展开提示 / chevron 旋转）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.collapse.open .collapse-body{max-height:1200px;padding:0 16px 16px}',
'.collapse.open .collapse-body{max-height:1200px;padding:0 16px 16px}
.collapse-header{cursor:pointer;text-align:left;font-family:inherit}
.collapse-hint{font-size:12px;font-weight:500;color:var(--primary);margin-right:6px;flex:none}
.collapse-header svg{transition:transform .35s ease}
.collapse.open .collapse-header svg{transform:rotate(180deg)}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.collapse.open .collapse-body{max-height:1200px;padding:0 16px 16px}%'
  AND html_content NOT LIKE '%collapse-hint%';

-- 3) 模板 2.5 卡片：省份前缀 + 点击展开 + AI 解读(ruleNote) + 原始规则表兜底（读 student.provinceRule → scoreRank.provinceRule）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#-- 2.5 规则速览 -->
<div class="card"><div class="card-header"><div><div class="card-title">新高考怎么考、怎么招？</div><div class="card-sub">高一首次附，可折叠</div></div><span class="tag tag-info">已解锁</span></div>
<div class="collapse"><div class="collapse-header">${(scoreRank.provinceRule.gkMode)!""}模式与投档规则<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body"><table class="data-table"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>
<tr><td>高考模式</td><td>${(scoreRank.provinceRule.gkMode)!"暂无"}</td></tr>
<tr><td>投档模式</td><td>${(scoreRank.provinceRule.admissionMode)!"暂无"}</td></tr>
<tr><td>志愿数量</td><td>最多可填 ${(scoreRank.provinceRule.aspirationNum)!"暂无"} 个志愿，每志愿 ${(scoreRank.provinceRule.majorNum)!"暂无"} 个专业</td></tr>
<tr><td>调剂建议</td><td>${(scoreRank.provinceRule.isAdjust?? && scoreRank.provinceRule.isAdjust)?string("建议服从调剂","不建议服从调剂")}</td></tr>
</tbody></table></div></div></div>',
'<#-- 2.5 规则速览 -->
<div class="card"><div class="card-header"><div><div class="card-title">新高考怎么考、怎么招？</div><div class="card-sub">省份考生模式与投档规则</div></div><span class="tag tag-info">已解锁</span></div>
<#assign rule={}>
<#if student?? && student.provinceRule?? && student.provinceRule?is_hash && (student.provinceRule.gkMode?? || student.provinceRule.aspirationNum?? || student.provinceRule.batch?? || student.provinceRule.majorNum?? || student.provinceRule.admissionMode??)><#assign rule=student.provinceRule>
<#elseif scoreRank?? && scoreRank.provinceRule?? && scoreRank.provinceRule?is_hash><#assign rule=scoreRank.provinceRule></#if>
<div class="collapse"><div class="collapse-header"><span>${(student.enrollArea)!"本省"}考生模式与投档规则：${(rule.gkMode)!""}</span><span class="collapse-hint">点击展开</span><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body">
<#if ai.reportData.ruleNote?? && ai.reportData.ruleNote?has_content><p class="text-sm mb-12">${ai.reportData.ruleNote}</p></#if>
<table class="data-table"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>
<tr><td>高考模式</td><td>${(rule.gkMode)!"暂无"}</td></tr>
<tr><td>投档模式</td><td>${(rule.admissionMode)!"暂无"}</td></tr>
<tr><td>志愿数量</td><td>最多可填 ${(rule.aspirationNum)!"暂无"} 个志愿，每志愿 ${(rule.majorNum)!"暂无"} 个专业</td></tr>
<tr><td>调剂建议</td><td>${(rule.isAdjust?? && rule.isAdjust)?then("建议服从调剂","不建议服从调剂")}</td></tr>
</tbody></table>
</div></div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%高一首次附，可折叠%'
  AND html_content NOT LIKE '%考生模式与投档规则：%';

-- 4) D1COLLAPSE JS：折叠展开交互（锚：D1NAV 脚本结尾 </script> + </body></html>）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'</script>
</body></html>',
'</script>
<script>/*D1COLLAPSE*/document.querySelectorAll(".collapse .collapse-header").forEach(function(h){h.addEventListener("click",function(){h.closest(".collapse").classList.toggle("open");});});</script>
</body></html>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%</script>%</body></html>%'
  AND html_content NOT LIKE '%D1COLLAPSE%';

-- 5) 提示词 v9：ruleNote 输出 + 输入说明 + 生成约束
-- 5a) 输入数据补充 provinceRule 说明
UPDATE t_agent_prompt
SET content = REPLACE(content,
'- student: 学生档案（姓名/学校/年级）',
'- student: 学生档案（姓名/学校/年级；provinceRule 为数据服务返回的省份招生规则：gkMode 高考模式 / admissionMode 投档方式 / aspirationNum 志愿数 / majorNum 每志愿专业数 / isAdjust 是否可调剂 / batch 批次）'),
  version = '9',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%- student: 学生档案（姓名/学校/年级）%'
  AND content NOT LIKE '%provinceRule 为数据服务返回的省份招生规则%';

-- 5b) 输出格式新增 ruleNote 字段
UPDATE t_agent_prompt
SET content = REPLACE(content,
'  "intervalNote": "区间解读文本（约 100 字，解释当前分数段的意义和机会）",',
'  "intervalNote": "区间解读文本（约 100 字，解释当前分数段的意义和机会）",
  "ruleNote": "省份考试模式与投档规则解读（约 60-80 字，面向家长通俗说明：该省高考模式、投档方式、可填志愿数与每志愿专业数、调剂建议；基于输入 student.provinceRule 生成，缺失时返回空字符串）",'),
  version = '9',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%"intervalNote": "区间解读文本（约 100 字，解释当前分数段的意义和机会）",%'
  AND content NOT LIKE '%"ruleNote":%';

-- 5c) 注意事项新增 ruleNote 约束
UPDATE t_agent_prompt
SET content = REPLACE(content,
'18. 周表针对性约束：weekPlan 必须结合本报告结论（summary/diagnosis/priority/偏科结构）与学生个体信息（grade/学科强弱）生成，每日 2-3 条具体安排，覆盖：薄弱科刻意练习（引用 priority 里提分动作）、优势科保温、错题复盘、作息/手机约定打卡；时间跨度覆盖周一至周日，style 为具体可执行动作而非泛泛建议。',
'18. 周表针对性约束：weekPlan 必须结合本报告结论（summary/diagnosis/priority/偏科结构）与学生个体信息（grade/学科强弱）生成，每日 2-3 条具体安排，覆盖：薄弱科刻意练习（引用 priority 里提分动作）、优势科保温、错题复盘、作息/手机约定打卡；时间跨度覆盖周一至周日，style 为具体可执行动作而非泛泛建议。\n19. ruleNote 生成约束：必须基于输入 student.provinceRule（省份招生规则）生成，面向家长通俗解读该省高考模式/投档方式/可填志愿数与每志愿专业数/调剂建议；provinceRule 缺失时 ruleNote 返回空字符串，不得虚构省份规则。'),
  version = '9',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%18. 周表针对性约束%'
  AND content NOT LIKE '%19. ruleNote 生成约束%';

-- 5d) 出参 schema v9：加 ruleNote
UPDATE t_agent_prompt
SET output_schema = REPLACE(output_schema,
'"summary": {"type": "string"},',
'"summary": {"type": "string"}, "ruleNote": {"type": "string"},'),
  version = '9',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND output_schema LIKE '%"summary": {"type": "string"},%'
  AND output_schema NOT LIKE '%"ruleNote"%';

-- 6) 版本表新增 v9（内容 + output_schema）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '9', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v WHERE v.agent_code='xqzd_d1_report' AND v.version='9');

-- 7) 改动日志 PUBLISH 8→9
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '8', '9', '9', 'PROVINCE_RULE_AI_INTERPRET', NULL, output_schema, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log c
                  WHERE c.agent_code='xqzd_d1_report' AND c.from_version='8' AND c.to_version='9' AND c.reason='PROVINCE_RULE_AI_INTERPRET');

-- 8) 模板版本号 +1（V101 定版 2.10 → 2.11）
UPDATE t_report_template
SET version = '2.11'
WHERE template_code = 'shengxue_G1';
