-- V74: E1（志愿分析）ATB 装配组件升级（A4）
-- 依据: tasks/ATB组件覆盖核对表-修正版.md §四 A4（卡6/7 用升级后渲染器 + 卡8/9 数据形态补齐，用户拍板）
-- 变更:
--   1) salary_trend_chart/employment_trend_chart v1.1→v1.2: propsSchema + chartType(salary|employment) 区分薪资/就业图
--      （渲染器 SvgLineChartRenderer 增强，识别 zy_employment.employmentFallback 专业数据形态）
--   2) industry_bar_list/job_grid v1.0→v1.1: 模板兼容 zy_employment 嵌套分组（majorName+industries/jobs），保留扁平兼容
-- 兼容性: 全部加可选 props/可选数据形态 = 兼容 PASS
-- 回滚: V74_rollback.sql

-- 备份表
CREATE TABLE IF NOT EXISTS atb_comp_backup_v74 (
  component_code VARCHAR(64) NOT NULL PRIMARY KEY,
  version VARCHAR(32) NOT NULL,
  payload LONGTEXT NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V74 组件升级前备份';

INSERT IGNORE INTO atb_comp_backup_v74 (component_code, version, payload)
SELECT component_code, version, payload FROM t_atb_component_definition
WHERE component_code IN ('salary_trend_chart','employment_trend_chart','industry_bar_list','job_grid');

-- ============ 1) salary_trend_chart v1.1 -> v1.2 ============
INSERT IGNORE INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
VALUES
('salary_trend_chart', 'v1.2',
'{"name": "薪资趋势折线图", "category": "business", "template": null, "container": false, "dataSchema": {"type": "array", "items": {"type": "object", "required": [], "properties": {"name": {"type": "string"}, "label": {"type": "string"}, "value": {"type": "number"}, "points": {"type": "array", "items": {"type": "object", "required": ["label", "value"], "properties": {"label": {"type": "string"}, "value": {"type": "number"}}}}}}}, "sampleData": [{"name": "计算机", "points": [{"label": "应届", "value": 96000}, {"label": "三年", "value": 144000}, {"label": "五年", "value": 240000}]}, {"name": "软件工程", "points": [{"label": "应届", "value": 88000}, {"label": "三年", "value": 130000}, {"label": "五年", "value": 210000}]}], "description": "薪酬趋势折线（应届/三年/五年）。数据源：①多序列[{name,points:[{label,value}]}]；②单序列[{label,value}]；③chartType=salary 绑 zy_employment.employmentFallback（majorName+avgSalary/avgThreeSalary/avgFiveSalary，渲染器预计算坐标）", "propsSchema": {"type": "object", "required": [], "properties": {"title": {"type": "string", "title": "图表标题", "default": "薪酬趋势", "maxLength": 30}, "showLegend": {"type": "boolean", "title": "显示图例", "default": false}, "chartType": {"type": "enum", "title": "图表类型", "enum": ["salary", "employment"], "default": "salary"}}}, "rendererKey": "svg_line_chart", "styleSchema": {"type": "object", "properties": {"tone": {"enum": ["default", "primary", "warn", "success"], "type": "enum", "title": "色调", "default": "default"}}}, "defaultProps": {"title": "薪酬趋势", "showLegend": false, "chartType": "salary"}, "componentCode": "salary_trend_chart", "allowedChildren": []}',
'NOT_RUN', NOW(), 'SYSTEM', NOW());

UPDATE t_atb_component_definition
SET payload = '{"name": "薪资趋势折线图", "category": "business", "template": null, "container": false, "dataSchema": {"type": "array", "items": {"type": "object", "required": [], "properties": {"name": {"type": "string"}, "label": {"type": "string"}, "value": {"type": "number"}, "points": {"type": "array", "items": {"type": "object", "required": ["label", "value"], "properties": {"label": {"type": "string"}, "value": {"type": "number"}}}}}}}, "sampleData": [{"name": "计算机", "points": [{"label": "应届", "value": 96000}, {"label": "三年", "value": 144000}, {"label": "五年", "value": 240000}]}, {"name": "软件工程", "points": [{"label": "应届", "value": 88000}, {"label": "三年", "value": 130000}, {"label": "五年", "value": 210000}]}], "description": "薪酬趋势折线（应届/三年/五年）。数据源：①多序列[{name,points:[{label,value}]}]；②单序列[{label,value}]；③chartType=salary 绑 zy_employment.employmentFallback（majorName+avgSalary/avgThreeSalary/avgFiveSalary，渲染器预计算坐标）", "propsSchema": {"type": "object", "required": [], "properties": {"title": {"type": "string", "title": "图表标题", "default": "薪酬趋势", "maxLength": 30}, "showLegend": {"type": "boolean", "title": "显示图例", "default": false}, "chartType": {"type": "enum", "title": "图表类型", "enum": ["salary", "employment"], "default": "salary"}}}, "rendererKey": "svg_line_chart", "styleSchema": {"type": "object", "properties": {"tone": {"enum": ["default", "primary", "warn", "success"], "type": "enum", "title": "色调", "default": "default"}}}, "defaultProps": {"title": "薪酬趋势", "showLegend": false, "chartType": "salary"}, "componentCode": "salary_trend_chart", "allowedChildren": []}',
    version = 'v1.2',
    updated_by = 'SYSTEM',
    updated_at = NOW()
