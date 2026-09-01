-- V121 回滚：sxpg_college_recommend 提示词 v1.1 → v1.0（撤销常识分档指令）
-- 说明: 撤销"紧急分档指令"，恢复"区分冲刺/稳妥/保底（如数据允许）"；版本表/change_log 删除 v1.1 记录

-- 1) 恢复第 2 条原文
UPDATE t_agent_prompt
SET content = REPLACE(content,
'2. 紧急分档指令（因本链路未传入精确概率，请按以下规则研判）：
   - 根据该校在考生所在省份的历史声望与考生 totalScore/currentLevelName，将推荐院校分为"冲刺/稳妥/保底"三档，并逐校给出分档依据（例如：北大虽好，但结合考生总分判定为冲刺）；
   - 推荐院校清单以数据服务给出的 recommendedSchools 为准，不得增删（数据服务已按考生定位计算好，默认保留全部）；
   - 若三档确实无法合理区分（如候选校层次接近），按"城市/专业/学校"优先级取舍并说明理由；
   - 置信度声明：在正文开头明确标注"本推荐基于常识分档，未接入精确位次数据，建议以志愿分析的量化结果为准"；',
'2. 说明推荐理由，区分冲刺/稳妥/保底（如数据允许）；'),
  version = '1.0',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'sxpg_college_recommend'
  AND content LIKE '%紧急分档指令%';

-- 2) 删除 v1.1 版本快照
DELETE FROM t_agent_prompt_version
WHERE agent_code = 'sxpg_college_recommend' AND version = '1.1';

-- 3) 删除 v1.1 改动日志
DELETE FROM t_agent_prompt_change_log
WHERE agent_code = 'sxpg_college_recommend' AND to_version = '1.1' AND reason = 'SXPG_RECOMMEND_TIER_FALLBACK';
