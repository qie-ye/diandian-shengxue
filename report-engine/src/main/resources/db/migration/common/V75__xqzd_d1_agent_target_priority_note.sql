-- V75: xqzd_d1_report 提示词 v6 — ① target 铆定调研报告 L1-L7 层名 ② priority 每项加 note（AI 按成绩给取舍）
-- 背景: 用户拍板 ① 能冲层次按调研报告 L1-L7（tier↔层次映射），不再 AI 自由发挥；
--       ② "15-25分从哪来"卡片底部小字改为智能体按学生成绩生成（模板静态小字删除）。
-- 实现: ① target 定义改为 L1-L7 七层名（L1 顶尖名校层 / L2 一流大学层 / L3 双一流层 / L4 省属重点层 /
--          L5 公办本科层 / L6 本科层 / L7 高职专科层），从各科 tier 综合推断 current/next；
--       ② priority 每项加 note 字段（AI 按该科成绩给取舍建议，如"时间让给化学"），模板渲染 note 替代静态小字。
-- 幂等: 基于 v5 content 精确 REPLACE 两处 JSON 定义。
-- 回滚: V75_rollback.sql（从 t_agent_prompt_version v5 恢复主表 + 删除 v6）。

-- 1) 主表升级 v6：target 定义铆定 L1-L7（推断规则并入 currentDesc，保持 JSON 结构纯正）
UPDATE t_agent_prompt
SET content = REPLACE(content,
  '"target": {
    "current": "当前层次名（如 L3 双一流层）",
    "currentDesc": "当前层次说明（约 30 字）",
    "next": "建议目标层次（如 L2 一流大学层）",
    "nextDesc": "目标说明（约 30 字）",
    "gapPoints": "预估差距分数（如 15–25）"
  },',
  '"target": {
    "current": "当前层次名（七层固定之一：L1 顶尖名校层/L2 一流大学层/L3 双一流层/L4 省属重点层/L5 公办本科层/L6 本科层/L7 高职专科层，必须用其一，不得自造层名）",
    "currentDesc": "当前层次说明（约 30 字）",
    "next": "建议目标层次（七层固定之一，通常为 current 上一级：L4→L3→L2→L1）",
    "nextDesc": "目标说明（约 30 字）",
    "gapPoints": "预估差距分数（如 15–25）"
  }'),
  version = '6',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%"current": "当前层次名（如 L3 双一流层）"%';

-- 1b) 追加 target 推断规则（放在注意事项尾部，避免破坏 JSON 结构）
UPDATE t_agent_prompt
SET content = REPLACE(content,
  '16. 表述纪律：画像用群体口吻（这个分段的孩子通常）不用个体判定；每条负面特征必配可执行改变动作；提分空间表述必带条件与周期（如按 XX 动作执行一个学期，目标 T5→T4）；闪光面不得省略，只讲问题不讲亮点即制造焦虑。\n17. 行动清单固定骨架（产品定版，必须按以下六条目生成 actions，不得增删条目、不得改分类与优先级；方括号内按 scores/tier/warning 推断的科目填空，无法推断时用对应科目名或 该生最需关注科目）：',
  '16. 表述纪律：画像用群体口吻（这个分段的孩子通常）不用个体判定；每条负面特征必配可执行改变动作；提分空间表述必带条件与周期（如按 XX 动作执行一个学期，目标 T5→T4）；闪光面不得省略，只讲问题不讲亮点即制造焦虑。\n16b. target 推断规则：current 由各科 tier 的最高分段决定（多数科目所在层）；next 选 current 上一级且差距合理的一层（如多数科在 T3→current=L3 双一流层→next=L2）；不得凭空自创层名；gapPoints 对应层间折算的分差（加分位合理性约束）。\n17. 行动清单固定骨架（产品定版，必须按以下六条目生成 actions，不得增删条目、不得改分类与优先级；方括号内按 scores/tier/warning 推断的科目填空，无法推断时用对应科目名或 该生最需关注科目）：'),
  version = '6',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%16. 表述纪律%'
  AND content NOT LIKE '%16b. target 推断规则%';

-- 2) 主表 v6：priority 定义加 note 字段
UPDATE t_agent_prompt
SET content = REPLACE(content,
  '"priority": [
    {
      "rank": "①|②|③|④|⑤|⑥",
      "subject": "科目名",
      "from": "当前段位（如 T5）",
      "to": "目标段位（如 T4 上沿→T3）",
      "points": "预估提分空间（如 +10 分以上）",
      "condition": "提分条件说明（约 25 字）"
    }
  ],',
  '"priority": [
    {
      "rank": "①|②|③|④|⑤|⑥",
      "subject": "科目名",
      "from": "当前段位（如 T5）",
      "to": "目标段位（如 T4 上沿→T3）",
      "points": "预估提分空间（如 +10 分以上）",
      "condition": "提分条件说明（约 25 字）",
      "note": "取舍建议（约 25 字，按该生成绩与整体结构给出：如 把增量时间投给化学，代价是数学不再追加投入、语文英语不搞突击）"
    }
  ]'),
  version = '6',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%"condition": "提分条件说明（约 25 字）"%'
  AND content NOT LIKE '%"note": "取舍建议%';

-- 3) 版本表新增 v6（基于主表最终 content）
INSERT INTO t_agent_prompt_version (agent_code, version, content, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '6', content, 'NOT_RUN', NOW(), 'system', NOW()
FROM t_agent_prompt
WHERE agent_code = 'xqzd_d1_report';

-- 4) 模板：3.4 底部静态小字 → AI 生成的 priority.note（each item）或整卡 note
UPDATE t_report_template
SET html_content = REPLACE(html_content,
  '<div class="mt-16 text-sm text-sub">取舍说清楚：把增量时间投给化学，代价是数学不再追加投入、语文英语不搞突击。</div>',
  '<div class="mt-16 text-sm text-sub"><#list ai.reportData.priority as pr><#if pr.note?? && pr.note?has_content>${pr.note}</#if></#list></div>')
WHERE template_code = 'shengxue_G1'
  AND html_content LIKE '%取舍说清楚：把增量时间投给化学%';