WHERE component_code = 'salary_trend_chart';

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT component_code, 'PUBLISH', 'v1.1', 'v1.2', 'v1.2', NULL,
       (SELECT payload FROM atb_comp_backup_v74 b WHERE b.component_code = t_atb_component_definition.component_code),
       payload, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code = 'salary_trend_chart';

-- ============ 2) employment_trend_chart v1.1 -> v1.2 ============
INSERT IGNORE INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
VALUES
('employment_trend_chart', 'v1.2',
'{"name": "就业趋势折线图", "category": "business", "template": null, "container": false, "dataSchema": {"type": "array", "items": {"type": "object", "required": [], "properties": {"name": {"type": "string"}, "label": {"type": "string"}, "value": {"type": "number"}, "points": {"type": "array", "items": {"type": "object", "required": ["label", "value"], "properties": {"label": {"type": "string"}, "value": {"type": "number"}}}}}}}, "sampleData": [{"name": "计算机", "points": [{"label": "2023", "value": 92}, {"label": "2024", "value": 90}, {"label": "2025", "value": 88}]}, {"name": "软件工程", "points": [{"label": "2023", "value": 90}, {"label": "2024", "value": 87}, {"label": "2025", "value": 84}]}], "description": "就业率趋势折线（逐年）。数据源：①多序列[{name,points:[{label,value}]}]；②单序列[{label,value}]；③chartType=employment 绑 zy_employment.employmentFallback（majorName+employmentRate 或 empRateTrend，渲染器预计算坐标）", "propsSchema": {"type": "object", "required": [], "properties": {"title": {"type": "string", "title": "图表标题", "default": "就业趋势", "maxLength": 30}, "showLegend": {"type": "boolean", "title": "显示图例", "default": false}, "chartType": {"type": "enum", "title": "图表类型", "enum": ["salary", "employment"], "default": "salary"}}}, "rendererKey": "svg_line_chart", "styleSchema": {"type": "object", "properties": {"tone": {"enum": ["default", "primary", "warn", "success"], "type": "enum", "title": "色调", "default": "default"}}}, "defaultProps": {"title": "就业趋势", "showLegend": false, "chartType": "employment"}, "componentCode": "employment_trend_chart", "allowedChildren": []}',
'NOT_RUN', NOW(), 'SYSTEM', NOW());

UPDATE t_atb_component_definition
SET payload = '{"name": "就业趋势折线图", "category": "business", "template": null, "container": false, "dataSchema": {"type": "array", "items": {"type": "object", "required": [], "properties": {"name": {"type": "string"}, "label": {"type": "string"}, "value": {"type": "number"}, "points": {"type": "array", "items": {"type": "object", "required": ["label", "value"], "properties": {"label": {"type": "string"}, "value": {"type": "number"}}}}}}}, "sampleData": [{"name": "计算机", "points": [{"label": "2023", "value": 92}, {"label": "2024", "value": 90}, {"label": "2025", "value": 88}]}, {"name": "软件工程", "points": [{"label": "2023", "value": 90}, {"label": "2024", "value": 87}, {"label": "2025", "value": 84}]}], "description": "就业率趋势折线（逐年）。数据源：①多序列[{name,points:[{label,value}]}]；②单序列[{label,value}]；③chartType=employment 绑 zy_employment.employmentFallback（majorName+employmentRate 或 empRateTrend，渲染器预计算坐标）", "propsSchema": {"type": "object", "required": [], "properties": {"title": {"type": "string", "title": "图表标题", "default": "就业趋势", "maxLength": 30}, "showLegend": {"type": "boolean", "title": "显示图例", "default": false}, "chartType": {"type": "enum", "title": "图表类型", "enum": ["salary", "employment"], "default": "salary"}}}, "rendererKey": "svg_line_chart", "styleSchema": {"type": "object", "properties": {"tone": {"enum": ["default", "primary", "warn", "success"], "type": "enum", "title": "色调", "default": "default"}}}, "defaultProps": {"title": "就业趋势", "showLegend": false, "chartType": "employment"}, "componentCode": "employment_trend_chart", "allowedChildren": []}',
    version = 'v1.2',
    updated_by = 'SYSTEM',
    updated_at = NOW()
