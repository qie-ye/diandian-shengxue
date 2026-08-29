-- V105: shengxue_G1「新高考怎么考、怎么招？」动态规则 + 样式升级
-- 依据: 用户拍板 ——
--  ① 修正数据矛盾: 该卡表格此前取 score_rank.provinceRule 兜底数据，曾出现河北学生展示湖南口径
--     （45 志愿×6专业/院校专业组/服从调剂，河北真实规则为 96 志愿"专业（类）+学校"、无调剂）；
--     且 8084 的 province_rule dataView 全省份 500（从未真正可用）。
--     处理: 数据服务真实规则接入前，表格只展示 AI 按报告页省份公开规则生成的 ruleTable，
--     AI 不可用时置空显示「暂无数据」——撤掉 score_rank 错省数据兜底（真实规则 8084 做完后对接）。
--  ② 样式升级: 解读段落与规则表格拆成两个带小标题的区块；解读段左侧强调条 callout；
--     折叠标题省份模式改徽章；表格首列（规则列）white-space:nowrap 禁止换行
--     （「调剂建议」等不再断成两行）；表格下加「以省考试院最新公布的填报规则为准」小字。
-- 说明: 卡片保持可折叠辅助组件形态不变（V102 已有 D1COLLAPSE 交互）。
-- 幂等: 精确 REPLACE + 存在性守卫（ruleTable / rule-note）。
-- 回滚: V105_rollback.sql（从 report_template_backup_v105 恢复模板全文；提示词从 v10 版本表恢复 + 删 v11）。

-- 0) 备份模板全文 + 数据源配置（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v105 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V105 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v105 (template_code, html_content, data_source_config, version)
SELECT template_code, html_content, data_source_config, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v105 b WHERE b.template_code = t_report_template.template_code);

