-- V112: shengxue_G1 提示词 v13 —— priority[].note 逐科差异化约束（修"把增量时间投给X，代价是Y"九科同质化）
-- 依据: 用户拍板 —— 提分卡底部取舍备注九科全部长一样（"把增量时间投给化学，代价是数学不再追加投入"式），
--       等于没分析。根因: 提示词 v12 的 note 字段说明把该句式当示例写死（"如 把增量时间投给化学，代价是…"），
--       AI 逐科照抄模板句。修复:
--       ① note 字段说明重写: 必须结合该科 tier/得分率/典型错因给具体可执行动作，禁止照搬示例句式；
--       ② 注意事项新增第 21 条: 九科 note 逐科差异化硬约束（含反例句式点名）。
-- 说明: 纯提示词迁移，无模板/代码改动；模板侧 V107 已完成 note 按科分段渲染，直接生效。
-- 幂等: 精确 REPLACE + 存在性守卫（取舍示例句 / 第 21 条）。
-- 回滚: V112_rollback.sql（提示词从版本表 v12 恢复 + 删 v13 版本行与改动日志）。

-- 1) 提示词 v13：note 字段说明重写（去示例句式模板）
UPDATE t_agent_prompt
SET content = REPLACE(content,
'"note": "取舍建议（约 25 字，按该生成绩与整体结构给出：如 把增量时间投给化学，代价是数学不再追加投入、语文英语不搞突击）"',
'"note": "取舍建议（约 25-40 字，必须针对该科给出：结合该科本次 tier/得分率与典型丢分点的具体可执行动作——学法调整/题型突破/时间安排（如 化学主抓方程式配平与实验题规范、生物用碎片时间过概念框架、英语固定听力精听时段）；可含时间取舍但表述逐科不同，禁止照搬「把增量时间投给X，代价是Y」这一句式模板）"'),
  version = '13',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%如 把增量时间投给化学，代价是数学不再追加投入%'
  AND content NOT LIKE '%禁止照搬「把增量时间投给X，代价是Y」%';

-- 2) 提示词 v13：注意事项新增第 21 条（锚：第 20 条结尾）
UPDATE t_agent_prompt
SET content = REPLACE(content,
'仍无法确定的字段返回空字符串，由模板置空展示。',
'仍无法确定的字段返回空字符串，由模板置空展示。\n21. priority[].note 逐科差异化硬约束：每科 note 必须给出该科专属的可执行学法动作（依据该科 tier 与丢分点，落到具体学法/题型/时间安排），全部科目的 note 之间不得出现重复或仅换科名的雷同句式；「把增量时间投给某科，代价是某科不再追加投入/不搞突击」属通用空话模板，禁止作为 note 内容照搬输出。'),
  version = '13',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%20. ruleTable 生成约束%'
  AND content NOT LIKE '%21. priority[].note 逐科差异化硬约束%';

-- 3) 版本表新增 v13（内容 + output_schema；schema 无变化沿用 v12）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '13', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v WHERE v.agent_code='xqzd_d1_report' AND v.version='13');

-- 4) 改动日志 PUBLISH 12→13
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '12', '13', '13', 'GAIN_NOTE_SPECIFICITY', NULL, output_schema, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log c
                  WHERE c.agent_code='xqzd_d1_report' AND c.from_version='12' AND c.to_version='13' AND c.reason='GAIN_NOTE_SPECIFICITY');

-- 5) 模板版本号 +1（V111 定版 2.19 → 2.20）
UPDATE t_report_template
SET version = '2.20'
WHERE template_code = 'shengxue_G1';