WHERE component_code = 'employment_trend_chart';

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT component_code, 'PUBLISH', 'v1.1', 'v1.2', 'v1.2', NULL,
       (SELECT payload FROM atb_comp_backup_v74 b WHERE b.component_code = t_atb_component_definition.component_code),
       payload, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code = 'employment_trend_chart';

-- ============ 3) industry_bar_list v1.0 -> v1.1 ============
INSERT IGNORE INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
VALUES
('industry_bar_list', 'v1.1',
'{"name": "行业分布条形列表", "category": "business", "template": "<div class=\\"atb-card atb-width--${(style.width!\\"normal\\")}\\"><#if props.title??><h3 class=\\"atb-card__title\\">${props.title}</h3></#if><#if data?? && data?is_sequence && data?has_content><#if (data?first.majorName)??><#list data as g><#if g.majorName??><div class=\\"atb-bar-row__group\\">${g.majorName}</div></#if><#list (g.industries![]) as row><div class=\\"atb-bar-row\\"><div class=\\"atb-bar-row__head\\"><span class=\\"atb-bar-row__name\\">${(row.name)!\\"\\"}</span><span class=\\"atb-bar-row__pct\\">${(row.pct)!0}%</span></div><div class=\\"atb-bar-row__track\\"><div class=\\"atb-bar-row__fill atb-tone-fill--${(style.tone!\\"primary\\")}\\" style=\\"width:${(row.pct)!0}%\\"></div></div></div></#list></#list><#else><#list data as row><div class=\\"atb-bar-row\\"><div class=\\"atb-bar-row__head\\"><span class=\\"atb-bar-row__name\\">${(row.name)!\\"\\"}</span><span class=\\"atb-bar-row__pct\\">${(row.pct)!0}%</span></div><div class=\\"atb-bar-row__track\\"><div class=\\"atb-bar-row__fill atb-tone-fill--${(style.tone!\\"primary\\")}\\" style=\\"width:${(row.pct)!0}%\\"></div></div></div></#list></#if><#else><div class=\\"atb-card__body\\">${data!\\"\\"}</div></#if></div>", "container": false, "dataSchema": {"type": "array", "items": {"type": "object", "required": [], "properties": {"majorName": {"type": "string"}, "industries": {"type": "array", "items": {"type": "object", "properties": {"pct": {"type": "number"}, "name": {"type": "string"}}}}, "pct": {"type": "number"}, "name": {"type": "string"}}}}, "sampleData": [{"pct": 34, "name": "互联网/软件"}, {"pct": 22, "name": "电子信息制造"}], "description": "行业去向占比条形列表。数据形态：①扁平 [{name,pct}]；②嵌套分组 [{majorName, industries:[{name,pct}]}]（zy_employment.majorIndustries）", "propsSchema": {"type": "object", "required": [], "properties": {"title": {"type": "string", "title": "卡片标题", "maxLength": 30}}}, "rendererKey": "freemarker", "styleSchema": {"type": "object", "properties": {"tone": {"enum": ["primary", "default", "warn", "success"], "type": "enum", "title": "色调", "default": "primary"}, "width": {"enum": ["normal", "wide", "full"], "type": "enum", "title": "宽度", "default": "normal"}}}, "defaultProps": {}, "componentCode": "industry_bar_list", "allowedChildren": []}',
'NOT_RUN', NOW(), 'SYSTEM', NOW());