-- 1) 模板 2.5：拆「规则解读/规则速览」两个小标题区块 + ruleTable 优先（无兜底数据，缺省置空） + 首列不换行
UPDATE t_report_template
SET html_content = REPLACE(html_content,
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
</div></div></div>',
'<#-- 2.5 规则速览 -->
<div class="card"><div class="card-header"><div><div class="card-title">新高考怎么考、怎么招？</div><div class="card-sub">省份考生模式与投档规则</div></div><span class="tag tag-info">已解锁</span></div>
<#assign rt={}>
<#if ai.reportData?? && ai.reportData?is_hash && ai.reportData.ruleTable?? && ai.reportData.ruleTable?is_hash><#assign rt=ai.reportData.ruleTable></#if>
<#assign gkMode=""><#if (rt.gkMode)?? && rt.gkMode?has_content><#assign gkMode=rt.gkMode></#if>
<#assign admMode=""><#if (rt.admissionMode)?? && rt.admissionMode?has_content><#assign admMode=rt.admissionMode></#if>
<#assign aspNum=""><#if (rt.aspirationNum)?? && rt.aspirationNum?has_content><#assign aspNum=rt.aspirationNum></#if>
<#assign mjNum=""><#if (rt.majorNum)?? && rt.majorNum?has_content><#assign mjNum=rt.majorNum></#if>
<#assign adj=""><#if (rt.isAdjust)?? && rt.isAdjust?has_content><#assign adj=rt.isAdjust></#if>
<div class="collapse"><div class="collapse-header"><span>${(student.enrollArea)!"本省"}考生模式与投档规则<#if gkMode?has_content>：<span class="rule-badge">${gkMode}</span></#if></span><span class="collapse-hint">点击展开</span><svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 12 15 18 9"/></svg></div>
<div class="collapse-body">
<div class="rule-sub">规则解读</div>
<#if ai.reportData.ruleNote?? && ai.reportData.ruleNote?has_content><p class="text-sm mb-12 rule-note">${ai.reportData.ruleNote}</p><#else><div class="degraded">暂无数据，规则数据接入中。</div></#if>
<div class="rule-sub">规则速览</div>
<table class="data-table rule-table"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>
<tr><td>高考模式</td><td><#if gkMode?has_content>${gkMode}<#else>暂无数据</#if></td></tr>
<tr><td>投档模式</td><td><#if admMode?has_content>${admMode}<#else>暂无数据</#if></td></tr>
<tr><td>志愿数量</td><td><#if aspNum?has_content>最多可填 ${aspNum} 个志愿<#if mjNum?has_content>，每志愿 ${mjNum} 个专业</#if><#else>暂无数据，规则数据接入中</#if></td></tr>
<tr><td>调剂建议</td><td><#if adj?has_content>${adj}<#else>暂无数据</#if></td></tr>
</tbody></table>
<div class="rule-footnote">以省考试院最新公布的填报规则为准</div>
</div></div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%省份考生模式与投档规则%'
  AND html_content NOT LIKE '%ruleTable%';

-- 2) 模板 CSS：rule-note callout / rule-badge 徽章 / rule-sub 小标题 / 首列不换行 / footnote
--    （锚：V85 gain-note 之后）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.gain-note{border-top:1px dashed #E5E9F0;padding-top:10px}',
'.gain-note{border-top:1px dashed #E5E9F0;padding-top:10px}
.rule-note{border-left:3px solid var(--primary);background:var(--primary-light);padding:10px 12px;border-radius:0 8px 8px 0;line-height:1.7}
.rule-badge{display:inline-flex;align-items:center;padding:2px 10px;border-radius:999px;background:var(--primary-light);color:var(--primary);font-weight:700;font-size:13px;margin-left:4px}
.rule-sub{font-weight:700;font-size:14px;color:var(--text);margin:4px 0 8px}
.rule-table td:first-child,.rule-table th:first-child{white-space:nowrap}
.rule-footnote{margin-top:8px;font-size:12px;color:var(--text-sub)}')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.gain-note{border-top:1px dashed #E5E9F0;padding-top:10px}%'
  AND html_content NOT LIKE '%.rule-note{%';

-- 3) 提示词 v11：输出格式新增 ruleTable 结构化对象（ruleNote 描述同步修正）
UPDATE t_agent_prompt
SET content = REPLACE(content,
'  "ruleNote": "省份考试模式与投档规则解读（约 60-80 字，面向家长通俗说明：该省高考模式、投档方式、可填志愿数与每志愿专业数、调剂建议；基于输入 student.provinceRule 生成，缺失时返回空字符串）",',
'  "ruleNote": "省份考试模式与投档规则解读（约 60-80 字，面向家长通俗说明：该省高考模式、投档方式、可填志愿数与每志愿专业数、调剂建议；基于输入 student.provinceRule 与报告页省份公开规则生成，两者矛盾时以公开规则为准，志愿数量等数字必须与 ruleTable 一致）",
  "ruleTable": {
    "gkMode": "该省高考模式（如 3+1+2 / 3+3）",
    "admissionMode": "该省普通类本科批投档模式（如 院校专业组 / 专业（类）+学校）",
    "aspirationNum": "该省普通类本科批平行志愿数量（纯数字，如 96）",
    "majorNum": "每个志愿内的专业数（专业（类）+学校模式为 1，院校专业组模式通常为 6）",
    "isAdjust": "调剂说明（院校专业组模式：建议服从调剂/不建议服从调剂；专业（类）+学校模式：该模式无专业调剂）"
  },'),
  version = '11',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%"ruleNote": "省份考试模式与投档规则解读%'
  AND content NOT LIKE '%"ruleTable"%';

-- 4) 提示词 v11：注意事项 19 修正 + 新增 20（ruleTable 生成约束）
UPDATE t_agent_prompt
SET content = REPLACE(content,
'19. ruleNote 生成约束：必须基于输入 student.provinceRule（省份招生规则）生成，面向家长通俗解读该省高考模式/投档方式/可填志愿数与每志愿专业数/调剂建议；provinceRule 缺失时 ruleNote 返回空字符串，不得虚构省份规则。',
'19. ruleNote 生成约束：基于输入 student.provinceRule（省份招生规则）与报告页省份的公开招生规则生成，面向家长通俗解读该省高考模式/投档方式/可填志愿数与每志愿专业数/调剂建议；provinceRule 缺失或与该省公开规则矛盾时，仍按该省公开规则正常生成（与 ruleTable 口径一致），不得虚构该省没有的规则。\n20. ruleTable 生成约束：按报告页省份（province）的公开最新招生规则生成，普通类本科批口径；志愿数量按该省志愿单位模式区分（如 河北 96 个"专业（类）+学校"志愿、无专业调剂；湖南 45 个院校专业组、每组 6 个专业）。当输入 student.provinceRule 与该省公开规则矛盾（错省数据/数量不符）时，以公开规则为准修正，禁止照搬错省数据；无法确定的字段返回空字符串，由模板回退原始数据展示。'),
  version = '11',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%19. ruleNote 生成约束%'
  AND content NOT LIKE '%20. ruleTable 生成约束%';

-- 5) 出参 schema v11：加 ruleTable
UPDATE t_agent_prompt
SET output_schema = REPLACE(output_schema,
'"ruleNote": {"type": "string"},',
'"ruleNote": {"type": "string"}, "ruleTable": {"type": "object", "properties": {"gkMode": {"type": "string"}, "admissionMode": {"type": "string"}, "aspirationNum": {"type": "string"}, "majorNum": {"type": "string"}, "isAdjust": {"type": "string"}}},'),
  version = '11',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND output_schema LIKE '%"ruleNote"%'
  AND output_schema NOT LIKE '%"ruleTable"%';

-- 6) 版本表新增 v11（内容 + output_schema）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '11', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v WHERE v.agent_code='xqzd_d1_report' AND v.version='11');

-- 7) 改动日志 PUBLISH 10→11
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '10', '11', '11', 'RULE_TABLE_DYNAMIC', NULL, output_schema, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log c
                  WHERE c.agent_code='xqzd_d1_report' AND c.from_version='10' AND c.to_version='11' AND c.reason='RULE_TABLE_DYNAMIC');

-- 8) 模板版本号 +1（V104 定版 2.13 → 2.14）
UPDATE t_report_template
SET version = '2.14'
WHERE template_code = 'shengxue_G1';
