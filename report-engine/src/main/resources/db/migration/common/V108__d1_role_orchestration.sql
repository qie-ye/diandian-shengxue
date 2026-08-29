-- V108: T5-3 角色编排接入 —— shengxue_g1(D1) agent_config 切 [xqzd_d1_report(分析保留) + AG-02 班主任 + AG-04 结论撰写员]
-- 依据: tasks/T5-AG角色实施设计.md T5-3（"xqzd_d1_report 分析部分保留"）+ 防幻觉三铁律（AI 不产数，角色 Agent 只产文案）
-- 内容:
--   A) AG-02 prompt v1.0 -> v1.1: 输出键 portraits -> portraitComments
--      （DataBinder.mergeDeep 对数组是"后源整组替换"，不换键会整组覆盖硬数据 portraits）
--   B) agent_config -> 三 Agent 并行（outputKey=agentCode，fallback=MARKER 降级占位）:
--      t_atb_template(主表=发布态) / t_atb_template_version(v1.2 快照) / t_report_template(shengxue_G1, 生成管线 loadAgentConfig 读这里)
--   C) 树实例重绑 5 个核心组件（con_01_redlight/int_02_subject_card/act_01_weekplan/com_04_action_card/com_05_next_guide）:
--      agent 整包绑定 -> merge 深合并绑定（hard 分析数据 + 角色 Agent 文案共存，键不冲突）；
--      主表与版本表的 content 同步重绑（渲染读主表 atb.getContent()，版本表为发布快照）
--   D) 5 个组件定义模板 v+1: 渲染角色文案字段（均有 <#if ??> 守卫，Agent 降级时渲染与旧版完全一致）
-- 幂等: 版本号守卫 / NOT LIKE 守卫 / dataSource.type<>'merge' 守卫，重复执行零副作用
-- 回滚: V108_rollback.sql（从 atb_role_backup_v108 恢复全部旧值 + 删除新增版本行/变更日志）
-- 关联迁移: V107（用户并行工作，改 t_report_template 旧域，与本迁移无表交集）

