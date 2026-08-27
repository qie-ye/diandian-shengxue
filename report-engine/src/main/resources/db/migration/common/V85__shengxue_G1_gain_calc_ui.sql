-- V85: 「15-25 分从哪来」模块重构（图1 样式 + 智能提分计算）
-- 依据: 用户产品拍板 ——
--  ① UI: 单行表头(优先级/科目/现状→目标/提分)、科目加粗、带圈序号(①)、虚线分割线；
--     左上角显示智能体给出的总提分建议值（如 20 分），底部备注按排序后的优先级生成；
--  ② 智能计算: 智能体基于 总分(student.totalScore/scoreRank.score) + 各科 score/fullScore/tier(T1-T7) + 剩余备考时间，
--     动态给出合理总提分(totalGain)与分科提分(priority[].points)：
--     - 合理性: T1-T2 高分段总额小(5-15)、T5-T7 低段总额大(30-50+)、时间越短越保守；
--     - 弱科优先: 接近满分(score/full≥0.9 或 T1)给 0-2 分或不提，提分空间留给弱科；
--     - 硬约束: 各科 points 数值之和 ≥ totalGain（允许略超 0-3 分，绝不能小于；不足把差额强加到潜力最大弱科，
--       过大按比例下调）；
--     - 排序: 按各科提分空间/进步空间从大到小；底部取舍文案(note)按排序后分配生成。
--  ③ 数据: 8.0 接口（tasks/api-doc-数据服务接口(execute-query)8.0.md）score_weight_result items[subject/score/fullScore/segment]
--     + score_rank.score（V67/V69 已把这两个数据源接入 shengxue_G1）。
-- 幂等: 精确 REPLACE + 存在性守卫（%gain-table% / %totalGain%）。
-- 回滚: V85_rollback.sql（模板从 report_template_backup_v85 恢复；提示词从版本表 v7 恢复 + 删 v8）。

-- 0) 备份模板全文（幂等）
CREATE TABLE IF NOT EXISTS report_template_backup_v85 (
  template_code VARCHAR(50) NOT NULL,
  html_content LONGTEXT NOT NULL,
  version VARCHAR(20) NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V85 模板升级前备份 (shengxue_G1)';

INSERT IGNORE INTO report_template_backup_v85 (template_code, html_content, version)
SELECT template_code, html_content, version
FROM t_report_template
WHERE template_code = 'shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM report_template_backup_v85 b WHERE b.template_code = t_report_template.template_code);

-- 1) 模板 3.4 重构为图1 样式（总提分标题 + 带圈序号 + 虚线分割 + 底部备注按排序）
--    兼容两种前置状态：A=并发的 V75 已把底部改为 priority.note 循环；B=仍为 V57 静态文案。
--    锚点从 <#if priority??...> 到其 </#if>（整块平衡替换，避免双重 #if）；REPLACE 幂等。
--    分支 A：底部为 priority.note 循环（V75 已生效）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#if ai.reportData.priority?? && ai.reportData.priority?is_sequence>
<div class="card"><div class="card-title mb-12">15-25 分从哪来？</div>
<table class="data-table"><thead><tr><th>优先级</th><th>科目</th><th>现状→目标</th><th>提分</th></tr></thead><tbody>
<#list ai.reportData.priority as pr><tr><td>${pr.rank}</td><td><strong>${pr.subject}</strong></td><td>${pr.from} → ${pr.to}</td><td>${pr.points}</td></tr></#list>
</tbody></table>
<div class="mt-16 text-sm text-sub"><#list ai.reportData.priority as pr><#if pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div></div>
</#if>',
'<#if ai.reportData.priority?? && ai.reportData.priority?is_sequence && (ai.reportData.priority?size > 0)>
<div class="card"><div class="card-header"><div><div class="card-title">${(ai.reportData.totalGain)!"15-25"} 分从哪来？</div><div class="card-sub">总提分建议 ${(ai.reportData.totalGain)!"15-25"} 分 · 按各科提分空间排序，弱科优先</div></div><span class="tag tag-info">已解锁</span></div>
<table class="data-table gain-table"><thead><tr><th>优先级</th><th>科目</th><th>现状→目标</th><th>提分</th></tr></thead><tbody>
<#list ai.reportData.priority as pr><tr><td><span class="gain-rank">${(pr.rank)!"-"}</span></td><td><strong>${(pr.subject)!"-"}</strong></td><td>${(pr.from)!"-"} → ${(pr.to)!"-"}</td><td class="gain-pts">${(pr.points)!"-"}</td></tr></#list>
</tbody></table>
<div class="mt-16 text-sm text-sub gain-note"><#list ai.reportData.priority as pr><#if pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div></div>
</#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%15-25 分从哪来？%'
  AND html_content LIKE '%pr.note??%'
  AND html_content NOT LIKE '%gain-table%';

