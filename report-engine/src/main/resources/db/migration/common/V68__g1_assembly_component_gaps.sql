-- V68: G1（高一学业定位与适应性诊断报告）ATB 装配前置组件补齐
-- 依据: tasks/ATB组件覆盖核对表-修正版.md §四 A3（装配缺口直接补齐，用户拍板 2026-08-25）
-- 变更:
--   1) 新增 pyramid_chart 组件（D1 报告 L2 院校金字塔；freemarker 渲染，不占扩展轨配额）
--   2) student_info_card 升级 v1.1：dataSchema/模板兼容 D1 student 字段
--      （name/highSchoolName/className/grade/exam；保留原 score/rank/subjectCombination/schoolName）
-- 兼容性: 新增组件 = 无存量引用；student_info_card 加可选字段 = 兼容 PASS
-- 回滚: V68_rollback.sql

-- 1) 新增 pyramid_chart（主表 + 版本快照）
INSERT IGNORE INTO t_atb_component_definition
  (component_code, name, category, container, renderer_key, status, version, payload, published_at, created_by, created_at, updated_by, updated_at)
VALUES
('pyramid_chart', '院校金字塔', 'business', 0, 'freemarker', 1, 'v1.0',
'{"componentCode":"pyramid_chart","name":"院校金字塔","category":"business","description":"院校层次金字塔（D1 报告 L2），绑定对象数组 [{level,name,schools,job,mark}]；mark=target/current/safe 高亮","container":false,"allowedChildren":[],"rendererKey":"freemarker","template":"<div class=\\"atb-card atb-width--${(style.width!''normal'')}\\"><h3 class=\\"atb-card__title\\">${props.title!''院校金字塔''}</h3><#if data?? && data?is_sequence><div class=\\"atb-pyramid\\"><#list data as p><div class=\\"atb-pyramid__level ${(p.mark)!''''}\\" style=\\"width:${100-(p?index)*6}%\\"><div class=\\"atb-pyramid__badge\\">${(p.level)!''''}</div><div class=\\"atb-pyramid__body\\"><div class=\\"atb-pyramid__name\\">${(p.name)!''''}<#if p.mark==''target''><span class=\\"atb-pyramid__mark target\\">进步目标</span><#elseif p.mark==''current''><span class=\\"atb-pyramid__mark current\\">当前位置</span><#elseif p.mark==''safe''><span class=\\"atb-pyramid__mark safe\\">安全垫</span></#if></div><div class=\\"atb-pyramid__schools\\">${(p.schools)!''''}</div><div class=\\"atb-pyramid__job\\">${(p.job)!''''}</div></div></div></#list></div><#else><div class=\\"atb-degraded\\">金字塔数据暂不可用。</div></#if></div>","propsSchema":{"type":"object","properties":{"title":{"type":"string","title":"卡片标题","maxLength":30,"default":"院校金字塔"}},"required":[]},"defaultProps":{"title":"院校金字塔"},"dataSchema":{"type":"array","items":{"type":"object","properties":{"level":{"type":"string"},"name":{"type":"string"},"schools":{"type":"string"},"job":{"type":"string"},"mark":{"type":"string"}}}},"styleSchema":{"type":"object","properties":{"width":{"type":"enum","title":"宽度","enum":["normal","wide","full"],"default":"normal"}}},"sampleData":[{"level":"L1","name":"顶尖名校层","schools":"清北复交浙南科","job":"选调/大厂/投行/科研","mark":""},{"level":"L2","name":"一流大学层","schools":"985 主流+211 头部","job":"国企/大厂/选调/读研","mark":"target"},{"level":"L3","name":"双一流层","schools":"211 主流+一本优质","job":"国企/教师/公务员/读研","mark":"current"},{"level":"L4","name":"本科优质层","schools":"一本中段+二本头部","job":"教师/基层公务/中小企业","mark":"safe"},{"level":"L5","name":"本科基础层","schools":"二本中段","job":"基层岗位/技术工人","mark":""}]}',
NOW(), 'SYSTEM', NOW(), 'SYSTEM', NOW());

INSERT IGNORE INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
SELECT component_code, version, payload, 'NOT_RUN', published_at, created_by, created_at
FROM t_atb_component_definition
WHERE component_code = 'pyramid_chart'
  AND NOT EXISTS (
    SELECT 1 FROM t_atb_component_definition_version v
    WHERE v.component_code = t_atb_component_definition.component_code
      AND v.version = t_atb_component_definition.version
  );

-- 2) student_info_card 升级 v1.1（备份 v1.0 → 版本快照 v1.1 → 主表更新 → 改动日志）
CREATE TABLE IF NOT EXISTS atb_comp_backup_v68 (
  component_code VARCHAR(64) NOT NULL PRIMARY KEY,
  version VARCHAR(32) NOT NULL,
  payload LONGTEXT NOT NULL,
  backup_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='V68 student_info_card 升级前备份';

INSERT IGNORE INTO atb_comp_backup_v68 (component_code, version, payload)
SELECT component_code, version, payload
FROM t_atb_component_definition
WHERE component_code = 'student_info_card';

INSERT IGNORE INTO t_atb_component_definition_version
  (component_code, version, payload, smoke_status, published_at, created_by, created_at)
VALUES
('student_info_card', 'v1.1',
'{"componentCode":"student_info_card","name":"学生信息卡","category":"business","description":"学生画像卡（D1：姓名/学校/班级/年级/考试；兼容 旧：分数/位次/选科），绑定 context.student","container":false,"allowedChildren":[],"rendererKey":"freemarker","template":"<div class=\\"atb-card atb-tone--${(style.tone!''default'')} atb-width--${(style.width!''normal'')}\\"><h3 class=\\"atb-card__title\\">${props.title!''学生画像''}</h3><dl class=\\"atb-kv\\"><dt>姓名</dt><dd>${(data.name)!''''}</dd><#if data.highSchoolName??><dt>学校</dt><dd>${data.highSchoolName}</dd></#if><#if data.className??><dt>班级</dt><dd>${data.className}</dd></#if><#if data.grade??><dt>年级</dt><dd>${data.grade}</dd></#if><#if data.exam?? && data.exam!=''''><dt>考试</dt><dd>${data.exam}</dd></#if><#if data.score??><dt>分数</dt><dd>${data.score}</dd></#if><#if data.rank??><dt>位次</dt><dd>${data.rank}</dd></#if><#if data.subjectCombination??><dt>选科</dt><dd>${data.subjectCombination}</dd><#elseif data.secondarySubject??><dt>选科</dt><dd>${data.secondarySubject}</dd></#if><#if data.schoolName?? && !data.highSchoolName??><dt>学校</dt><dd>${data.schoolName}</dd></#if></dl></div>","propsSchema":{"type":"object","properties":{"title":{"type":"string","title":"卡片标题","maxLength":30,"default":"学生画像"}},"required":[]},"defaultProps":{"title":"学生画像"},"dataSchema":{"type":"object","properties":{"name":{"type":"string"},"highSchoolName":{"type":"string"},"className":{"type":"string"},"grade":{"type":"string"},"exam":{"type":"string"},"score":{"type":"number"},"rank":{"type":"number"},"subjectCombination":{"type":"string"},"secondarySubject":{"type":"string"},"schoolName":{"type":"string"}}},"styleSchema":{"type":"object","properties":{"tone":{"type":"enum","title":"色调","enum":["default","primary","warn","success"],"default":"default"},"width":{"type":"enum","title":"宽度","enum":["normal","wide","full"],"default":"normal"}}},"sampleData":{"name":"预览学生","highSchoolName":"预览中学","className":"高一(3)班","grade":"高一","exam":"期中考试","score":600,"rank":25000,"subjectCombination":"物理+化学+生物"}}',
'NOT_RUN', NOW(), 'SYSTEM', NOW());

UPDATE t_atb_component_definition
SET payload = '{"componentCode":"student_info_card","name":"学生信息卡","category":"business","description":"学生画像卡（D1：姓名/学校/班级/年级/考试；兼容 旧：分数/位次/选科），绑定 context.student","container":false,"allowedChildren":[],"rendererKey":"freemarker","template":"<div class=\\"atb-card atb-tone--${(style.tone!''default'')} atb-width--${(style.width!''normal'')}\\"><h3 class=\\"atb-card__title\\">${props.title!''学生画像''}</h3><dl class=\\"atb-kv\\"><dt>姓名</dt><dd>${(data.name)!''''}</dd><#if data.highSchoolName??><dt>学校</dt><dd>${data.highSchoolName}</dd></#if><#if data.className??><dt>班级</dt><dd>${data.className}</dd></#if><#if data.grade??><dt>年级</dt><dd>${data.grade}</dd></#if><#if data.exam?? && data.exam!=''''><dt>考试</dt><dd>${data.exam}</dd></#if><#if data.score??><dt>分数</dt><dd>${data.score}</dd></#if><#if data.rank??><dt>位次</dt><dd>${data.rank}</dd></#if><#if data.subjectCombination??><dt>选科</dt><dd>${data.subjectCombination}</dd><#elseif data.secondarySubject??><dt>选科</dt><dd>${data.secondarySubject}</dd></#if><#if data.schoolName?? && !data.highSchoolName??><dt>学校</dt><dd>${data.schoolName}</dd></#if></dl></div>","propsSchema":{"type":"object","properties":{"title":{"type":"string","title":"卡片标题","maxLength":30,"default":"学生画像"}},"required":[]},"defaultProps":{"title":"学生画像"},"dataSchema":{"type":"object","properties":{"name":{"type":"string"},"highSchoolName":{"type":"string"},"className":{"type":"string"},"grade":{"type":"string"},"exam":{"type":"string"},"score":{"type":"number"},"rank":{"type":"number"},"subjectCombination":{"type":"string"},"secondarySubject":{"type":"string"},"schoolName":{"type":"string"}}},"styleSchema":{"type":"object","properties":{"tone":{"type":"enum","title":"色调","enum":["default","primary","warn","success"],"default":"default"},"width":{"type":"enum","title":"宽度","enum":["normal","wide","full"],"default":"normal"}}},"sampleData":{"name":"预览学生","highSchoolName":"预览中学","className":"高一(3)班","grade":"高一","exam":"期中考试","score":600,"rank":25000,"subjectCombination":"物理+化学+生物"}}',
    version = 'v1.1',
    updated_by = 'SYSTEM',
    updated_at = NOW()
WHERE component_code = 'student_info_card';

INSERT INTO t_atb_component_change_log
  (component_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT component_code, 'PUBLISH', 'v1.0', 'v1.1', 'v1.1', NULL,
       (SELECT payload FROM atb_comp_backup_v68 b WHERE b.component_code = t_atb_component_definition.component_code),
       payload, NULL, 'SYSTEM', NOW()
FROM t_atb_component_definition
WHERE component_code = 'student_info_card';
