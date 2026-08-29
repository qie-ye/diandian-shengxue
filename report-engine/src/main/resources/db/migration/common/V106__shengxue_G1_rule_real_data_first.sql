-- V106: shengxue_G1 规则卡接入 8084 真实数据（ruleTable 降为兜底）
-- 依据: 用户拍板 —— 8084 province_rule 视图已上线（按省份传参，与省控线接口逻辑一致，志愿数也有真实数据），
--       卡片改为「真实数据优先」：student.provinceRule（引擎已解包 items 取本科批主行注入）
--       → AI ruleTable（8084 未覆盖省份的兜底）→ 暂无数据。
--       提示词 v12 同步翻转口径：ruleNote/ruleTable 以输入 student.provinceRule（真实规则，权威数据源）为准，
--       输入缺失或个别字段缺失时才按该省公开规则补齐（v11 的"矛盾时以公开规则修正"不再适用——输入已是权威数据）。
-- 引擎侧配套（同版本发布）: ReportGenerationService.injectStudentProvinceRule 解包 items[] 取本科批主行
-- （保留"档案省份≠报告页省份不注入"防跨省混用守卫），hasProvinceRuleContent 判定不再被 items 形态绕过。
-- 幂等: 精确 REPLACE + 存在性守卫（真实数据优先 / v12）。
-- 回滚: V106_rollback.sql（从 report_template_backup_v106 恢复模板全文；提示词从 v11 版本表恢复 + 删 v12）。

-- 0) 备份模板全文 + 数据源配置（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v106 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V106 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v106 (template_code, html_content, data_source_config, version)
SELECT template_code, html_content, data_source_config, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v106 b WHERE b.template_code = t_report_template.template_code);

-- 1) 模板 2.5：取值优先级翻转为 rule（8084 真实数据，经引擎解包注入 student.provinceRule）优先 → rt（AI ruleTable）兜底 → 暂无
--    锚点为当前 SIT 2.14 状态（rt 置空版，无 rule 链）；新块补回 rule 解析链，且只认 student.provinceRule
--    （不引入 scoreRank 兜底，防错省数据复活——Java 侧 injectStudentProvinceRule 已保证只注入真实数据）。
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#assign gkMode=""><#if (rt.gkMode)?? && rt.gkMode?has_content><#assign gkMode=rt.gkMode></#if>
<#assign admMode=""><#if (rt.admissionMode)?? && rt.admissionMode?has_content><#assign admMode=rt.admissionMode></#if>
<#assign aspNum=""><#if (rt.aspirationNum)?? && rt.aspirationNum?has_content><#assign aspNum=rt.aspirationNum></#if>
<#assign mjNum=""><#if (rt.majorNum)?? && rt.majorNum?has_content><#assign mjNum=rt.majorNum></#if>
<#assign adj=""><#if (rt.isAdjust)?? && rt.isAdjust?has_content><#assign adj=rt.isAdjust></#if>',
'<#assign rule={}>
<#if student?? && student.provinceRule?? && student.provinceRule?is_hash><#assign rule=student.provinceRule></#if>
<#assign gkMode=""><#if (rule.gkMode)?? && rule.gkMode?has_content><#assign gkMode=rule.gkMode><#elseif (rt.gkMode)?? && rt.gkMode?has_content><#assign gkMode=rt.gkMode></#if>
<#assign admMode=""><#if (rule.admissionMode)?? && rule.admissionMode?has_content><#assign admMode=rule.admissionMode><#elseif (rt.admissionMode)?? && rt.admissionMode?has_content><#assign admMode=rt.admissionMode></#if>
<#assign aspNum=""><#if (rule.aspirationNum)?? && rule.aspirationNum?has_content><#assign aspNum=rule.aspirationNum><#elseif (rt.aspirationNum)?? && rt.aspirationNum?has_content><#assign aspNum=rt.aspirationNum></#if>
<#assign mjNum=""><#if (rule.majorNum)?? && rule.majorNum?has_content><#assign mjNum=rule.majorNum><#elseif (rt.majorNum)?? && rt.majorNum?has_content><#assign mjNum=rt.majorNum></#if>
<#assign adj=""><#if rule.isAdjust?? && rule.isAdjust?is_boolean><#assign adj=(rule.isAdjust)?string("建议服从调剂","不建议服从调剂")><#elseif (rt.isAdjust)?? && rt.isAdjust?has_content><#assign adj=rt.isAdjust></#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%<#assign aspNum=""><#if (rt.aspirationNum)%'
  AND html_content NOT LIKE '%<#assign rule={}%';

-- 2) 提示词 v12：注意事项 19/20 改为以输入真实数据为准
UPDATE t_agent_prompt
SET content = REPLACE(content,
'19. ruleNote 生成约束：基于输入 student.provinceRule（省份招生规则）与报告页省份的公开招生规则生成，面向家长通俗解读该省高考模式/投档方式/可填志愿数与每志愿专业数/调剂建议；provinceRule 缺失或与该省公开规则矛盾时，仍按该省公开规则正常生成（与 ruleTable 口径一致），不得虚构该省没有的规则。\n20. ruleTable 生成约束：按报告页省份（province）的公开最新招生规则生成，普通类本科批口径；志愿数量按该省志愿单位模式区分（如 河北 96 个"专业（类）+学校"志愿、无专业调剂；湖南 45 个院校专业组、每组 6 个专业）。当输入 student.provinceRule 与该省公开规则矛盾（错省数据/数量不符）时，以公开规则为准修正，禁止照搬错省数据；无法确定的字段返回空字符串，由模板回退原始数据展示。',
'19. ruleNote 生成约束：以输入 student.provinceRule（数据服务按报告页省份返回的真实规则，权威数据源）为准生成，面向家长通俗解读该省高考模式/投档方式/可填志愿数与每志愿专业数/调剂建议；输入缺失或个别字段缺失时，按该省公开最新招生规则补齐（与 ruleTable 口径一致），不得虚构该省没有的规则。\n20. ruleTable 生成约束：优先采用输入 student.provinceRule（数据服务按报告页省份返回的真实规则，权威数据源，普通类本科批口径），各字段照实填写（aspirationNum/majorNum 为纯数字）；输入缺失或个别字段缺失时，按该省公开最新招生规则补齐，志愿数量按该省志愿单位模式区分（如 河北 96 个"专业（类）+学校"志愿、无专业调剂；湖南 45 个院校专业组、每组 6 个专业）；仍无法确定的字段返回空字符串，由模板置空展示。'),
  version = '12',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%20. ruleTable 生成约束%'
  AND content NOT LIKE '%权威数据源，普通类本科批口径%';

-- 3) 版本表新增 v12（内容 + output_schema；schema 无变化沿用 v11）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '12', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v WHERE v.agent_code='xqzd_d1_report' AND v.version='12');

-- 4) 改动日志 PUBLISH 11→12
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '11', '12', '12', 'RULE_REAL_DATA_FIRST', NULL, output_schema, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log c
                  WHERE c.agent_code='xqzd_d1_report' AND c.from_version='11' AND c.to_version='12' AND c.reason='RULE_REAL_DATA_FIRST');

-- 5) 模板版本号 +1（V105 定版 2.14 → 2.15）
UPDATE t_report_template
SET version = '2.15'
WHERE template_code = 'shengxue_G1';