-- 0) 备份（幂等）
CREATE TABLE IF NOT EXISTS atb_role_backup_v108 (
  scope VARCHAR(16) NOT NULL COMMENT 'VERSION/COMPONENT/PROMPT',
  code VARCHAR(80) NOT NULL,
  old_agent_config JSON NULL,
  old_content LONGTEXT NULL,
  old_payload LONGTEXT NULL,
  old_version VARCHAR(20) NULL,
  old_prompt_content LONGTEXT NULL,
  old_output_schema JSON NULL,
  backed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (scope, code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V108 角色编排迁移前备份';

INSERT IGNORE INTO atb_role_backup_v108 (scope, code, old_agent_config, old_content)
SELECT 'VERSION', 'shengxue_g1:v1.2', agent_config, content
FROM t_atb_template_version
WHERE template_code='shengxue_g1' AND version='v1.2'
  AND NOT EXISTS (SELECT 1 FROM atb_role_backup_v108 b WHERE b.scope='VERSION' AND b.code='shengxue_g1:v1.2');

INSERT IGNORE INTO atb_role_backup_v108 (scope, code, old_agent_config, old_content)
SELECT 'ATB_MAIN', 'shengxue_g1', agent_config, content
FROM t_atb_template
WHERE template_code='shengxue_g1'
  AND NOT EXISTS (SELECT 1 FROM atb_role_backup_v108 b WHERE b.scope='ATB_MAIN' AND b.code='shengxue_g1');

INSERT IGNORE INTO atb_role_backup_v108 (scope, code, old_agent_config)
SELECT 'REPORT_TPL', 'shengxue_G1', agent_config
FROM t_report_template
WHERE template_code='shengxue_G1'
  AND NOT EXISTS (SELECT 1 FROM atb_role_backup_v108 b WHERE b.scope='REPORT_TPL' AND b.code='shengxue_G1');

INSERT IGNORE INTO atb_role_backup_v108 (scope, code, old_payload, old_version)
SELECT 'COMPONENT', component_code, payload, version
FROM t_atb_component_definition
WHERE component_code IN ('int_02_subject_card','con_01_redlight','act_01_weekplan','com_04_action_card','com_05_next_guide')
  AND NOT EXISTS (SELECT 1 FROM atb_role_backup_v108 b WHERE b.scope='COMPONENT' AND b.code=component_code);

INSERT IGNORE INTO atb_role_backup_v108 (scope, code, old_prompt_content, old_output_schema, old_version)
SELECT 'PROMPT', 'ag_02_class_teacher', content, output_schema, version
FROM t_agent_prompt
WHERE agent_code='ag_02_class_teacher'
  AND NOT EXISTS (SELECT 1 FROM atb_role_backup_v108 b WHERE b.scope='PROMPT' AND b.code='ag_02_class_teacher');

-- A) AG-02 班主任 prompt v1.0 -> v1.1（输出键 portraits -> portraitComments）
UPDATE t_agent_prompt
SET content='## 角色
你是一位了解孩子日常状态的班主任，像开家长会一样跟家长说孩子：说逐科表现、说家庭怎么配合。

## 输入数据（只读，不得自造）
dataInstance（组件数据实例，数字一律由此注入，你不得自行产出任何数字）：
- portraits[]: 逐科画像 {subject 科目, tier 段位, title 类型, level 水平, quick 快速上分点, shine 闪光点}
- weekPlan[]: 周计划 {time, plan, note}
- actions[]: 行动清单 {title, who, when, items[]}
- habit: 习惯养成 {title, who, when, item}
copySkeleton: 文案骨架（事实+逻辑+结构，内容团队维护，只读）

## 输出格式
必须返回严格 JSON，不得包含任何额外文字或 markdown 标记。结构：
{
  "portraitComments": [{"subject": "数学", "comment": "人话点评，落到可观察行为"}],
  "weekPlanNote": "周计划总说（可观察）",
  "actionsNote": "行动提醒（家庭怎么配合）",
  "habitNote": "习惯引导（可观察）"
}

## 纪律（防幻觉三铁律）
1. 不产数：所有数字从 dataInstance 原样引用，禁止自造/估算数字；
2. 缺数即降级：字段缺失输出空串，禁止补写"圆话"；
3. 落到可观察家庭行为；禁贴负面标签；闪光面不得省略。
', output_schema='{"type": "object", "properties": {"weekPlanNote": {"type": "string"}, "actionsNote": {"type": "string"}, "habitNote": {"type": "string"}, "portraitComments": {"type": "array", "items": {"type": "object", "properties": {"subject": {"type": "string"}, "comment": {"type": "string"}}}}}}', version='v1.1', updated_by='SYSTEM', updated_at=NOW()
WHERE agent_code='ag_02_class_teacher' AND version='v1.0';

INSERT INTO t_agent_prompt_version
  (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT 'ag_02_class_teacher', 'v1.1', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt
WHERE agent_code='ag_02_class_teacher' AND version='v1.1'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version WHERE agent_code='ag_02_class_teacher' AND version='v1.1');

INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT 'ag_02_class_teacher', 'PUBLISH', 'v1.0', 'v1.1', 'v1.1', 'T5-3_ROLE_ORCHESTRATION', NULL, NULL, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt
WHERE agent_code='ag_02_class_teacher' AND version='v1.1'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log WHERE agent_code='ag_02_class_teacher' AND reason='T5-3_ROLE_ORCHESTRATION' AND to_version='v1.1');

-- B) agent_config -> 三 Agent 并行（分析保留 + 角色 Agent；三处配置源同步；NULL-safe 守卫）
UPDATE t_atb_template_version
SET agent_config='{"agents":[{"fallback":"MARKER","agentCode":"xqzd_d1_report","outputKey":"xqzd_d1_report","timeoutSeconds":45},{"fallback":"MARKER","agentCode":"ag_02_class_teacher","outputKey":"ag_02_class_teacher","timeoutSeconds":45},{"fallback":"MARKER","agentCode":"ag_04_conclusion_writer","outputKey":"ag_04_conclusion_writer","timeoutSeconds":45}],"retryTimes":1,"orchestrator":"generic_parallel"}'
WHERE template_code='shengxue_g1' AND version='v1.2'
  AND (agent_config IS NULL OR agent_config NOT LIKE '%ag_02_class_teacher%');

UPDATE t_atb_template
SET agent_config='{"agents":[{"fallback":"MARKER","agentCode":"xqzd_d1_report","outputKey":"xqzd_d1_report","timeoutSeconds":45},{"fallback":"MARKER","agentCode":"ag_02_class_teacher","outputKey":"ag_02_class_teacher","timeoutSeconds":45},{"fallback":"MARKER","agentCode":"ag_04_conclusion_writer","outputKey":"ag_04_conclusion_writer","timeoutSeconds":45}],"retryTimes":1,"orchestrator":"generic_parallel"}'
WHERE template_code='shengxue_g1'
  AND (agent_config IS NULL OR agent_config NOT LIKE '%ag_02_class_teacher%');