UPDATE t_atb_component_definition
SET payload = '{"name": "行业分布条形列表", "category": "business", "template": "<div class=\\"atb-card atb-width--${(style.width!\\"normal\\")}\\"><#if props.title??><h3 class=\\"atb-card__title\\">${props.title}</h3></#if><#if data?? && data?is_sequence && data?has_content><#if (data?first.majorName)??><#list data as g><#if g.majorName??><div class=\\"atb-bar-row__group\\">${g.majorName}</div></#if><#list (g.industries![]) as row><div class=\\"atb-bar-row\\"><div class=\\"atb-bar-row__head\\"><span class=\\"atb-bar-row__name\\">${(row.name)!\\"\\"}</span><span class=\\"atb-bar-row__pct\\">${(row.pct)!0}%</span></div><div class=\\"atb-bar-row__track\\"><div class=\\"atb-bar-row__fill atb-tone-fill--${(style.tone!\\"primary\\")}\\" style=\\"width:${(row.pct)!0}%\\"></div></div></div></#list></#list><#else><#list data as row><div class=\\"atb-bar-row\\"><div class=\\"atb-bar-row__head\\"><span class=\\"atb-bar-row__name\\">${(row.name)!\\"\\"}</span><span class=\\"atb-bar-row__pct\\">${(row.pct)!0}%</span></div><div class=\\"atb-bar-row__track\\"><div class=\\"atb-bar-row__fill atb-tone-fill--${(style.tone!\\"primary\\")}\\" style=\\"width:${(row.pct)!0}%\\"></div></div></div></#list></#if><#else><div class=\\"atb-card__body\\">${data!\\"\\"}</div></#if></div>", "container": false, "dataSchema": {"type": "array", "items": {"type": "object", "required": [], "properties": {"majorName": {"type": "string"}, "industries": {"type": "array", "items": {"type": "object", "properties": {"pct": {"type": "number"}, "name": {"type": "string"}}}}, "pct": {"type": "number"}, "name": {"type": "string"}}}}, "sampleData": [{"pct": 34, "name": "互联网/软件"}, {"pct": 22, "name": "电子信息制造"}], "description": "行业去向占比条形列表。数据形态：①扁平 [{name,pct}]；②嵌套分组 [{majorName, industries:[{name,pct}]}]（zy_employment.majorIndustries）", "propsSchema": {"type": "object", "required": [], "properties": {"title": {"type": "string", "title": "卡片标题", "maxLength": 30}}}, "rendererKey": "freemarker", "styleSchema": {"type": "object", "properties": {"tone": {"enum": ["primary", "default", "warn", "success"], "type": "enum", "title": "色调", "default": "primary"}, "width": {"enum": ["normal", "wide", "full"], "type": "enum", "title": "宽度", "default": "normal"}}}, "defaultProps": {}, "componentCode": "industry_bar_list", "allowedChildren": []}',
    version = 'v1.1',
    updated_by = 'SYSTEM',
    updated_at = NOW()
WHERE component_code = 'industry_bar_list';

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT component_code, 'PUBLISH', 'v1.0', 'v1.1', 'v1.1', NULL,
       (SELECT payload FROM atb_comp_backup_v74 b WHERE b.component_code = t_atb_component_definition.component_code),
       payload, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code = 'industry_bar_list';

-- ============ 4) job_grid v1.0 -> v1.1 ============
INSERT IGNORE INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
VALUES
('job_grid', 'v1.1',
'{"name": "职位推荐网格", "category": "business", "template": "<div class=\\"atb-card atb-width--${(style.width!\\"normal\\")}\\"><#if props.title??><h3 class=\\"atb-card__title\\">${props.title}</h3></#if><#if data?? && data?is_sequence && data?has_content><#if (data?first.majorName)??><#list data as g><#if g.majorName??><div class=\\"atb-job-grid__group\\">${g.majorName}</div></#if><div class=\\"atb-job-grid\\"><#list (g.jobs![]) as job><div class=\\"atb-job-card\\"><div class=\\"atb-job-card__name\\">${(job.name)!\\"\\"}</div><#if (job.salary)??><div class=\\"atb-job-card__salary\\">${job.salary}</div></#if><#if (job.tags)??><div class=\\"atb-job-card__tags\\"><#list job.tags as t><span class=\\"atb-tag\\">${t}</span></#list></div></#if></div></#list></div></#list><#else><div class=\\"atb-job-grid\\"><#list data as job><div class=\\"atb-job-card\\"><div class=\\"atb-job-card__name\\">${(job.name)!\\"\\"}</div><#if (job.salary)??><div class=\\"atb-job-card__salary\\">${job.salary}</div></#if><#if (job.tags)??><div class=\\"atb-job-card__tags\\"><#list job.tags as t><span class=\\"atb-tag\\">${t}</span></#list></div></#if></div></#list></div></#if><#else><div class=\\"atb-card__body\\">${data!\\"\\"}</div></#if></div>", "container": false, "dataSchema": {"type": "array", "items": {"type": "object", "required": [], "properties": {"majorName": {"type": "string"}, "jobs": {"type": "array", "items": {"type": "object", "properties": {"name": {"type": "string"}, "tags": {"type": "array", "items": {"type": "string"}}, "salary": {"type": "string"}}}}, "name": {"type": "string"}, "tags": {"type": "array", "items": {"type": "string"}}, "salary": {"type": "string"}}}}, "sampleData": [{"name": "算法工程师", "tags": ["硕士优先", "大厂"], "salary": "25k-45k"}, {"name": "软件开发", "tags": ["需求量大"], "salary": "15k-28k"}], "description": "对口职位 2 列卡片网格。数据形态：①扁平 [{name,salary,tags[]}]；②嵌套分组 [{majorName, jobs:[{name,salary,tags[]}]}]（zy_employment.majorJobs）", "propsSchema": {"type": "object", "required": [], "properties": {"title": {"type": "string", "title": "卡片标题", "maxLength": 30}}}, "rendererKey": "freemarker", "styleSchema": {"type": "object", "properties": {"tone": {"enum": ["default", "primary", "warn", "success"], "type": "enum", "title": "色调", "default": "default"}, "width": {"enum": ["normal", "wide", "full"], "type": "enum", "title": "宽度", "default": "normal"}}}, "defaultProps": {}, "componentCode": "job_grid", "allowedChildren": []}',
'NOT_RUN', NOW(), 'SYSTEM', NOW());

