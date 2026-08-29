-- V103: shengxue_G1 提分卡「提分从哪来」全量展示（未分科 9 科 / 分科 6 科）
-- 依据: 用户拍板 —— 提分卡由「固定展示进步空间最大的前 4 科」更正为「全量展示」：
--       未分科学生展示 9 科，已分科学生展示 6 科；其余逻辑（提分计算/弱科优先/优势科 0-2 分/排序/totalGain 约束）不变，只变展示逻辑。
-- 说明:
--  · 分科状态由 scores 实际科目数体现：高一未分科学生成绩含 9 科（语数外+物化生政史地），已分科学生成绩仅含
--    语数外+选科 6 科（报告页/数据服务只回传对应科目，见 ReportGenerationService.scores 组装与 8084 按科匹配）。
--    因此提示词约束「priority 条数 = scores 科目数」即可同时覆盖 9 科/6 科两种形态，模板去掉 Top-4 截断全量渲染。
--  · rank 带圈序号枚举扩展到 ⑨（原 ①-⑥ 不够 9 科使用）；出参 schema 无枚举约束，无需改动。
-- 幂等: 精确 REPLACE + 存在性守卫（pr?index < 4 / 展示进步空间最大的 4 科 / 只保留进步空间最大的前 4 个科目 / ⑨）。
-- 回滚: V103_rollback.sql（从 report_template_backup_v103 恢复模板全文/数据源配置；提示词从 v9 版本表恢复 + 删 v10）。

-- 0) 备份模板全文 + 数据源配置（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v103 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  data_source_config JSON NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V103 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v103 (template_code, html_content, data_source_config, version)
SELECT template_code, html_content, data_source_config, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v103 b WHERE b.template_code = t_report_template.template_code);

-- 1) 模板 3.4：提分表格去掉 Top-4 截断（<#if pr?index < 4> 全量渲染）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#list ai.reportData.priority as pr><#if pr?index < 4><tr><td><span class="gain-rank">${(pr.rank)!"-"}</span></td><td><strong>${(pr.subject)!"-"}</strong></td><td>${(pr.from)!"-"} → ${(pr.to)!"-"}</td><td class="gain-pts">${(pr.points)!"-"}</td></tr></#if></#list>',
'<#list ai.reportData.priority as pr><tr><td><span class="gain-rank">${(pr.rank)!"-"}</span></td><td><strong>${(pr.subject)!"-"}</strong></td><td>${(pr.from)!"-"} → ${(pr.to)!"-"}</td><td class="gain-pts">${(pr.points)!"-"}</td></tr></#list>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%提分从哪来%'
  AND html_content LIKE '%pr?index < 4%';

-- 2) 模板 3.4：底部取舍备注（note）同步去掉 Top-4 截断
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<div class="mt-16 text-sm text-sub gain-note"><#list ai.reportData.priority as pr><#if pr?index < 4 && pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div></div>',
'<div class="mt-16 text-sm text-sub gain-note"><#list ai.reportData.priority as pr><#if pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%提分从哪来%'
  AND html_content LIKE '%pr?index < 4%';

-- 3) 模板 3.4：副标题改为全量展示文案（V101 分支 A/B 两种卡片副标题含共同片段，一并覆盖）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'按各科提分空间排序，弱科优先 · 展示进步空间最大的 4 科',
'按各科提分空间排序，弱科优先 · 全科展示（未分科 9 科 / 分科 6 科）')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%展示进步空间最大的 4 科%';

-- 4) 提示词 v10：注意事项第 4 条改全量输出（去 Top-4/凑 4 条规则，排序与优势科规则保留）
UPDATE t_agent_prompt
SET content = REPLACE(content,
'4. priority 至少输出 4 条（rank ①-④ 起，可多于 4 条但模板只展示前 4 条），按各科提分空间/进步空间从大到小排序：进步空间最大的科目排最前；当明显可提分/有进步空间的科目超过 4 个时，只保留进步空间最大的前 4 个科目（其余不再列入，避免占位）；当不足 4 个时，把进步空间次优、仍有提升余地的科目纳入凑足 4 条（不得虚构或夸大提分空间；接近满分 tier=T1 或 score/full≥0.9 的优势科给 0-2 分或不提，不占用前 4 名额，除非确实无其他可提分科目）',
'4. priority 全量输出：scores 中出现的每一科都必须各有一条对应记录（未分科学生 9 科全部输出、已分科学生 6 科全部输出，条数与 scores 科目数一致，不得删减科目、不得凑数占位），按各科提分空间/进步空间从大到小排序，进步空间最大的科目排最前；接近满分（tier=T1 或 score/full≥0.9）的优势科也要列出，给 0-2 分或不提'),
  version = '10',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%只保留进步空间最大的前 4 个科目%'
  AND content NOT LIKE '%全量输出%';

-- 5) 提示词 v10：rank 带圈序号枚举扩展到 ⑨（9 科场景使用）
--    注意: 不要用 NOT LIKE '%⑨%' 做守卫 —— utf8mb4 ai_ci collation 会把带圈数字与 ASCII 数字折叠相等，
--    内容里的普通数字 9 会让守卫误判已应用；本 REPLACE 自身幂等（替换后旧串闭合引号移位，不再匹配）。
UPDATE t_agent_prompt
SET content = REPLACE(content,
'"rank": "①|②|③|④|⑤|⑥"',
'"rank": "①|②|③|④|⑤|⑥|⑦|⑧|⑨"'),
  version = '10',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%"rank": "①|②|③|④|⑤|⑥"%';

-- 6) 版本表新增 v10（提示词版本归因：内容已升级为 v10）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '10', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v WHERE v.agent_code='xqzd_d1_report' AND v.version='10');

-- 7) 改动日志 PUBLISH 9→10
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '9', '10', '10', 'PRIORITY_FULL_SUBJECTS', NULL, output_schema, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log c
                  WHERE c.agent_code='xqzd_d1_report' AND c.from_version='9' AND c.to_version='10' AND c.reason='PRIORITY_FULL_SUBJECTS');

-- 8) 模板版本号 +1（V102 定版 2.11 → 2.12）
UPDATE t_report_template
SET version = '2.12'
WHERE template_code = 'shengxue_G1';