UPDATE t_report_template
SET agent_config='{"agents":[{"fallback":"MARKER","agentCode":"xqzd_d1_report","outputKey":"reportData","timeoutSeconds":120},{"fallback":"MARKER","agentCode":"ag_02_class_teacher","outputKey":"ag_02_class_teacher","timeoutSeconds":45},{"fallback":"MARKER","agentCode":"ag_04_conclusion_writer","outputKey":"ag_04_conclusion_writer","timeoutSeconds":45}],"retryTimes":1,"orchestrator":"generic_parallel"}'
WHERE template_code='shengxue_G1'
  AND (agent_config IS NULL OR agent_config NOT LIKE '%ag_02_class_teacher%');

-- C) 树实例重绑：agent 整包 -> merge（hard + 角色文案；componentCode 全树唯一已验证）
UPDATE t_atb_template_version
SET content = JSON_REPLACE(content,
  REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','con_01_redlight')),'componentCode','dataSource'),
  CAST('{"type":"merge","mergeMode":"deep","sources":[{"type":"agent","agentCode":"xqzd_d1_report"},{"type":"agent","agentCode":"ag_04_conclusion_writer"}]}' AS JSON))
WHERE template_code='shengxue_g1' AND version='v1.2'
  AND JSON_SEARCH(content,'one','con_01_redlight') IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(content, REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','con_01_redlight')),'componentCode','dataSource.type'))) = 'agent';

UPDATE t_atb_template_version
SET content = JSON_REPLACE(content,
  REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','int_02_subject_card')),'componentCode','dataSource'),
  CAST('{"type":"merge","mergeMode":"deep","sources":[{"type":"agent","agentCode":"xqzd_d1_report"},{"type":"agent","agentCode":"ag_02_class_teacher"}]}' AS JSON))
WHERE template_code='shengxue_g1' AND version='v1.2'
  AND JSON_SEARCH(content,'one','int_02_subject_card') IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(content, REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','int_02_subject_card')),'componentCode','dataSource.type'))) = 'agent';

UPDATE t_atb_template_version
SET content = JSON_REPLACE(content,
  REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','com_04_action_card')),'componentCode','dataSource'),
  CAST('{"type":"merge","mergeMode":"deep","sources":[{"type":"agent","agentCode":"xqzd_d1_report"},{"type":"agent","agentCode":"ag_02_class_teacher"}]}' AS JSON))
WHERE template_code='shengxue_g1' AND version='v1.2'
  AND JSON_SEARCH(content,'one','com_04_action_card') IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(content, REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','com_04_action_card')),'componentCode','dataSource.type'))) = 'agent';

UPDATE t_atb_template_version
SET content = JSON_REPLACE(content,
  REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','act_01_weekplan')),'componentCode','dataSource'),
  CAST('{"type":"merge","mergeMode":"deep","sources":[{"type":"agent","agentCode":"xqzd_d1_report"},{"type":"agent","agentCode":"ag_02_class_teacher"}]}' AS JSON))
WHERE template_code='shengxue_g1' AND version='v1.2'
  AND JSON_SEARCH(content,'one','act_01_weekplan') IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(content, REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','act_01_weekplan')),'componentCode','dataSource.type'))) = 'agent';

UPDATE t_atb_template_version
SET content = JSON_REPLACE(content,
  REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','com_05_next_guide')),'componentCode','dataSource'),
  CAST('{"type":"merge","mergeMode":"deep","sources":[{"type":"agent","agentCode":"xqzd_d1_report"},{"type":"agent","agentCode":"ag_04_conclusion_writer"}]}' AS JSON))
WHERE template_code='shengxue_g1' AND version='v1.2'
  AND JSON_SEARCH(content,'one','com_05_next_guide') IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(content, REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','com_05_next_guide')),'componentCode','dataSource.type'))) = 'agent';

UPDATE t_atb_template
SET content = JSON_REPLACE(content,
  REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','con_01_redlight')),'componentCode','dataSource'),
  CAST('{"type":"merge","mergeMode":"deep","sources":[{"type":"agent","agentCode":"xqzd_d1_report"},{"type":"agent","agentCode":"ag_04_conclusion_writer"}]}' AS JSON))
WHERE template_code='shengxue_g1'
  AND JSON_SEARCH(content,'one','con_01_redlight') IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(content, REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','con_01_redlight')),'componentCode','dataSource.type'))) = 'agent';

UPDATE t_atb_template
SET content = JSON_REPLACE(content,
  REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','int_02_subject_card')),'componentCode','dataSource'),
  CAST('{"type":"merge","mergeMode":"deep","sources":[{"type":"agent","agentCode":"xqzd_d1_report"},{"type":"agent","agentCode":"ag_02_class_teacher"}]}' AS JSON))
WHERE template_code='shengxue_g1'
  AND JSON_SEARCH(content,'one','int_02_subject_card') IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(content, REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','int_02_subject_card')),'componentCode','dataSource.type'))) = 'agent';

UPDATE t_atb_template
SET content = JSON_REPLACE(content,
  REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','com_04_action_card')),'componentCode','dataSource'),
  CAST('{"type":"merge","mergeMode":"deep","sources":[{"type":"agent","agentCode":"xqzd_d1_report"},{"type":"agent","agentCode":"ag_02_class_teacher"}]}' AS JSON))
WHERE template_code='shengxue_g1'
  AND JSON_SEARCH(content,'one','com_04_action_card') IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(content, REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','com_04_action_card')),'componentCode','dataSource.type'))) = 'agent';

UPDATE t_atb_template
SET content = JSON_REPLACE(content,
  REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','act_01_weekplan')),'componentCode','dataSource'),
  CAST('{"type":"merge","mergeMode":"deep","sources":[{"type":"agent","agentCode":"xqzd_d1_report"},{"type":"agent","agentCode":"ag_02_class_teacher"}]}' AS JSON))
WHERE template_code='shengxue_g1'
  AND JSON_SEARCH(content,'one','act_01_weekplan') IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(content, REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','act_01_weekplan')),'componentCode','dataSource.type'))) = 'agent';

UPDATE t_atb_template
SET content = JSON_REPLACE(content,
  REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','com_05_next_guide')),'componentCode','dataSource'),
  CAST('{"type":"merge","mergeMode":"deep","sources":[{"type":"agent","agentCode":"xqzd_d1_report"},{"type":"agent","agentCode":"ag_04_conclusion_writer"}]}' AS JSON))
WHERE template_code='shengxue_g1'
  AND JSON_SEARCH(content,'one','com_05_next_guide') IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(content, REPLACE(JSON_UNQUOTE(JSON_SEARCH(content,'one','com_05_next_guide')),'componentCode','dataSource.type'))) = 'agent';

-- D) 组件定义 payload v+1：模板渲染角色文案字段（全部 <#if ??> 守卫，Agent 降级时渲染与旧版一致）
UPDATE t_atb_component_definition
SET payload='{"meta":{"slot":"L3","title":"逐科细看卡","family":"INT","elementId":"INT-02","constraint":"tier 以 scores 字段为准，禁止硬编实分数；缺数降级；不编造","contentDef":"六科结构诊断 + 逐科画像（tier/快速上分/闪光点）","dataSource":{"db":"DB-02","contract":"diagnosis/portraits[]"},"focusDomain":"C","copyProducer":"AG-02","presentClass":"R-L"},"name":"逐科细看卡","category":"business","template":"<div class=\"atb-card atb-card--agent atb-tone--${(style.tone!''default'')} atb-width--${(style.width!''wide'')}\"><h3 class=\"atb-card__title\">${props.title!''逐科细看''}</h3><#if data??><#if data.diagnosis??><div class=\"atb-card__body\">${data.diagnosis}</div></#if><#if data.portraits?? && data.portraits?has_content><#list data.portraits as pt><div class=\"atb-subject\"><div class=\"atb-subject__head\"><b>${(pt.subject)!''''}</b><span class=\"atb-pill\">${(pt.tier)!''''}</span></div><#if pt.title??><div class=\"atb-subject__title\">${pt.title}</div></#if><#if pt.quick??><div class=\"atb-subject__line\"><span class=\"atb-subject__k\">快速上分</span>${pt.quick}</div></#if><#if pt.shine??><div class=\"atb-subject__line\"><span class=\"atb-subject__k\">闪光点</span>${pt.shine}</div></#if><#if data.portraitComments?? && data.portraitComments?has_content><#list data.portraitComments as pc><#if pc.comment?? && pc.subject?? && pc.subject == (pt.subject)!''''><div class=\"atb-subject__line\"><span class=\"atb-subject__k\">班主任点评</span>${pc.comment}</div></#if></#list></#if></div></#list><#else><div class=\"atb-degraded\">逐科画像暂未生成。</div></#if><#else><div class=\"atb-degraded\">该板块暂未生成。</div></#if></div>","container":false,"dataSchema":{"type":"object","properties":{"diagnosis":{"type":"string"},"portraits":{"type":"array","items":{"type":"object","properties":{"tier":{"type":"string"},"quick":{"type":"string"},"shine":{"type":"string"},"title":{"type":"string"},"subject":{"type":"string"}}}},"portraitComments":{"type":"array","items":{"type":"object","properties":{"subject":{"type":"string"},"comment":{"type":"string"}}}}}},"sampleData":{"diagnosis":"六科呈稳定型，主科带动明显，选科结构合理。","portraits":[{"tier":"T2","quick":"压轴题专项突破，每周 2 次限时训练。","shine":"计算准确，思路清晰。","title":"潜力上分型","subject":"数学"}]},"description":"六科结构诊断 + 逐科画像（subject/tier/title/quick/shine）；绑定 xqzd_d1_report 整包；T5-3: merge 绑定(hard 整包 + AG-02 文案)，逐科点评来自班主任 Agent","propsSchema":{"type":"object","required":[],"properties":{"title":{"type":"string","title":"卡片标题","default":"逐科细看","maxLength":30}}},"rendererKey":"freemarker","styleSchema":{"type":"object","properties":{"tone":{"enum":["default","primary","warn","success"],"type":"enum","title":"色调","default":"default"},"width":{"enum":["normal","wide","full"],"type":"enum","title":"宽度","default":"normal"}}},"defaultProps":{"title":"逐科细看"},"componentCode":"int_02_subject_card","allowedChildren":[]}', version='v1.1', updated_by='SYSTEM', updated_at=NOW()
WHERE component_code='int_02_subject_card' AND version='v1.0';

INSERT INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
SELECT component_code, version, payload, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code='int_02_subject_card' AND version='v1.1'
  AND NOT EXISTS (SELECT 1 FROM t_atb_component_definition_version WHERE component_code='int_02_subject_card' AND version='v1.1');

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT 'int_02_subject_card', 'PUBLISH', 'v1.0', 'v1.1', 'v1.1', 'T5-3_ROLE_ORCHESTRATION', NULL, NULL, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code='int_02_subject_card' AND version='v1.1'
  AND NOT EXISTS (SELECT 1 FROM t_atb_component_change_log WHERE component_code='int_02_subject_card' AND reason='T5-3_ROLE_ORCHESTRATION' AND to_version='v1.1');

UPDATE t_atb_component_definition
SET payload='{"componentCode":"con_01_redlight","name":"红绿灯总评","category":"business","description":"核心结论三态总评：适应指数灯态(status: success/warning/danger) + 核心结论 + 最需关注；绑定 xqzd_d1_report 整包；T5-3: merge 绑定(hard 整包 + AG-04 文案)，一句话结论/应对来自结论撰写员","container":false,"allowedChildren":[],"rendererKey":"freemarker","template":"<#assign tone=(style.tone!''default'')><#assign lightColor=''#94a3b8''><#if data?? && data.adaptability??><#assign st=(data.adaptability.status)!''''><#if st==''success''><#assign tone=''success''><#assign lightColor=''#16a34a''><#elseif st==''warning''><#assign tone=''warn''><#assign lightColor=''#d97706''><#elseif st==''danger''><#assign tone=''warn''><#assign lightColor=''#dc2626''><#elseif data.adaptability.level??><#if data.adaptability.level==''GREEN''><#assign tone=''success''><#assign lightColor=''#16a34a''><#elseif data.adaptability.level==''YELLOW''><#assign tone=''warn''><#assign lightColor=''#d97706''><#elseif data.adaptability.level==''RED''><#assign tone=''warn''><#assign lightColor=''#dc2626''></#if></#if></#if><div class=\"atb-card atb-card--agent atb-tone--${tone} atb-width--${(style.width!''normal'')}\"><h3 class=\"atb-card__title\">${props.title!''核心结论''}</h3><#if data??><#if data.adaptability??><div class=\"atb-light-row\"><span class=\"atb-light\" style=\"background:${lightColor}\"></span><span>适应指数：${(data.adaptability.label)!''待生成''}</span></div><#if data.adaptability.trend??><div class=\"atb-light-trend\">${data.adaptability.trend}</div></#if></#if><#if data.summary??><div class=\"atb-card__body\">${data.summary}</div></#if><#if data.warning?? && data.warning.subject??><div class=\"atb-warning\"><strong>最需关注：</strong>${data.warning.subject}</div></#if><#if data.conclusion?? && data.conclusion?has_content><div class=\"atb-card__body\"><strong>一句话结论：</strong>${data.conclusion}</div></#if><#if data.warningLine?? && data.warningLine?has_content><div class=\"atb-warning\"><strong>应对：</strong>${data.warningLine}</div></#if><#else><div class=\"atb-degraded\">该板块暂未生成。</div></#if></div>","propsSchema":{"type":"object","properties":{"title":{"type":"string","title":"卡片标题","maxLength":30,"default":"核心结论"}},"required":[]},"defaultProps":{"title":"核心结论"},"dataSchema":{"type":"object","properties":{"summary":{"type":"string"},"adaptability":{"type":"object","properties":{"label":{"type":"string"},"status":{"type":"enum","enum":["success","warning","danger"]},"trend":{"type":"string"}}},"warning":{"type":"object","properties":{"subject":{"type":"string"}}},"conclusion":{"type":"string"},"warningLine":{"type":"string"}}},"styleSchema":{"type":"object","properties":{"tone":{"type":"enum","title":"色调","enum":["default","primary","warn","success"],"default":"default"},"width":{"type":"enum","title":"宽度","enum":["normal","wide","full"],"default":"normal"}}},"sampleData":{"summary":"整体学习状态良好，核心是保持节奏。","adaptability":{"score":86,"status":"success","label":"绿点","trend":"稳步上升，主科带动明显。"},"warning":{"subject":"数学"}},"meta":{"elementId":"CON-01","family":"CON","focusDomain":"B","slot":"L1","title":"红绿灯总评","contentDef":"三态判定（适应/预警）+ 核心结论摘要 + 最需关注","presentClass":"R-S","constraint":"灯态由 adaptability.status 驱动（success/warning/danger）；缺数走降级；不编造","dataSource":{"db":"DB-02/03","contract":"summary/adaptability/warning"},"copyProducer":"AG-04"}}', version='v1.2', updated_by='SYSTEM', updated_at=NOW()
WHERE component_code='con_01_redlight' AND version='v1.1';

INSERT INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
SELECT component_code, version, payload, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code='con_01_redlight' AND version='v1.2'
  AND NOT EXISTS (SELECT 1 FROM t_atb_component_definition_version WHERE component_code='con_01_redlight' AND version='v1.2');

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT 'con_01_redlight', 'PUBLISH', 'v1.1', 'v1.2', 'v1.2', 'T5-3_ROLE_ORCHESTRATION', NULL, NULL, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code='con_01_redlight' AND version='v1.2'
  AND NOT EXISTS (SELECT 1 FROM t_atb_component_change_log WHERE component_code='con_01_redlight' AND reason='T5-3_ROLE_ORCHESTRATION' AND to_version='v1.2');

UPDATE t_atb_component_definition
SET payload='{"meta":{"slot":"L3","title":"周计划表卡","family":"ACT","elementId":"ACT-01","constraint":"计划可执行（含时间/内容）；不为填满而堆任务","contentDef":"一张能执行的周表（每天 2-3 项具体安排）","dataSource":{"db":"DB-01","contract":"weekPlan[]"},"focusDomain":"H","copyProducer":"AG-02","presentClass":"R-L"},"name":"周计划表卡","category":"business","template":"<div class=\"atb-card atb-card--agent atb-tone--${(style.tone!''default'')} atb-width--${(style.width!''wide'')}\"><h3 class=\"atb-card__title\">${props.title!''一张能执行的周表''}</h3><#if data?? && data.weekPlan?? && data.weekPlan?has_content><table class=\"atb-table\"><tbody><#list data.weekPlan as wk><tr><td class=\"atb-wk__time\">${(wk.time)!''''}</td><td>${(wk.plan)!''''}<#if wk.note??><div class=\"atb-wk__note\">${wk.note}</div></#if></td></tr></#list></tbody></table><#else><div class=\"atb-degraded\">周计划表暂未生成。</div></#if><#if data.weekPlanNote?? && data.weekPlanNote?has_content><div class=\"atb-card__body\"><strong>本周总说：</strong>${data.weekPlanNote}</div></#if></div>","container":false,"dataSchema":{"type":"object","properties":{"weekPlan":{"type":"array","items":{"type":"object","properties":{"note":{"type":"string"},"plan":{"type":"string"},"time":{"type":"string"}}}},"weekPlanNote":{"type":"string"}}},"sampleData":{"weekPlan":[{"note":"限时 40 分钟/次","plan":"数学压轴题专项 3 天","time":"周一至周三"}]},"description":"一张能执行的周表（weekPlan: time/plan/note）；绑定 xqzd_d1_report 整包；T5-3: merge 绑定(hard 整包 + AG-02 文案)，本周总说来自班主任 Agent","propsSchema":{"type":"object","required":[],"properties":{"title":{"type":"string","title":"卡片标题","default":"一张能执行的周表","maxLength":30}}},"rendererKey":"freemarker","styleSchema":{"type":"object","properties":{"tone":{"enum":["default","primary","warn","success"],"type":"enum","title":"色调","default":"default"},"width":{"enum":["normal","wide","full"],"type":"enum","title":"宽度","default":"normal"}}},"defaultProps":{"title":"一张能执行的周表"},"componentCode":"act_01_weekplan","allowedChildren":[]}', version='v1.1', updated_by='SYSTEM', updated_at=NOW()
WHERE component_code='act_01_weekplan' AND version='v1.0';

INSERT INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
SELECT component_code, version, payload, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code='act_01_weekplan' AND version='v1.1'
  AND NOT EXISTS (SELECT 1 FROM t_atb_component_definition_version WHERE component_code='act_01_weekplan' AND version='v1.1');

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT 'act_01_weekplan', 'PUBLISH', 'v1.0', 'v1.1', 'v1.1', 'T5-3_ROLE_ORCHESTRATION', NULL, NULL, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code='act_01_weekplan' AND version='v1.1'
  AND NOT EXISTS (SELECT 1 FROM t_atb_component_change_log WHERE component_code='act_01_weekplan' AND reason='T5-3_ROLE_ORCHESTRATION' AND to_version='v1.1');

UPDATE t_atb_component_definition
SET payload='{"meta":{"slot":"L3","title":"行动清单卡","family":"COM","elementId":"COM-04","constraint":"行动可执行（时间/执行人/步骤）；P0 优先；不空泛","contentDef":"本周行动（P0 优先）+ 习惯养成一件事","dataSource":{"db":"DB-01/02","contract":"actions[]/habit"},"focusDomain":"基座","copyProducer":"AG-01/AG-02","presentClass":"R-L"},"name":"行动清单卡","category":"business","template":"<div class=\"atb-card atb-card--agent atb-tone--${(style.tone!''default'')} atb-width--${(style.width!''normal'')}\"><h3 class=\"atb-card__title\">${props.title!''本周行动''}</h3><#if data??><#if data.actions?? && data.actions?has_content><#list data.actions as ac><div class=\"atb-action\"><div class=\"atb-action__title\">${(ac.title)!''''}</div><#if ac.who??><div class=\"atb-action__meta\"><span class=\"atb-action__k\">执行人</span>${ac.who}</div></#if><#if ac.when??><div class=\"atb-action__meta\"><span class=\"atb-action__k\">时间</span>${ac.when}</div></#if><#if ac.items?? && ac.items?has_content><ul class=\"atb-action__items\"><#list ac.items as it><li>${it}</li></#list></ul></#if></div></#list><#else><div class=\"atb-degraded\">行动清单暂未生成。</div></#if><#if data.habit?? && data.habit.item??><div class=\"atb-habit\"><#if data.habit.title??><div class=\"atb-habit__title\">${data.habit.title}</div></#if><div class=\"atb-habit__item\">${data.habit.item}</div></div></#if><#if data.actionsNote?? && data.actionsNote?has_content><div class=\"atb-action__meta\"><span class=\"atb-action__k\">班主任提醒</span>${data.actionsNote}</div></#if><#if data.habitNote?? && data.habitNote?has_content><div class=\"atb-action__meta\"><span class=\"atb-action__k\">习惯引导</span>${data.habitNote}</div></#if><#else><div class=\"atb-degraded\">该板块暂未生成。</div></#if></div>","container":false,"dataSchema":{"type":"object","properties":{"habit":{"type":"object","properties":{"item":{"type":"string"},"title":{"type":"string"}}},"actions":{"type":"array","items":{"type":"object","properties":{"who":{"type":"string"},"when":{"type":"string"},"items":{"type":"array","items":{"type":"string"}},"title":{"type":"string"}}}},"actionsNote":{"type":"string"},"habitNote":{"type":"string"}}},"sampleData":{"habit":{"item":"固定 21:00 前打卡，每周家庭回顾一次。","title":"每天 15 分钟错题复盘"},"actions":[{"who":"学生/家长","when":"周一","items":["整理上周错题 10 题","预约老师答疑"],"title":"跟老师沟通错题本用法"}]},"description":"本周行动（actions: title/who/when/items[]）+ 习惯养成（habit）；绑定 xqzd_d1_report 整包；T5-3: merge 绑定(hard 整包 + AG-02 文案)，班主任提醒/习惯引导来自班主任 Agent","propsSchema":{"type":"object","required":[],"properties":{"title":{"type":"string","title":"卡片标题","default":"本周行动","maxLength":30}}},"rendererKey":"freemarker","styleSchema":{"type":"object","properties":{"tone":{"enum":["default","primary","warn","success"],"type":"enum","title":"色调","default":"default"},"width":{"enum":["normal","wide","full"],"type":"enum","title":"宽度","default":"normal"}}},"defaultProps":{"title":"本周行动"},"componentCode":"com_04_action_card","allowedChildren":[]}', version='v1.1', updated_by='SYSTEM', updated_at=NOW()
WHERE component_code='com_04_action_card' AND version='v1.0';

INSERT INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
SELECT component_code, version, payload, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code='com_04_action_card' AND version='v1.1'
  AND NOT EXISTS (SELECT 1 FROM t_atb_component_definition_version WHERE component_code='com_04_action_card' AND version='v1.1');

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT 'com_04_action_card', 'PUBLISH', 'v1.0', 'v1.1', 'v1.1', 'T5-3_ROLE_ORCHESTRATION', NULL, NULL, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code='com_04_action_card' AND version='v1.1'
  AND NOT EXISTS (SELECT 1 FROM t_atb_component_change_log WHERE component_code='com_04_action_card' AND reason='T5-3_ROLE_ORCHESTRATION' AND to_version='v1.1');

UPDATE t_atb_component_definition
SET payload='{"meta":{"slot":"L3","title":"下一步引导卡","family":"COM","elementId":"COM-05","constraint":"只列可购可用的真实配套；不夸大关联","contentDef":"推荐配套报告/功能入口（1-3 个）","dataSource":{"db":"-","contract":"next[]"},"focusDomain":"基座","copyProducer":"AG-04","presentClass":"R-L"},"name":"下一步引导卡","category":"business","template":"<div class=\"atb-card atb-card--agent atb-tone--${(style.tone!''primary'')} atb-width--${(style.width!''normal'')}\"><h3 class=\"atb-card__title\">${props.title!''下一步''}</h3><#if data?? && data.next?? && data.next?has_content><#list data.next as nx><div class=\"atb-next\"><div class=\"atb-next__head\"><b>${(nx.product)!''''}</b><#if nx.price??><span class=\"atb-pill\">${nx.price}</span></#if></div><#if nx.desc??><div class=\"atb-next__desc\">${nx.desc}</div></#if><#if nx.relation??><div class=\"atb-next__rel\">${nx.relation}</div></#if></div></#list><#else><div class=\"atb-degraded\">暂无推荐。</div></#if><#if data.nextGuide?? && data.nextGuide?has_content><div class=\"atb-next__desc\"><strong>下一步：</strong>${data.nextGuide}</div></#if></div>","container":false,"dataSchema":{"type":"object","properties":{"next":{"type":"array","items":{"type":"object","properties":{"desc":{"type":"string"},"price":{"type":"string"},"product":{"type":"string"},"relation":{"type":"string"}}}},"nextGuide":{"type":"string"}}},"sampleData":{"next":[{"desc":"跟进下轮考试变化。","price":"19 元/次","product":"二诊后动态追踪报告","relation":"基于本次定位的下一阶段预测"}]},"description":"推荐配套报告/功能（next: product/price/relation/desc）；绑定 xqzd_d1_report 整包；T5-3: merge 绑定(hard 整包 + AG-04 文案)，下一步引导来自结论撰写员","propsSchema":{"type":"object","required":[],"properties":{"title":{"type":"string","title":"卡片标题","default":"下一步","maxLength":30}}},"rendererKey":"freemarker","styleSchema":{"type":"object","properties":{"tone":{"enum":["default","primary","warn","success"],"type":"enum","title":"色调","default":"default"},"width":{"enum":["normal","wide","full"],"type":"enum","title":"宽度","default":"normal"}}},"defaultProps":{"title":"下一步"},"componentCode":"com_05_next_guide","allowedChildren":[]}', version='v1.1', updated_by='SYSTEM', updated_at=NOW()
WHERE component_code='com_05_next_guide' AND version='v1.0';

INSERT INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
SELECT component_code, version, payload, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code='com_05_next_guide' AND version='v1.1'
  AND NOT EXISTS (SELECT 1 FROM t_atb_component_definition_version WHERE component_code='com_05_next_guide' AND version='v1.1');

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT 'com_05_next_guide', 'PUBLISH', 'v1.0', 'v1.1', 'v1.1', 'T5-3_ROLE_ORCHESTRATION', NULL, NULL, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code='com_05_next_guide' AND version='v1.1'
  AND NOT EXISTS (SELECT 1 FROM t_atb_component_change_log WHERE component_code='com_05_next_guide' AND reason='T5-3_ROLE_ORCHESTRATION' AND to_version='v1.1');