--    分支 B：底部仍为静态文案（V75 未生效/未部署）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'<#if ai.reportData.priority?? && ai.reportData.priority?is_sequence>
<div class="card"><div class="card-title mb-12">15-25 分从哪来？</div>
<table class="data-table"><thead><tr><th>优先级</th><th>科目</th><th>现状→目标</th><th>提分</th></tr></thead><tbody>
<#list ai.reportData.priority as pr><tr><td>${pr.rank}</td><td><strong>${pr.subject}</strong></td><td>${pr.from} → ${pr.to}</td><td>${pr.points}</td></tr></#list>
</tbody></table>
<div class="mt-16 text-sm text-sub">取舍说清楚：把增量时间投给化学，代价是数学不再追加投入、语文英语不搞突击。</div></div>
</#if>',
'<#if ai.reportData.priority?? && ai.reportData.priority?is_sequence && (ai.reportData.priority?size > 0)>
<div class="card"><div class="card-header"><div><div class="card-title">${(ai.reportData.totalGain)!"15-25"} 分从哪来？</div><div class="card-sub">总提分建议 ${(ai.reportData.totalGain)!"15-25"} 分 · 按各科提分空间排序，弱科优先</div></div><span class="tag tag-info">已解锁</span></div>
<table class="data-table gain-table"><thead><tr><th>优先级</th><th>科目</th><th>现状→目标</th><th>提分</th></tr></thead><tbody>
<#list ai.reportData.priority as pr><tr><td><span class="gain-rank">${(pr.rank)!"-"}</span></td><td><strong>${(pr.subject)!"-"}</strong></td><td>${(pr.from)!"-"} → ${(pr.to)!"-"}</td><td class="gain-pts">${(pr.points)!"-"}</td></tr></#list>
</tbody></table>
<div class="mt-16 text-sm text-sub gain-note"><#list ai.reportData.priority as pr><#if pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div></div>
</#if>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%15-25 分从哪来？%'
  AND html_content NOT LIKE '%pr.note??%'
  AND html_content NOT LIKE '%gain-table%';

