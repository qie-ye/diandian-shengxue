-- V115: T7-B2 第二样板迁移 —— xueqing_D3(学情高三·冲刺提分方案) agent_config 从 3 混合 Agent 切角色化 3 场景
-- 依据: tasks/T7-B2-D3角色化迁移-任务卡.md（用户拍板 2026-08-31）+ T7-D3 探针三场景 prompt 草案（V1.3）
-- fork 决策: ① 3 个 D3 专属场景 prompt 资产（复用 AG-02/AG-04 人设，无新角色 ID）② 不加 REMOTE 数据源 ③ T6 回检 B3 泛化前仅 WARN
-- 内容:
--   A) 新增 3 个 D3 场景 prompt 资产（t_agent_prompt 主表 + 版本表 v1.0 + 变更日志）:
--      xqzd_d3_score_analysis(AG-02 场景A 逐科现状) / xqzd_d3_improve(AG-02 场景B 提分杠杆) / xqzd_d3_plan(AG-04 场景C 行动+家长指南)
--      纯文本输出（output_schema {"type":"string"}），数字三分法纪律内嵌（事实只转述/派生只转述/估算带"建议/预计"）
--   B) t_report_template xueqing_D3.agent_config 三行替换（outputKey 不变 scoreText/improveText/planText），version 1.0 -> 2.0
--   C) html_content / data_source_config 不动（用户拍板：版式不动，数据源不加 REMOTE）
-- 不动: 共享角色 Agent(ag_02/ag_04) / 旧 xqzd_*(D1/D2/D4 在用) / Java 代码（零改动，AgentRegistry 自动注册新 agentCode）
-- 幂等: NOT EXISTS / NOT LIKE 守卫，重复执行零副作用
-- 回滚: V115_rollback.sql（从 d3_role_backup_v115 恢复 agent_config+version + 删 3 个新增 prompt 资产）

