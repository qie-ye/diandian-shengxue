-- V66: 升级图表组件 v1.1 — svg_line_chart 多序列支持（E1 卡6/7 薪酬/就业趋势多专业对比）
-- 依据: tasks/ATB组件覆盖核对表-修正版.md G-E1-1（组件版本升级，加可选字段 = 兼容 PASS）
-- 影响: salary_trend_chart / employment_trend_chart 两个组件 v1.0 → v1.1
-- 变更:
--   1) renderer SvgLineChartRenderer 已升级支持多序列 [{name,points:[{label,value}]}]（Java 侧，随本 migration 代码一起部署）
--   2) dataSchema 放宽为双契约：单序列 [{label,value}] 兼容 / 多序列 [{name,points:[{label,value}]}]
--   3) propsSchema 加可选 showLegend（boolean，图例开关；默认 false = 不破坏现有预览）
-- 兼容性: 加可选字段（showLegend）/ 放宽 dataSchema = 兼容 PASS，存量模板引用不受影响
-- 回滚: V66_rollback.sql（恢复 v1.0 payload + 删 v1.1 版本快照）

-- 1) 备份当前 v1.0 payload（回滚源，幂等）
CREATE TABLE IF NOT EXISTS atb_comp_backup_v66 (
  component_code VARCHAR(64) NOT NULL PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  category VARCHAR(20) NOT NULL,
  container TINYINT NOT NULL,
  renderer_key VARCHAR(50) NOT NULL,
  version VARCHAR(32) NOT NULL,
  payload LONGTEXT NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V66 图表组件升级前备份';

INSERT IGNORE INTO atb_comp_backup_v66 (component_code, name, category, container, renderer_key, version, payload)
SELECT component_code, name, category, container, renderer_key, version, payload
FROM t_atb_component_definition
WHERE component_code IN ('salary_trend_chart', 'employment_trend_chart');

-- 2) 版本快照：v1.1（不可变）
INSERT IGNORE INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
VALUES
('salary_trend_chart', 'v1.1', '{"componentCode":"salary_trend_chart","name":"薪资趋势折线图","category":"business","description":"薪酬趋势折线（应届/三年/五年），支持单序列[{label,value}]或多序列[{name,points:[{label,value}]}]","container":false,"allowedChildren":[],"rendererKey":"svg_line_chart","template":null,"propsSchema":{"type":"object","properties":{"title":{"type":"string","title":"图表标题","maxLength":30,"default":"薪酬趋势"},"showLegend":{"type":"boolean","title":"显示图例","default":false}},"required":[]},"defaultProps":{"title":"薪酬趋势","showLegend":false},"dataSchema":{"type":"array","items":{"type":"object","properties":{"name":{"type":"string"},"points":{"type":"array","items":{"type":"object","properties":{"label":{"type":"string"},"value":{"type":"number"}},"required":["label","value"]}},"label":{"type":"string"},"value":{"type":"number"}},"required":[]}},"styleSchema":{"type":"object","properties":{"tone":{"type":"enum","title":"色调","enum":["default","primary","warn","success"],"default":"default"}}},"sampleData":[{"name":"计算机","points":[{"label":"应届","value":96000},{"label":"三年","value":144000},{"label":"五年","value":240000}]},{"name":"软件工程","points":[{"label":"应届","value":88000},{"label":"三年","value":130000},{"label":"五年","value":210000}]}]}', 'NOT_RUN', NOW(), 'SYSTEM', NOW()),
('employment_trend_chart', 'v1.1', '{"componentCode":"employment_trend_chart","name":"就业趋势折线图","category":"business","description":"就业率趋势折线，支持单序列[{label,value}]或多序列[{name,points:[{label,value}]}]","container":false,"allowedChildren":[],"rendererKey":"svg_line_chart","template":null,"propsSchema":{"type":"object","properties":{"title":{"type":"string","title":"图表标题","maxLength":30,"default":"就业趋势"},"showLegend":{"type":"boolean","title":"显示图例","default":false}},"required":[]},"defaultProps":{"title":"就业趋势","showLegend":false},"dataSchema":{"type":"array","items":{"type":"object","properties":{"name":{"type":"string"},"points":{"type":"array","items":{"type":"object","properties":{"label":{"type":"string"},"value":{"type":"number"}},"required":["label","value"]}},"label":{"type":"string"},"value":{"type":"number"}},"required":[]}},"styleSchema":{"type":"object","properties":{"tone":{"type":"enum","title":"色调","enum":["default","primary","warn","success"],"default":"default"}}},"sampleData":[{"name":"计算机","points":[{"label":"2023","value":92},{"label":"2024","value":90},{"label":"2025","value":88}]},{"name":"软件工程","points":[{"label":"2023","value":90},{"label":"2024","value":87},{"label":"2025","value":84}]}]}', 'NOT_RUN', NOW(), 'SYSTEM', NOW());