-- 2) 模板 CSS：图1 表格样式（锚：V84 追加的 collapse CSS 之后 </style> 前）
UPDATE t_report_template
SET html_content = REPLACE(html_content,
'.collapse.open .collapse-header svg{transform:rotate(180deg)}
</style>',
'.collapse.open .collapse-header svg{transform:rotate(180deg)}
.gain-table th{background:#F1F5F9;color:var(--text-sub);font-weight:600}
.gain-table td{border-bottom:1px dashed #E5E9F0}
.gain-rank{display:inline-flex;align-items:center;justify-content:center;width:22px;height:22px;border-radius:50%;background:var(--primary-light);color:var(--primary);font-weight:700;font-size:13px}
.gain-pts{font-weight:700;color:var(--primary)}
.gain-note{border-top:1px dashed #E5E9F0;padding-top:10px}
</style>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%.collapse.open .collapse-header svg{transform:rotate(180deg)}%'
  AND html_content NOT LIKE '%gain-table th%';

-- 3) 提示词 v8：priority 定义加 totalGain + points 数值化约束
UPDATE t_agent_prompt
SET content = REPLACE(content,
'  "priority": [
    {
      "rank": "①|②|③|④|⑤|⑥",
      "subject": "科目名",
      "from": "当前段位（如 T5）",
      "to": "目标段位（如 T4 上沿→T3）",
      "points": "预估提分空间（如 +10 分以上）",
      "condition": "提分条件说明（约 25 字）",
      "note": "取舍建议（约 25 字，按该生成绩与整体结构给出：如 把增量时间投给化学，代价是数学不再追加投入、语文英语不搞突击）"
    }
  ],',
'  "totalGain": "合理总提分建议值（纯数字，如 20；必须与学生当前水平匹配，规则见注意事项）",
  "priority": [
    {
      "rank": "①|②|③|④|⑤|⑥",
      "subject": "科目名",
      "from": "当前段位（如 T5）",
      "to": "目标段位（如 T4 上沿→T3）",
      "points": "该科建议提分数值（纯数字+分，如 +10；所有科 points 数值之和必须 ≥ totalGain，规则见注意事项）",
      "condition": "提分条件说明（约 25 字）",
      "note": "取舍建议（约 25 字，按该生成绩与整体结构给出：如 把增量时间投给化学，代价是数学不再追加投入、语文英语不搞突击）"
    }
  ],'),
  version = '8',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%"condition": "提分条件说明（约 25 字）"%'
  AND content NOT LIKE '%"totalGain"%';

-- 4) 提示词 v8：注意事项追加提分计算规则（19-22）
UPDATE t_agent_prompt
SET content = REPLACE(content,
'18. 周表针对性约束：weekPlan 必须结合本报告结论（summary/diagnosis/priority/偏科结构）与学生个体信息（grade/学科强弱）生成，每日 2-3 条具体安排，覆盖：薄弱科刻意练习（引用 priority 里提分动作）、优势科保温、错题复盘、作息/手机约定打卡；时间跨度覆盖周一至周日，style 为具体可执行动作而非泛泛建议。',
'18. 周表针对性约束：weekPlan 必须结合本报告结论（summary/diagnosis/priority/偏科结构）与学生个体信息（grade/学科强弱）生成，每日 2-3 条具体安排，覆盖：薄弱科刻意练习（引用 priority 里提分动作）、优势科保温、错题复盘、作息/手机约定打卡；时间跨度覆盖周一至周日，style 为具体可执行动作而非泛泛建议。\n19. 提分计算前置（priority/totalGain 生成前的输入）：总分取 student.totalScore 或 scoreRank.score；各科取 scores 的 score/fullScore/tier(T1-T7)（来自 8.0 接口 score_weight_result）；剩余备考时间按 grade 推断（高一约 2 年、高二约 1 年、高三约 3-6 个月）。\n20. 合理总提分（totalGain，纯数字）：T1-T2（高分/接近满分科多）总提分 5-15 分；T3-T4（中段）15-30 分；T5-T7（低段/弱科多）30-50 分或以上；剩余时间越短总额越保守。禁止给出与水平不符的总额（如高分段给 40 分、低分段给 5 分均不合理）。\n21. 单科分配硬规则（priority[].points）：优先把分给弱科（tier 越低空间越大）；接近满分科目（score/fullScore ≥ 0.9 或 tier=T1）给 0-2 分或不提；每科提分上限不超过该科剩余空间的 1/2；所有单科 points 数值之和必须 ≥ totalGain（允许略超 0-3 分），绝对不能小于 totalGain；若各科天然空间之和 < totalGain，把差额强加到潜力最大的弱科上（允许该科略超）；若天然空间之和远大于 totalGain，按比例向下微调使总和与 totalGain 合理契合（仍允许略超 0-3 分）。\n22. 排序与文案：priority 按各科提分空间/进步空间从大到小排序（空间大的排前面，优先投入时间）；底部取舍文案（note）按排序后的优先级与分配生成（如“把增量时间投给化学（+10），代价是数学不再追加投入、语文英语不搞突击”），表述带条件与周期。'),
  version = '8',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%18. 周表针对性约束%'
  AND content NOT LIKE '%19. 提分计算前置%';

-- 5) 出参 schema v8：加 totalGain
UPDATE t_agent_prompt
SET output_schema = REPLACE(output_schema,
'"priority":{"type":"array"',
'"totalGain":{"type":"string"},"priority":{"type":"array"'),
  version = '8',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND output_schema LIKE '%"priority":{"type":"array"%'
  AND output_schema NOT LIKE '%"totalGain"%';

-- 6) 版本表新增 v8（content + output_schema）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '8', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v WHERE v.agent_code='xqzd_d1_report' AND v.version='8');

-- 7) 改动日志 PUBLISH 7→8
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '7', '8', '8', 'PRIORITY_GAIN_CALC', NULL, output_schema, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report';

-- 8) 模板版本号 +1（V84 定版 2.7 → 2.8）
UPDATE t_report_template
SET version = '2.8'
WHERE template_code = 'shengxue_G1';