-- ============================================================
-- V119: zy_recommend 提示词 v1.0 → v1.1 — 档位映射铁则（V0 第一刀）
-- 背景: 实测日志中模型把 深大(0.72/稳) 放进 rush、把 北大(0.5/冲) 放进 steady，
--       "档位反转"根因是提示词无 admissionRate→档位的硬映射规则，模型凭名气主观臆断。
-- 本版本: 在"## 铁律"最前插入"0. 档位映射铁则"：admissionRate<0.40→冲 / 0.40~0.80→稳 / >0.80→保，
--         并声明"学校名气与录取概率冲突时绝对服从录取概率"（含北大0.10→冲、深大0.70→稳示例）。
-- 生效链: PromptResolver/zyPrompt DB 发布版优先 → 本迁移更新 t_agent_prompt 主表即生产生效。
-- 幂等: REPLACE + LIKE 守卫 + NOT LIKE 幂等守卫，重复执行零副作用
-- 回滚: V119_rollback.sql
-- ============================================================

-- 1) 铁律0 档位映射铁则插入（锚点: "## 铁律" + 第1条开头）
UPDATE t_agent_prompt
SET content = REPLACE(content,
'## 铁律
1. recommendedVolunteer 和 recommendationSet 中的 universityName 必须从志愿表选取',
'## 铁律
0. 【档位映射铁则】你必须严格按照 admissionRate（录取概率，0-1 小数）判定"冲/稳/保"档位，严禁凭学校名气主观臆断。
   - admissionRate < 0.40 → 归类为"冲刺"（高风险，仅作尝试）；
   - 0.40 ≤ admissionRate ≤ 0.80 → 归类为"稳妥"（核心区，重点分析）；
   - admissionRate > 0.80 → 归类为"保底"（安全网，必须保留）。
   冲突裁决：当"学校名气"与"录取概率"冲突时，绝对服从录取概率。例如：北大(0.10)必须归为冲刺，深大(0.70)必须归为稳妥。
1. recommendedVolunteer 和 recommendationSet 中的 universityName 必须从志愿表选取'),
  version = '1.1',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'zy_recommend'
  AND content LIKE '%## 铁律
1. recommendedVolunteer 和 recommendationSet 中的 universityName 必须从志愿表选取%'
  AND content NOT LIKE '%档位映射铁则%';

-- 2) 版本表登记 v1.1（幂等）
INSERT INTO t_agent_prompt_version (agent_code, version, content, output_schema, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '1.1', content, output_schema, 'NOT_RUN', NOW(), 'SYSTEM', NOW()
FROM t_agent_prompt
WHERE agent_code = 'zy_recommend'
  AND version = '1.1'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_version v
                  WHERE v.agent_code = 'zy_recommend' AND v.version = '1.1');

-- 3) 改动日志 PUBLISH 1.0 → 1.1（幂等）
INSERT INTO t_agent_prompt_change_log
  (agent_code, operation, from_version, to_version, created_version, reason, old_value, new_value, operator_id, operator_name, changed_at)
SELECT agent_code, 'PUBLISH', '1.0', '1.1', '1.1', 'ZY_RECOMMEND_TIER_MAPPING', NULL, NULL, NULL, 'SYSTEM', NOW()
FROM t_agent_prompt
WHERE agent_code = 'zy_recommend'
  AND NOT EXISTS (SELECT 1 FROM t_agent_prompt_change_log c
                  WHERE c.agent_code = 'zy_recommend'
                    AND c.to_version = '1.1' AND c.reason = 'ZY_RECOMMEND_TIER_MAPPING');
