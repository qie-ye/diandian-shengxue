-- V49: 存量智能体输出契约（output_schema）分批种子 —— B2 批：结构化型 4 个（zy_*）
-- 依据: tasks/智能体模板编排平台-TASKB001-事实核对表.md §二 B2 批（2026-08-20 冻结骨架）
-- 契约来源: V43 prompt「你要生成的JSON字段」逐字段推导（required=全部字段，V1 从严）
-- 实现: output_schema 以 JSON 字符串字面量写入（避免 JSON_OBJECT 深层嵌套语法脆弱性）
-- 覆盖: 只更新当前发布版（主表 + 版本表当前行回填）；历史版本快照保持 NULL。
-- 回滚: V49_rollback.sql

-- 1) zy_rationality（志愿合理性分析）
UPDATE t_agent_prompt SET output_schema =
'{"type":"object","properties":{"overallEvaluation":{"type":"string"},"rationalityCheck":{"type":"object","properties":{"subjectMatch":{"type":"string"},"tierReasonable":{"type":"string"},"lackSafeVolunteer":{"type":"string"},"noAdjustmentSelected":{"type":"string"},"majorFocused":{"type":"string"},"tooConcentratedRegion":{"type":"string"},"detail":{"type":"string"}},"required":["subjectMatch","tierReasonable","lackSafeVolunteer","noAdjustmentSelected","majorFocused","tooConcentratedRegion","detail"]},"batchInfo":{"type":"object","properties":{"suggestion":{"type":"string"}},"required":["suggestion"]},"scoreRankAnalysis":{"type":"object","properties":{"levelEvaluation":{"type":"string"},"defeatedRate":{"type":"string"}},"required":["levelEvaluation","defeatedRate"]}},"required":["overallEvaluation","rationalityCheck","batchInfo","scoreRankAnalysis"]}'
WHERE agent_code = 'zy_rationality';

-- 2) zy_employment（专业就业分析）
UPDATE t_agent_prompt SET output_schema =
'{"type":"object","properties":{"majorEmploymentAnalysis":{"type":"string"},"employmentTrend":{"type":"object","properties":{"overallTrend":{"type":"string"}},"required":["overallTrend"]},"majorJobs":{"type":"array","items":{"type":"object","properties":{"majorName":{"type":"string"},"jobs":{"type":"array","items":{"type":"object","properties":{"name":{"type":"string"},"badge":{"type":"string"},"salary":{"type":"string"},"demand":{"type":"string"},"desc":{"type":"string"},"tags":{"type":"array","items":{"type":"string"}}}}}}}},"majorIndustries":{"type":"array","items":{"type":"object","properties":{"majorName":{"type":"string"},"industries":{"type":"array","items":{"type":"object","properties":{"name":{"type":"string"},"pct":{"type":"integer"}}}}}}},"employmentFallback":{"type":"array","items":{"type":"object","properties":{"majorName":{"type":"string"},"employmentRate":{"type":"string"},"empGrowth":{"type":"string"},"avgSalary":{"type":"integer"},"avgThreeSalary":{"type":"integer"},"avgFiveSalary":{"type":"integer"}}}}},"required":["majorEmploymentAnalysis","employmentTrend","majorJobs","majorIndustries","employmentFallback"]}'
WHERE agent_code = 'zy_employment';

-- 3) zy_major_insight（专业深度解读）
UPDATE t_agent_prompt SET output_schema =
'{"type":"object","properties":{"majorInsights":{"type":"array","items":{"type":"object","properties":{"majorName":{"type":"string"},"thresholdText":{"type":"string"},"subjectBridgeText":{"type":"string"},"careerPathText":{"type":"string"},"riskCheckText":{"type":"string"}},"required":["majorName","thresholdText","subjectBridgeText","careerPathText","riskCheckText"]}}},"required":["majorInsights"]}'
WHERE agent_code = 'zy_major_insight';

-- 4) zy_recommend（志愿推荐与总结）
UPDATE t_agent_prompt SET output_schema =
'{"type":"object","properties":{"admissionTrendList":{"type":"array","items":{"type":"object","properties":{"universityName":{"type":"string"},"analysis":{"type":"string"},"rankTrends":{"type":"array"}}}},"recommendedVolunteer":{"type":"object","properties":{"volunteerCode":{"type":"string"},"universityName":{"type":"string"},"majorName":{"type":"string"},"comment":{"type":"string"},"admissionRate":{"type":"number"}}},"recommendationSet":{"type":"object","properties":{"rush":{"type":"object"},"steady":{"type":"object"},"safety":{"type":"object"}}},"conclusionAdvice":{"type":"object","properties":{"overallSummary":{"type":"string"},"suggestions":{"type":"string"}}},"grade":{"type":"string"},"conclusions":{"type":"array","items":{"type":"object","properties":{"title":{"type":"string"},"text":{"type":"string"}}}},"tips":{"type":"array","items":{"type":"object","properties":{"title":{"type":"string"},"text":{"type":"string"}}}}},"required":["admissionTrendList","recommendedVolunteer","recommendationSet","conclusionAdvice","grade","conclusions","tips"]}'
WHERE agent_code = 'zy_recommend';

-- 5) 版本表：4 个 zy 当前发布版行回填（契约随发布版属性）
UPDATE t_agent_prompt_version v
JOIN t_agent_prompt p ON p.agent_code = v.agent_code AND p.version = v.version
SET v.output_schema = p.output_schema
WHERE p.agent_code IN ('zy_rationality', 'zy_employment', 'zy_major_insight', 'zy_recommend');