-- 3) 主表 payload 升级为 v1.1（只更新 payload/version/updated_*，不动 status/category 等）
UPDATE t_atb_component_definition
SET payload = '{"componentCode":"salary_trend_chart","name":"薪资趋势折线图","category":"business","description":"薪酬趋势折线（应届/三年/五年），支持单序列[{label,value}]或多序列[{name,points:[{label,value}]}]","container":false,"allowedChildren":[],"rendererKey":"svg_line_chart","template":null,"propsSchema":{"type":"object","properties":{"title":{"type":"string","title":"图表标题","maxLength":30,"default":"薪酬趋势"},"showLegend":{"type":"boolean","title":"显示图例","default":false}},"required":[]},"defaultProps":{"title":"薪酬趋势","showLegend":false},"dataSchema":{"type":"array","items":{"type":"object","properties":{"name":{"type":"string"},"points":{"type":"array","items":{"type":"object","properties":{"label":{"type":"string"},"value":{"type":"number"}},"required":["label","value"]}},"label":{"type":"string"},"value":{"type":"number"}},"required":[]}},"styleSchema":{"type":"object","properties":{"tone":{"type":"enum","title":"色调","enum":["default","primary","warn","success"],"default":"default"}}},"sampleData":[{"name":"计算机","points":[{"label":"应届","value":96000},{"label":"三年","value":144000},{"label":"五年","value":240000}]},{"name":"软件工程","points":[{"label":"应届","value":88000},{"label":"三年","value":130000},{"label":"五年","value":210000}]}]}',
    version = 'v1.1',
    updated_by = 'SYSTEM',
    updated_at = NOW()
WHERE component_code = 'salary_trend_chart';

UPDATE t_atb_component_definition
SET payload = '{"componentCode":"employment_trend_chart","name":"就业趋势折线图","category":"business","description":"就业率趋势折线，支持单序列[{label,value}]或多序列[{name,points:[{label,value}]}]","container":false,"allowedChildren":[],"rendererKey":"svg_line_chart","template":null,"propsSchema":{"type":"object","properties":{"title":{"type":"string","title":"图表标题","maxLength":30,"default":"就业趋势"},"showLegend":{"type":"boolean","title":"显示图例","default":false}},"required":[]},"defaultProps":{"title":"就业趋势","showLegend":false},"dataSchema":{"type":"array","items":{"type":"object","properties":{"name":{"type":"string"},"points":{"type":"array","items":{"type":"object","properties":{"label":{"type":"string"},"value":{"type":"number"}},"required":["label","value"]}},"label":{"type":"string"},"value":{"type":"number"}},"required":[]}},"styleSchema":{"type":"object","properties":{"tone":{"type":"enum","title":"色调","enum":["default","primary","warn","success"],"default":"default"}}},"sampleData":[{"name":"计算机","points":[{"label":"2023","value":92},{"label":"2024","value":90},{"label":"2025","value":88}]},{"name":"软件工程","points":[{"label":"2023","value":90},{"label":"2024","value":87},{"label":"2025","value":84}]}]}',
    version = 'v1.1',
    updated_by = 'SYSTEM',
    updated_at = NOW()
WHERE component_code = 'employment_trend_chart';

-- 4) 改动日志
INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT component_code, 'PUBLISH', 'v1.0', 'v1.1', 'v1.1', NULL,
       (SELECT payload FROM atb_comp_backup_v66 b WHERE b.component_code = t_atb_component_definition.component_code),
       payload, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code IN ('salary_trend_chart', 'employment_trend_chart');