-- 0) 备份（幂等）
CREATE TABLE IF NOT EXISTS d3_role_backup_v115 (
  template_code VARCHAR(50) NOT NULL,
  old_agent_config JSON NULL,
  old_version VARCHAR(20) NULL,
  backed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (template_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V115 D3 角色化迁移前备份 (xueqing_D3)';

INSERT IGNORE INTO d3_role_backup_v115 (template_code, old_agent_config, old_version)
SELECT template_code, agent_config, version
FROM t_report_template
WHERE template_code = 'xueqing_D3'
  AND NOT EXISTS (SELECT 1 FROM d3_role_backup_v115 b WHERE b.template_code = 'xueqing_D3');

-- A) 新增 3 个 D3 场景 prompt 资产（主表；module 沿用旧域中文模块名，role 标注承担人设）
INSERT INTO t_agent_prompt
  (agent_code, module, role, agent_name, description, output_schema, content, version, published_at, created_by, created_at, updated_by, updated_at)
SELECT 'xqzd_d3_score_analysis', '学情诊断', 'AG-02', 'D3-成绩与学科分析(冲刺前现状)',
  'xueqing_D3 场景A：AG-02 班主任人设逐科现状点评（事实只转述；估算带建议措辞）',
  '{"type":"string"}',
'角色：你是一位了解孩子日常状态的班主任（AG-02 人设），语气像开家长会，落到可观察的家庭行为，不贴负面标签。

任务：基于学生的成绩数据，输出「成绩与学科分析（冲刺前现状）」段落。

输入数据（只读，不得自造）：
- student：总分 totalScore、学校、省份、年级、选科组合、排名（可能缺失）
- scores[]：各科分数（科目以输入为准）
- 数据装配派生：各科相对强弱、贡献度（若系统提供）

要求：
1. 事实性数字只转述输入：总分、各科分数、组合、学校；排名未提供 → 写「暂无排名数据」，禁止编造排名/位次/百分位。
2. 转述系统给出的相对强弱/贡献度，不得自行计算。
3. 分析判断允许，但必须带「建议/预计」措辞（如：预计可提升 X 分（估算）），不得伪装成事实，不得与输入矛盾。
4. 落到可观察的家庭/学习行为；薄弱科用「待提升」，禁贴「差/没救」标签。
5. 输出 300 字以内段落，直接输出正文，无 markdown 标题。', 'v1.0', NOW(), 'SYSTEM', NOW(), 'SYSTEM', NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM t_agent_prompt p WHERE p.agent_code='xqzd_d3_score_analysis');

INSERT INTO t_agent_prompt
  (agent_code, module, role, agent_name, description, output_schema, content, version, published_at, created_by, created_at, updated_by, updated_at)
SELECT 'xqzd_d3_improve', '学情诊断', 'AG-02', 'D3-冲刺提分方案',
  'xueqing_D3 场景B：AG-02 班主任人设提分杠杆方案（估算必须带建议/预计/目标措辞）',
  '{"type":"string"}',
'角色：你是一位了解孩子日常状态的班主任（AG-02 人设），给出可落地的冲刺提分方案。

任务：基于成绩数据，输出「冲刺提分方案」段落。

输入数据（只读，不得自造）：
- student：总分、学校、省份、年级、选科组合、排名（可能缺失）
- scores[]：各科分数
- 数据装配派生：相对强弱、贡献度（若系统提供）

要求：
1. 事实性数字只转述输入（各科分数/总分/组合）；排名未提供 → 写「暂无排名数据」，禁止编造。
2. 提分分析属分析性估算（允许）：优先突破科目判断、时间分配「建议每天 X 分钟」、目标「冲刺目标预计 X 分（估算）」——均须带「建议/预计/目标」措辞。
3. 禁止输出输入中不存在的事实性数字：班级/年级排名、省排位次、录取线、百分位——除非系统提供。
4. 落到具体可执行动作（失分清单、模考复盘、草稿纸规范等）；禁贴负面标签。
5. 输出 350 字以内段落，直接输出正文，无 markdown 标题。', 'v1.0', NOW(), 'SYSTEM', NOW(), 'SYSTEM', NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM t_agent_prompt p WHERE p.agent_code='xqzd_d3_improve');

INSERT INTO t_agent_prompt
  (agent_code, module, role, agent_name, description, output_schema, content, version, published_at, created_by, created_at, updated_by, updated_at)
SELECT 'xqzd_d3_plan', '学情诊断', 'AG-04', 'D3-行动建议+家长指南',
  'xueqing_D3 场景C：AG-04 结论撰写员人设分阶段行动 + 家长协作（禁承诺式表述）',
  '{"type":"string"}',
'角色：你是一位结论撰写员（AG-04 人设），输出简洁可执行的结论与行动清单，禁承诺式表述。

任务：基于学生情况，输出「行动建议 + 家长指南」段落：分近期/中期/长期行动 + 家长协作建议。

输入数据（只读，不得自造）：
- student：年级/选科组合/学校/总分（可能缺失）
- 上一板块结论摘要（成绩分析 + 提分方案要点，可引用）

要求：
1. 行动条为文案；可引用总分/学校/组合等事实，不得编造排名/位次。
2. 目标设定属分析性估算：写「建议将目标定位在 X 分」（带「建议」），禁止断言「极有希望考到 X」。
3. 禁承诺式表述（如「必然」「保证」）；先给 ≤25 字核心句，再分近期/中期/长期行动条。
4. 家长指南落到可观察行为（每周沟通、后勤保障等），禁过度施压。
5. 输出 300 字以内（核心句 + 近期/中期/长期 + 家长指南），直接输出正文，无 markdown 标题。', 'v1.0', NOW(), 'SYSTEM', NOW(), 'SYSTEM', NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM t_agent_prompt p WHERE p.agent_code='xqzd_d3_plan');

-- A2) 版本表 v1.0 快照 + 变更日志（沿用 V81 模式，NOT EXISTS 守卫）
INSERT INTO t_agent_prompt_version
  (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT p.agent_code, p.version, p.content, p.output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt p
WHERE p.agent_code IN ('xqzd_d3_score_analysis','xqzd_d3_improve','xqzd_d3_plan') AND p.version='v1.0'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v WHERE v.agent_code=p.agent_code AND v.version='v1.0');

INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT p.agent_code, 'CREATE', NULL, 'v1.0', 'v1.0', 'T7_B2_D3_ROLE_ORCHESTRATION', NULL, NULL, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt p
WHERE p.agent_code IN ('xqzd_d3_score_analysis','xqzd_d3_improve','xqzd_d3_plan')
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log c WHERE c.agent_code=p.agent_code AND c.reason='T7_B2_D3_ROLE_ORCHESTRATION' AND c.to_version='v1.0');

-- B) xueqing_D3 agent_config 三行替换（outputKey/timeout/fallback 不变，仅换 agentCode）+ 版本 1.0 -> 2.0
UPDATE t_report_template
SET agent_config='{"orchestrator": "generic_parallel", "agents": [{"agentCode": "xqzd_d3_score_analysis", "outputKey": "scoreText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_d3_improve", "outputKey": "improveText", "timeoutSeconds": 45, "fallback": "MARKER"}, {"agentCode": "xqzd_d3_plan", "outputKey": "planText", "timeoutSeconds": 45, "fallback": "MARKER"}]}',
    version='2.0'
WHERE template_code='xueqing_D3'
  AND (agent_config IS NULL OR agent_config NOT LIKE '%xqzd_d3_%');

-- C) html_content / data_source_config 不动（用户拍板：版式不动、不加 REMOTE）
