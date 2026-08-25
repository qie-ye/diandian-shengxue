-- V70: xqzd_d1_report 提示词 v4 — 行动清单固定骨架（产品定版 a-f 六条）+ 周表针对性约束
-- 背景: 用户给出行动清单定版 a-f 六条（〔事务〕/〔改变〕分类 + P0/P1/P2 + 执行人/时间），
--       并要求周表"根据上述结论和学生信息做针对性建议"。
-- 实现: ① actions 输出改为按 a-f 六条骨架生成（薄弱科/优势科从 scores/tier/warning 推断填空，不得增删条目）；
--       ② weekPlan 增加针对性约束（结合偏科结构/短板科/优势科安排每日 2-3 条，含刻意练习/复盘/作息）。
-- 幂等: 基于 v3 content，在注意事项 16 条后追加 17-18 条。
-- 回滚: V70_rollback.sql（从 t_agent_prompt_version v3 恢复主表 + 删除 v4）

-- 1) 主表升级 v4
UPDATE t_agent_prompt
SET content = REPLACE(content,
        '16. 表述纪律：画像用群体口吻（这个分段的孩子通常）不用个体判定；每条负面特征必配可执行改变动作；提分空间表述必带条件与周期（如按 XX 动作执行一个学期，目标 T5→T4）；闪光面不得省略，只讲问题不讲亮点即制造焦虑。',
        '16. 表述纪律：画像用群体口吻（这个分段的孩子通常）不用个体判定；每条负面特征必配可执行改变动作；提分空间表述必带条件与周期（如按 XX 动作执行一个学期，目标 T5→T4）；闪光面不得省略，只讲问题不讲亮点即制造焦虑。\n17. 行动清单固定骨架（产品定版，必须按以下六条目生成 actions，不得增删条目、不得改分类与优先级；方括号内按 scores/tier/warning 推断的科目填空，无法推断时用对应科目名或 该生最需关注科目）：\n- 〔事务〕【薄弱科怎么办？】P0 与预警学科老师沟通，确认薄弱章节（家长/本周五）\n- 〔事务〕【问题根源在哪？】P0 完成系统内学科学习方法测评（学生/本周日）\n- 〔事务〕【优势科怎么保住？】P1 制定优势学科保温计划（学生/下周一）\n- 〔改变〕【作息和手机怎么管？】睡眠与手机家庭约定：小步子起步（先固定 23:00 手机放客厅充电 一项），亲子共签、21 天打卡、每周家庭回顾（全家/本周起）\n- 〔事务〕【接下来该了解什么？】P1 阅读选科探索系列科普（家长/持续）\n- 〔事务〕【还有专家可以问吗？】P2 预约下学期学业规划咨询（家长/本学期末）\n  actions 数组每项含 title（含分类标签与 P 级）、who（执行人）、when（时间）、items（具体步骤 1-3 条）；priority 与上述 P0/P1/P2 对应。\n18. 周表针对性约束：weekPlan 必须结合本报告结论（summary/diagnosis/priority/偏科结构）与学生个体信息（grade/学科强弱）生成，每日 2-3 条具体安排，覆盖：薄弱科刻意练习（引用 priority 里提分动作）、优势科保温、错题复盘、作息/手机约定打卡；时间跨度覆盖周一至周日，style 为具体可执行动作而非泛泛建议。'),
    version = '4',
    updated_at = NOW(),
    updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report';

-- 2) 版本表新增 v4
INSERT INTO t_agent_prompt_version (agent_code, version, content, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '4', content, 'NOT_RUN', NOW(), 'system', NOW()
FROM t_agent_prompt
WHERE agent_code = 'xqzd_d1_report';