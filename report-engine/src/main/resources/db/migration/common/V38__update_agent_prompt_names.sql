-- V38: 提示词中文名映射（agent_name / description）
-- 根因：V37 种子 agent_name 存的是 agentCode，运营看不懂英文 code。
-- 中文名取自各 Catalog 提示词的「任务标题」（板块官方中文名）。
-- 回滚: V38_rollback.sql

UPDATE t_agent_prompt SET agent_name='院校定位解读', description='基于学生档案与学校定位结果，输出院校定位解读板块' WHERE agent_code='sxpg_positioning';
UPDATE t_agent_prompt SET agent_name='成绩分析', description='基于学生成绩与排名数据，输出成绩分析板块' WHERE agent_code='sxpg_score_analysis';
UPDATE t_agent_prompt SET agent_name='政策解读', description='基于学生省份与年级，输出选科/报考/录取政策解读板块' WHERE agent_code='sxpg_policy';
UPDATE t_agent_prompt SET agent_name='选科分析', description='基于学生已选科目与成绩，输出选科分析板块' WHERE agent_code='sxpg_subject_analysis';
UPDATE t_agent_prompt SET agent_name='选科策略前瞻', description='面向高一未选科学生，输出选科策略前瞻板块' WHERE agent_code='sxpg_subject_preview';
UPDATE t_agent_prompt SET agent_name='院校推荐', description='基于学生定位与院校推荐数据，输出院校推荐板块' WHERE agent_code='sxpg_college_recommend';
UPDATE t_agent_prompt SET agent_name='升学建议', description='综合学生信息与各板块分析，输出升学建议板块' WHERE agent_code='sxpg_advice';

UPDATE t_agent_prompt SET agent_name='多元升学路径全景扫描', description='系统介绍强基/综评/港澳/中外合作/专项等主流升学路径' WHERE agent_code='dysx_pathway_overview';
UPDATE t_agent_prompt SET agent_name='推荐升学路径解读', description='解读推荐升学路径的匹配点与主攻/备选/保底策略' WHERE agent_code='dysx_pathway_interp';
UPDATE t_agent_prompt SET agent_name='个人画像分析', description='结合学生个人画像判断升学路径适配度' WHERE agent_code='dysx_profile_analysis';
UPDATE t_agent_prompt SET agent_name='成绩水平评估', description='根据成绩水平判断多元升学路径的资格门槛' WHERE agent_code='dysx_score_analysis';
UPDATE t_agent_prompt SET agent_name='申请要点与时间节点', description='输出该路径的申请条件、材料清单与关键时间节点' WHERE agent_code='dysx_policy';
UPDATE t_agent_prompt SET agent_name='行动建议与下一步规划', description='分阶段行动建议与家长行动清单' WHERE agent_code='dysx_plan';

UPDATE t_agent_prompt SET agent_name='学科能力评估', description='基于各科成绩与兴趣数据，输出学科能力评估板块' WHERE agent_code='xkpt_ability_assess';
UPDATE t_agent_prompt SET agent_name='选科组合推荐', description='基于选科沙盘预测结果，输出选科组合推荐板块' WHERE agent_code='xkpt_combination_recommend';
UPDATE t_agent_prompt SET agent_name='选科决策模拟对比', description='对备选组合做多维度量化对比（覆盖率/难度/赋分竞争）' WHERE agent_code='xkpt_combination_compare';
UPDATE t_agent_prompt SET agent_name='选科决策后效验证', description='对比选科前预期与选科后实际表现，诊断优势/短板' WHERE agent_code='xkpt_post_verify';
UPDATE t_agent_prompt SET agent_name='行动建议与决策建议', description='分阶段选科准备行动清单与决策建议' WHERE agent_code='xkpt_advice';

UPDATE t_agent_prompt SET agent_name='成绩与学科分析', description='识别优势/薄弱学科、成绩趋势波动与各科贡献度' WHERE agent_code='xqzd_score_analysis';
UPDATE t_agent_prompt SET agent_name='学情诊断', description='诊断初高中思维转变、习惯养成与知识体系搭建情况' WHERE agent_code='xqzd_diagnosis';
UPDATE t_agent_prompt SET agent_name='短板学科诊断', description='定位拖后腿学科并深度分析失分归因' WHERE agent_code='xqzd_weakness';
UPDATE t_agent_prompt SET agent_name='目标差距分析', description='分析当前学业水平与目标院校/分数的具体差距' WHERE agent_code='xqzd_gap';
UPDATE t_agent_prompt SET agent_name='提分方案与优化策略', description='分析各科提分空间，输出分学科提升计划' WHERE agent_code='xqzd_improve';
UPDATE t_agent_prompt SET agent_name='专业方向建议', description='基于成绩与学科优势，输出适配的专业方向及理由' WHERE agent_code='xqzd_major';
UPDATE t_agent_prompt SET agent_name='行动建议与家长指南', description='分阶段行动建议、家长协作建议与下一步清单' WHERE agent_code='xqzd_plan';
