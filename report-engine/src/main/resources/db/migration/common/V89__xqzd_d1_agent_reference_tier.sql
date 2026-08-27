-- V89: xqzd_d1_report 提示词 v9 —— 输入无 tier 时允许输出 AI 参考段位（模板标注"AI 参考"）
-- 依据: 用户拍板 —— 8084 新分段接口未就绪前，段位图/雷达先用智能体生成兜底，保证报告完整。
--       对应模板 V88（2.1 段位图/雷达在 scores 无 tier 时回退 ai.reportData.portraits[].tier）。
-- 变更: ① 规则 11（V60 原为"portraits 该字段置空、禁凭空编造段位"）改为：输入无 tier 时允许按得分率
--         给出 AI 参考段位（有 full 按 score/full 映射 T1-T7 参考区间，无 full 按相对强弱/相对位次估算）；
--       ② 规则 10 保持不变（输入已携带 tier 时仍以输入为准、禁止改写/重算）——真实数据优先原则不变。
-- 幂等: 精确 REPLACE 规则 11 文本。
-- 回滚: V89_rollback.sql（从版本表 v8 恢复主表 + 删 v9）。

-- 1) 主表升级 v9：规则 11 放宽（允许 AI 参考段位，模板标注）
UPDATE t_agent_prompt
SET content = REPLACE(content,
'11. 若某科 scores 未携带 tier（分段未就绪），则该科 portraits 中该字段置空字符串，不得凭空编造段位；画像内容仍可基于 score/classRank/schoolRank 的相对关系组织。',
'11. 若某科 scores 未携带 tier（8084 分段未接入），允许该科 portraits 给出【AI 参考段位】：有 full 时按得分率(score/full)映射 T1-T7 参考区间，无 full 时按该科相对强弱/相对位次估算；模板会标注"AI 参考"，不得超出合理区间随意编造。若输入已携带 tier，仍必须以输入为准、禁止改写或重算（规则 10 优先，不变）。'),
  version = '9',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%11. 若某科 scores 未携带 tier（分段未就绪）%'
  AND content NOT LIKE '%AI 参考段位%';

-- 2) 版本表新增 v9（content + output_schema）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '9', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v WHERE v.agent_code='xqzd_d1_report' AND v.version='9');

-- 3) 改动日志 PUBLISH 8→9
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '8', '9', '9', 'AI_REFERENCE_TIER_FALLBACK', NULL, output_schema, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt WHERE agent_code='xqzd_d1_report';