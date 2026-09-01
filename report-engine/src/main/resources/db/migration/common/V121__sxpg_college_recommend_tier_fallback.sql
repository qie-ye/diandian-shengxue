-- ============================================================
-- V121: sxpg_college_recommend 提示词 v1.0 → v1.1 — 常识分档 + 置信度声明（V0 第二刀）
-- 背景: 链路A（升学评估·院校推荐）拿不到精确概率，recommendedSchools 仅为校名列表，
--       模型靠名气瞎猜档位且不声明确信度，输出"和稀泥"。
-- 本版本: 把"2. 说明推荐理由，区分冲刺/稳妥/保底（如数据允许）；"替换为"紧急分档指令"：
--         基于校声望 + totalScore/currentLevelName 逐校给出分档依据、开头强制置信度声明、
--         不增删数据服务给定的推荐院校（保留 recommendedSchools 全部，V0 拍板：数据服务算好的不砍）。
-- 生效链: PromptResolver DB 发布版优先 → 本迁移更新 t_agent_prompt 主表即生产生效。
-- 幂等: REPLACE + LIKE 守卫 + NOT LIKE 幂等守卫
-- 回滚: V121_rollback.sql
-- ============================================================

UPDATE t_agent_prompt
SET content = REPLACE(content,
'2. 说明推荐理由，区分冲刺/稳妥/保底（如数据允许）；',
'2. 紧急分档指令（因本链路未传入精确概率，请按以下规则研判）：
   - 根据该校在考生所在省份的历史声望与考生 totalScore/currentLevelName，将推荐院校分为"冲刺/稳妥/保底"三档，并逐校给出分档依据（例如：北大虽好，但结合考生总分判定为冲刺）；
   - 推荐院校清单以数据服务给出的 recommendedSchools 为准，不得增删（数据服务已按考生定位计算好，默认保留全部）；
   - 若三档确实无法合理区分（如候选校层次接近），按"城市/专业/学校"优先级取舍并说明理由；
   - 置信度声明：在正文开头明确标注"本推荐基于常识分档，未接入精确位次数据，建议以志愿分析的量化结果为准"；'),
  version = '1.1',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'sxpg_college_recommend'
  AND content LIKE '%2. 说明推荐理由，区分冲刺/稳妥/保底（如数据允许）；%'
  AND content NOT LIKE '%紧急分档指令%';

-- 2) 版本表登记 v1.1（幂等）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '1.1', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt
WHERE agent_code = 'sxpg_college_recommend'
  AND version = '1.1'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v
                  WHERE v.agent_code = 'sxpg_college_recommend' AND v.version = '1.1');

-- 3) 改动日志 PUBLISH 1.0 → 1.1（幂等）
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '1.0', '1.1', '1.1', 'SXPG_RECOMMEND_TIER_FALLBACK', NULL, NULL, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt
WHERE agent_code = 'sxpg_college_recommend'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log c
                  WHERE c.agent_code = 'sxpg_college_recommend'
                    AND c.to_version = '1.1' AND c.reason = 'SXPG_RECOMMEND_TIER_FALLBACK');
