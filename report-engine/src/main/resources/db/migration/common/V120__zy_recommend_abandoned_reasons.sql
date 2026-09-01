-- ============================================================
-- V120: zy_recommend 提示词 v1.1 → v1.2 — 强制输出"放弃理由"(abandonedReasons)（V0 第三刀·提示词侧）
-- 背景: 推荐 Agent 对"不在志愿表/不合档"的院校静默剔除，家长看不到"专家怎么做减法"。
-- 本版本: ① JSON 字段说明新增顶层 abandonedReasons（至少2所 [{universityName, reason}]，理由必须具体）；
--         ② 铁律新增第 7 条（被舍弃校必须来自志愿表、禁止编造、理由必须具体）；
--         ③ output_schema 同步加入 abandonedReasons 字段并置为必填。
-- 依赖: 本迁移基于 V119 后的 v1.1 内容（含铁律0），须按序执行。
-- 幂等: REPLACE + LIKE 守卫 + NOT LIKE 幂等守卫
-- 回滚: V120_rollback.sql
-- ============================================================

-- 1) JSON 字段说明新增第 8 条 abandonedReasons
UPDATE t_agent_prompt
SET content = REPLACE(content,
'7. tips: 3-5 条提交与操作建议（顶层字段，不在conclusionAdvice内）[{title(10字以内), text(60字以内)}]',
'7. tips: 3-5 条提交与操作建议（顶层字段，不在conclusionAdvice内）[{title(10字以内), text(60字以内)}]
8. abandonedReasons: 专家权衡后舍弃的候选校及理由（顶层字段，至少2所）[{universityName, reason}]'),
  version = '1.2',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'zy_recommend'
  AND content LIKE '%7. tips: 3-5 条提交与操作建议%'
  AND content NOT LIKE '%abandonedReasons%';

-- 2) 铁律新增第 7 条：被舍弃校必须来自志愿表、理由具体
UPDATE t_agent_prompt
SET content = REPLACE(content,
'6. 严禁在JSON外输出markdown标记',
'6. 严禁在JSON外输出markdown标记
7. abandonedReasons 必须列出至少 2 所被舍弃的候选校，每所给出具体舍弃理由（如"放弃暨南大学：虽为保底稳妥校，但其计算机专业非该校王牌，且地理位置与深大重叠，优先保留深大"）；被舍弃校必须来自考生志愿表，禁止编造'),
  version = '1.2',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'zy_recommend'
  AND content LIKE '%6. 严禁在JSON外输出markdown标记%'
  AND content NOT LIKE '%abandonedReasons 必须列出至少 2 所%';

-- 3) output_schema 加入 abandonedReasons（必填）
UPDATE t_agent_prompt
SET output_schema = REPLACE(output_schema,
'"tips":{"type":"array","items":{"type":"object","properties":{"title":{"type":"string"},"text":{"type":"string"}}}}},"required":["admissionTrendList","recommendedVolunteer","recommendationSet","conclusionAdvice","grade","conclusions","tips"]}',
'"tips":{"type":"array","items":{"type":"object","properties":{"title":{"type":"string"},"text":{"type":"string"}}}},"abandonedReasons":{"type":"array","items":{"type":"object","properties":{"universityName":{"type":"string"},"reason":{"type":"string"}}}},"required":["admissionTrendList","recommendedVolunteer","recommendationSet","conclusionAdvice","grade","conclusions","tips","abandonedReasons"]}')
WHERE agent_code = 'zy_recommend'
  AND output_schema LIKE '%"required":["admissionTrendList","recommendedVolunteer","recommendationSet","conclusionAdvice","grade","conclusions","tips"]%'
  AND output_schema NOT LIKE '%abandonedReasons%';

-- 4) 版本表登记 v1.2（幂等）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '1.2', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt
WHERE agent_code = 'zy_recommend'
  AND version = '1.2'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v
                  WHERE v.agent_code = 'zy_recommend' AND v.version = '1.2');

-- 5) 改动日志 PUBLISH 1.1 → 1.2（幂等）
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '1.1', '1.2', '1.2', 'ZY_RECOMMEND_ABANDONED_REASONS', NULL, NULL, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt
WHERE agent_code = 'zy_recommend'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log c
                  WHERE c.agent_code = 'zy_recommend'
                    AND c.to_version = '1.2' AND c.reason = 'ZY_RECOMMEND_ABANDONED_REASONS');
