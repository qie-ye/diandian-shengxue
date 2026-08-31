-- ============================================================
-- V116: zy_employment 提示词 v1.0 → v1.1 — 薪酬兜底估算加培养层次区间约束
-- 背景: 湖北专科考生(423分)报告中，学前教育/新闻采编/运动防护等专业应届起薪被 AI 兜底
--      估算为 10.7 万/年等明显脱离专科毕业生真实薪资水平的值。根因:
--      ① prompt 无专科/本科培养层次区分，示例锚点"如 96000"本身是本科口径;
--      ② 注入侧(injectEmploymentFallback)对 AI 估算值无合理性校验，失真值直接渲染。
-- 本版本: ① prompt 的 employmentFallback 薪酬估算规则加分层区间约束(本科 6-12 万/专科 4-8 万),
--        替换"如 96000"本科口径示例; ② Java 注入侧同步加失真拦截(代码改动，非本 migration)。
-- 注意: 仅约束"缺失时 AI 估算"的字段; 数据服务已返回的薪资仍原样保留、禁止改动(铁律 1 不变)。
-- 幂等: REPLACE + NOT LIKE 守卫，重复执行零副作用
-- 回滚: V116_rollback.sql
-- ============================================================

-- 1) avgSalary 估算规则: 本科口径示例 → 培养层次分层区间
UPDATE t_agent_prompt
SET content = REPLACE(content,
'- avgSalary: 应届起薪年薪（元，整数）。数据中已有的原样保留；缺失的按专业市场水平估算（如 96000）',
'- avgSalary: 应届起薪年薪（元，整数）。数据中已有的原样保留；缺失的按培养层次估算：本科专业参考 60000-120000，专科/高职专业参考 40000-80000，严禁超出所属层次区间'),
  version = '1.1',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'zy_employment'
  AND content LIKE '%缺失的按专业市场水平估算（如 96000）%'
  AND content NOT LIKE '%按培养层次估算%';

-- 2) 铁律补充: 薪酬估算不得超出层次区间（与 1) 双保险，防局部替换失效）
UPDATE t_agent_prompt
SET content = REPLACE(content,
'4. 严禁在JSON外输出markdown标记或解释文字',
'4. 严禁在JSON外输出markdown标记或解释文字
5. 薪酬估算值必须符合国内毕业生真实水平：本科应届起薪年薪不高于 12 万，专科/高职应届起薪年薪不高于 8 万；院校所在城市仅作区间内微调依据，不得据此突破上限'),
  version = '1.1',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'zy_employment'
  AND content LIKE '%4. 严禁在JSON外输出markdown标记或解释文字%'
  AND content NOT LIKE '%薪酬估算值必须符合国内毕业生真实水平%';

-- 3) 版本表登记 v1.1（幂等）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '1.1', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt
WHERE agent_code = 'zy_employment'
  AND version = '1.1'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v
                  WHERE v.agent_code = 'zy_employment' AND v.version = '1.1');

-- 4) 改动日志 PUBLISH 1.0 → 1.1（幂等）
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '1.0', '1.1', '1.1', 'ZY_EMPLOYMENT_SALARY_RANGE', NULL, NULL, 'SYSTEM', 'SYSTEM', NOW()
FROM t_agent_prompt
WHERE agent_code = 'zy_employment'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log c
                  WHERE c.agent_code = 'zy_employment'
                    AND c.to_version = '1.1' AND c.reason = 'ZY_EMPLOYMENT_SALARY_RANGE');
