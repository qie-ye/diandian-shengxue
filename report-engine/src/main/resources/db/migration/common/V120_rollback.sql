-- V120 回滚：zy_recommend 提示词 v1.2 → v1.1（撤销 abandonedReasons）
-- 说明: 撤销铁律第7条 + JSON 字段第8条 + output_schema 字段；版本表/change_log 删除 v1.2 记录；版本号回落 v1.1

-- 1) 撤销铁律第 7 条
UPDATE t_agent_prompt
SET content = REPLACE(content,
'6. 严禁在JSON外输出markdown标记
7. abandonedReasons 必须列出至少 2 所被舍弃的候选校，每所给出具体舍弃理由（如"放弃暨南大学：虽为保底稳妥校，但其计算机专业非该校王牌，且地理位置与深大重叠，优先保留深大"）；被舍弃校必须来自考生志愿表，禁止编造',
'6. 严禁在JSON外输出markdown标记'),
  version = '1.1',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'zy_recommend'
  AND content LIKE '%abandonedReasons 必须列出至少 2 所%';

-- 2) 撤销 JSON 字段第 8 条
UPDATE t_agent_prompt
SET content = REPLACE(content,
'7. tips: 3-5 条提交与操作建议（顶层字段，不在conclusionAdvice内）[{title(10字以内), text(60字以内)}]
8. abandonedReasons: 专家权衡后舍弃的候选校及理由（顶层字段，至少2所）[{universityName, reason}]',
'7. tips: 3-5 条提交与操作建议（顶层字段，不在conclusionAdvice内）[{title(10字以内), text(60字以内)}]'),
  version = '1.1',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'zy_recommend'
  AND content LIKE '%8. abandonedReasons: 专家权衡后舍弃的候选校及理由%';

-- 3) output_schema 移除 abandonedReasons
UPDATE t_agent_prompt
SET output_schema = REPLACE(output_schema,
'"tips":{"type":"array","items":{"type":"object","properties":{"title":{"type":"string"},"text":{"type":"string"}}}},"abandonedReasons":{"type":"array","items":{"type":"object","properties":{"universityName":{"type":"string"},"reason":{"type":"string"}}}},"required":["admissionTrendList","recommendedVolunteer","recommendationSet","conclusionAdvice","grade","conclusions","tips","abandonedReasons"]}',
'"tips":{"type":"array","items":{"type":"object","properties":{"title":{"type":"string"},"text":{"type":"string"}}}}},"required":["admissionTrendList","recommendedVolunteer","recommendationSet","conclusionAdvice","grade","conclusions","tips"]}')
WHERE agent_code = 'zy_recommend'
  AND output_schema LIKE '%abandonedReasons%';

-- 4) 删除 v1.2 版本快照
DELETE FROM t_agent_prompt_version
WHERE agent_code = 'zy_recommend' AND version = '1.2';

-- 5) 删除 v1.2 改动日志
DELETE FROM t_agent_prompt_change_log
WHERE agent_code = 'zy_recommend' AND to_version = '1.2' AND reason = 'ZY_RECOMMEND_ABANDONED_REASONS';
