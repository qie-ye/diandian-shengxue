-- V119 回滚：zy_recommend 提示词 v1.1 → v1.0（撤销档位映射铁则）
-- 说明: 撤销铁律0 插入；版本表/change_log 删除 v1.1 记录；版本号回落 v1.0

-- 1) 移除铁律0
UPDATE t_agent_prompt
SET content = REPLACE(content,
'## 铁律
0. 【档位映射铁则】你必须严格按照 admissionRate（录取概率，0-1 小数）判定"冲/稳/保"档位，严禁凭学校名气主观臆断。
   - admissionRate < 0.40 → 归类为"冲刺"（高风险，仅作尝试）；
   - 0.40 ≤ admissionRate ≤ 0.80 → 归类为"稳妥"（核心区，重点分析）；
   - admissionRate > 0.80 → 归类为"保底"（安全网，必须保留）。
   冲突裁决：当"学校名气"与"录取概率"冲突时，绝对服从录取概率。例如：北大(0.10)必须归为冲刺，深大(0.70)必须归为稳妥。
1. recommendedVolunteer 和 recommendationSet 中的 universityName 必须从志愿表选取',
'## 铁律
1. recommendedVolunteer 和 recommendationSet 中的 universityName 必须从志愿表选取'),
  version = '1.0',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'zy_recommend'
  AND content LIKE '%档位映射铁则%';

-- 2) 删除 v1.1 版本快照
DELETE FROM t_agent_prompt_version
WHERE agent_code = 'zy_recommend' AND version = '1.1';

-- 3) 删除 v1.1 改动日志
DELETE FROM t_agent_prompt_change_log
WHERE agent_code = 'zy_recommend' AND to_version = '1.1' AND reason = 'ZY_RECOMMEND_TIER_MAPPING';