UPDATE t_atb_component_definition
SET payload = '{"name": "职位推荐网格", "category": "business", "template": "<div class=\\"atb-card atb-width--${(style.width!\\"normal\\")}\\"><#if props.title??><h3 class=\\"atb-card__title\\">${props.title}</h3></#if><#if data?? && data?is_sequence && data?has_content><#if (data?first.majorName)??><#list data as g><#if g.majorName??><div class=\\"atb-job-grid__group\\">${g.majorName}</div></#if><div class=\\"atb-job-grid\\"><#list (g.jobs![]) as job><div class=\\"atb-job-card\\"><div class=\\"atb-job-card__name\\">${(job.name)!\\"\\"}</div><#if (job.salary)??><div class=\\"atb-job-card__salary\\">${job.salary}</div></#if><#if (job.tags)??><div class=\\"atb-job-card__tags\\"><#list job.tags as t><span class=\\"atb-tag\\">${t}</span></#list></div></#if></div></#list></div></#list><#else><div class=\\"atb-job-grid\\"><#list data as job><div class=\\"atb-job-card\\"><div class=\\"atb-job-card__name\\">${(job.name)!\\"\\"}</div><#if (job.salary)??><div class=\\"atb-job-card__salary\\">${job.salary}</div></#if><#if (job.tags)??><div class=\\"atb-job-card__tags\\"><#list job.tags as t><span class=\\"atb-tag\\">${t}</span></#list></div></#if></div></#list></div></#if><#else><div class=\\"atb-card__body\\">${data!\\"\\"}</div></#if></div>", "container": false, "dataSchema": {"type": "array", "items": {"type": "object", "required": [], "properties": {"majorName": {"type": "string"}, "jobs": {"type": "array", "items": {"type": "object", "properties": {"name": {"type": "string"}, "tags": {"type": "array", "items": {"type": "string"}}, "salary": {"type": "string"}}}}, "name": {"type": "string"}, "tags": {"type": "array", "items": {"type": "string"}}, "salary": {"type": "string"}}}}, "sampleData": [{"name": "算法工程师", "tags": ["硕士优先", "大厂"], "salary": "25k-45k"}, {"name": "软件开发", "tags": ["需求量大"], "salary": "15k-28k"}], "description": "对口职位 2 列卡片网格。数据形态：①扁平 [{name,salary,tags[]}]；②嵌套分组 [{majorName, jobs:[{name,salary,tags[]}]}]（zy_employment.majorJobs）", "propsSchema": {"type": "object", "required": [], "properties": {"title": {"type": "string", "title": "卡片标题", "maxLength": 30}}}, "rendererKey": "freemarker", "styleSchema": {"type": "object", "properties": {"tone": {"enum": ["default", "primary", "warn", "success"], "type": "enum", "title": "色调", "default": "default"}, "width": {"enum": ["normal", "wide", "full"], "type": "enum", "title": "宽度", "default": "normal"}}}, "defaultProps": {}, "componentCode": "job_grid", "allowedChildren": []}',
    version = 'v1.1',
    updated_by = 'SYSTEM',
    updated_at = NOW()
WHERE component_code = 'job_grid';

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT component_code, 'PUBLISH', 'v1.0', 'v1.1', 'v1.1', NULL,
       (SELECT payload FROM atb_comp_backup_v74 b WHERE b.component_code = t_atb_component_definition.component_code),
       payload, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code = 'job_grid';
