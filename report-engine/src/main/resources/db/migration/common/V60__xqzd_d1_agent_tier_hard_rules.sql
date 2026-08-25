-- V60: xqzd_d1_report 提示词硬化 —— 分段为输入事实，禁止 AI 自行计算/改写
-- 背景: 上一轮查证 V52 提示词无任何分段规则，AI 在只有裸分的情况下主观编造 T2-T7（无规则依据）。
--       本轮: ① 明确输入 scores 的真实结构（subjectName/score/classRank/schoolRank + 8084 就绪后 full/rate/rankPct/tier/level）；
--             ② 增加硬约束：tier/level/rate/rankPct 以输入为准，禁止重新计算、禁止改写、禁止凭空推断；
--             ③ full 未提供时禁止默认满分（如 150/100）倒推得分率。
-- 幂等: 基于 V52 固化 content 做精确 REPLACE（输入说明行 + 注意事项尾部），重复执行不破坏。
-- 回滚: V60_rollback.sql（从 t_agent_prompt_version 版本 1 恢复主表 + 删除版本 2）
-- 注: 版本表归因策略遵循红线 #6（自增 INT 版本号，无 ALTER）

-- 1) 主表 t_agent_prompt 当前发布版 content 升级为 v2（含硬约束）
UPDATE t_agent_prompt
SET content = REPLACE(
      REPLACE(content,
        -- 输入数据说明 → 对齐真实结构（前端 snapshot 契约）
        '- scores: 各科成绩快照，每项含 subject（科目名）、score（分数）、full（满分）、rate（得分率%）、tier（段位 T1-T7）、level（等级 L1-L5）、comment（评语）',
        '- scores: 各科成绩快照（前端快照结构：subjectName/score/classRank/schoolRank；分段服务 8084 就绪后补充 full/rate/rankPct/tier/level）。tier/level/rate/rankPct 为输入携带的分段事实，以输入为准，禁止重新计算或改写'),
        -- 注意事项尾部追加硬约束 10-12
        '9. 输出必须是没有额外文字的纯 JSON',
        '9. 输出必须是没有额外文字的纯 JSON\n10. tier 为 T1 表示最强、T7 表示最弱；每个科目的 tier/level/rate/rankPct 一律以输入 scores 中的字段为准，是硬事实：禁止重新计算、禁止依据裸分自行推断、禁止改写输入给出的段位。\n11. 若某科 scores 未携带 tier（分段未就绪），则该科 portraits 中该字段置空字符串，不得凭空编造段位；画像内容仍可基于 score/classRank/schoolRank 的相对关系组织。\n12. full（满分）未提供时，禁止默认满分（如语数英 150、选考 100）倒推得分率；相关表述改用具象的相对描述（如“与满分距离”“班内/校内位次”）。'),
    version = '2',
    updated_at = NOW(),
    updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report';

-- 2) 版本表新增 v2 记录（归因：自增版本号，content=升级后的主表 content）
INSERT INTO t_agent_prompt_version (agent_code, version, content, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '2', content, 'NOT_RUN', NOW(), 'system', NOW()
FROM t_agent_prompt
WHERE agent_code = 'xqzd_d1_report';