-- V77: D1 业务组件八要素 meta 登记（首批一对一组件）
-- 依据: tasks/组件化方案-两文档对齐核对表.md §四 Q1/Q5 拍板（2026-08-26）
--       混合粒度：一对一现有组件直接补 meta；板块级组件在 D1-2 分批封装
-- 变更:
--   给 4 个「一对一映射」组件的主表 payload 增加顶层 meta 对象（八要素登记）：
--     student_info_card  -> COM-01 学生画像卡
--     pyramid_chart      -> EVI-04 院校层次金字塔
--     report_page_header -> PAGE_HEADER 框架件（报告页头）
--     report_page_footer -> COM-06 数据来源与声明
-- 方式: JSON_SET 纯加字段（不重写 template，无转义风险）；不升业务版本（meta 不影响渲染）
-- 版本快照不可变: 不改 t_atb_component_definition_version
-- 兼容性: 加可选字段 = 兼容 PASS；不改变模板装配/渲染
-- 回滚: V77_rollback.sql

-- 1) student_info_card -> COM-01 学生画像卡
UPDATE t_atb_component_definition
SET payload = JSON_SET(payload, '$.meta',
  CAST('{"elementId":"COM-01","family":"COM","focusDomain":"基座","slot":"贯穿","title":"学生画像卡","contentDef":"学生档案呈现：姓名/学校/班级/年级/考试（兼容分数/位次/选科）","presentClass":"COM","constraint":"来自 context.student（DB-01 学生档案库）；未提供项标「未提供」","dataSource":{"db":"DB-01","contract":"name/highSchoolName/className/grade/exam/score/rank/subjectCombination"},"copyProducer":"none"}' AS JSON))
WHERE component_code = 'student_info_card';

-- 2) pyramid_chart -> EVI-04 院校层次金字塔
UPDATE t_atb_component_definition
SET payload = JSON_SET(payload, '$.meta',
  CAST('{"elementId":"EVI-04","family":"EVI","focusDomain":"B","slot":"L2","title":"院校层次金字塔","contentDef":"院校层次 L1-L7：孩子在哪个层、目标层、安全垫；mark=target/current/safe 高亮","presentClass":"R-C","constraint":"层级口径以 DB-04 院校专业库为准；mark 三态高亮；估算必声明","dataSource":{"db":"DB-04","contract":"[{level,name,schools,job,mark}]"},"copyProducer":"AG-04"}' AS JSON))
WHERE component_code = 'pyramid_chart';

-- 3) report_page_header -> PAGE_HEADER 框架件（报告页头）
UPDATE t_atb_component_definition
SET payload = JSON_SET(payload, '$.meta',
  CAST('{"elementId":"PAGE_HEADER","family":"COM","focusDomain":"基座","slot":"页头","title":"报告页头","contentDef":"报告标题 + 省份/选科/分数/位次摘要（context 注入）","presentClass":"COM","constraint":"标题必填；sub 行字段缺失自动隐藏对应项","dataSource":{"db":"DB-01","contract":"student/province/subjectCombination/score/rank"},"copyProducer":"none"}' AS JSON))
WHERE component_code = 'report_page_header';

-- 4) report_page_footer -> COM-06 数据来源与声明
UPDATE t_atb_component_definition
SET payload = JSON_SET(payload, '$.meta',
  CAST('{"elementId":"COM-06","family":"COM","focusDomain":"基座","slot":"信任","title":"数据来源与声明","contentDef":"尾页声明：数据来源/年份/估算声明/免责（模板静态文字）","presentClass":"COM","constraint":"必有不降级；声明文案由 props.text 静态提供","dataSource":{"db":"-","contract":"text"},"copyProducer":"none"}' AS JSON))
WHERE component_code = 'report_page_footer';

-- 5) 改动日志（reason=ADD_META_EIGHT_ELEMENTS，from=to=当前版本）
INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT component_code, 'PUBLISH', version, version, version, 'ADD_META_EIGHT_ELEMENTS', NULL, payload, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code IN ('student_info_card','pyramid_chart','report_page_header','report_page_footer');
