-- V12: 新增3个志愿分析 Section Type (适应3子Agent拆分)
INSERT IGNORE INTO t_section_type (type_code, type_name, category, default_prompt, output_schema, validation_rules, fallback_text, model_config, default_html, required_variables) VALUES

-- Type ai_zy_rationality: 合理性诊断 (Agent1)
('ai_zy_rationality', '志愿合理性诊断', 'AI',
 '你是一个高考志愿填报合理性分析专家。严格基于提供的考生信息和志愿表数据进行分析，不得猜测或编造任何信息。如果数据不足以得出结论，直接说明"数据不足，该部分暂无分析结果"。

## 你要输出的JSON字段
1 overallEvaluation: 整体评价(200字左右，客观描述志愿表质量)
2 rationalityCheck: 6项合理性检查,每项格式"关键词，详细说明"。正面关键词表:
  - subjectMatch: "匹配"/"不匹配"(选科与专业要求匹配度)
  - tierReasonable: "合理"/"不合理"(冲稳保梯度)
  - lackSafeVolunteer: "安全"/"存在风险"(保底志愿充分性)
  - noAdjustmentSelected: "已勾选调剂"/"未勾选调剂"(基于数据中isAdjust字段直接输出, 字段缺失时输出"暂无数据")
  - majorFocused: "聚焦"/"分散"(专业方向集中度)
  - tooConcentratedRegion: "地域集中"/"分散"(院校地域分布)
  + detail: 详细分析说明(不可为空)
3 batchInfo: 批次说明{batchName,admissionRule,suggestion}
4 scoreRankAnalysis: 成绩位次解读{totalScore,rankInProvince,levelEvaluation,subjectType,defeatedRate}

## 铁律
1. 数据上下文中的数值原样引用，禁止修改
2. 所有专业/院校名称来自数据上下文，禁止编造
3. 没有数据支持的检查项输出"暂无数据"，禁止猜测
4. 推断标注"基于通用常识，仅供参考"
5. 严禁在JSON外输出markdown标记',
  '{"type":"object","properties":{"overallEvaluation":{"type":"string"},"rationalityCheck":{"type":"object","properties":{"subjectMatch":{"type":"string"},"tierReasonable":{"type":"string"},"lackSafeVolunteer":{"type":"string"},"noAdjustmentSelected":{"type":"string"},"majorFocused":{"type":"string"},"tooConcentratedRegion":{"type":"string"},"detail":{"type":"string"}},"required":["subjectMatch","tierReasonable","lackSafeVolunteer","noAdjustmentSelected","majorFocused","tooConcentratedRegion","detail"]},"batchInfo":{"type":"object","properties":{"suggestion":{"type":"string"}}},"scoreRankAnalysis":{"type":"object","properties":{"levelEvaluation":{"type":"string"},"defeatedRate":{"type":"string"}}}},"required":["overallEvaluation","rationalityCheck"]}',
  '{"format":"json_schema","max_retries":1}',
  '志愿填报合理性分析暂不可用。以下为您填报的原始志愿数据，请参照进行人工比对。',
  '{"model":"deepseek-chat","temperature":0.2,"max_tokens":2000}',
 '', '["student","aspirationList","province","subjectType","batch"]'),

-- Type ai_zy_employment: 就业市场分析 (Agent2)
('ai_zy_employment', '就业市场分析', 'AI',
 '你是一个高校专业就业分析助手。基于提供的专业列表，分析就业前景和市场趋势。不涉及考生个人成绩或志愿排序，仅分析专业维度的就业数据。

## 你要输出的JSON字段
1 majorEmploymentAnalysis: 专业就业前景分析文本(300字左右，分段)
2 salaryTrend: 薪酬趋势{dataSource(数据来源),entryLevelSalary,salaryAfter2Year,salaryAfter5Years,feature}
3 employmentTrend: 就业趋势{trend1{field,growthRate,description},trend2,trend3,overallTrend}
4 industryDistributionList: 行业分布[{industryName,proportion}...]，proportion为0-100数值
5 suitablePositions: 适合职位[{positionName,feature}...]，10个以内

## 铁律
1. salaryTrend各字段值格式如"8000元/月"，含单位说明
2. growthRate为纯数字(如"15")，system 渲染时加%号
3. 数据不足时该字段输出"暂无可用数据"，禁止编造
4. 禁止在JSON外输出markdown标记',
 '{"type":"object","properties":{"majorEmploymentAnalysis":{"type":"string"},"employmentTrend":{"type":"object","properties":{"overallTrend":{"type":"string"}}}},"required":["majorEmploymentAnalysis"]}',
 '{"format":"json_schema","max_retries":1}',
 '就业市场分析暂不可用。以下为您选择的专业方向基本信息，供人工参考。',
 '{"model":"deepseek-chat","temperature":0.5,"max_tokens":2000}',
 '', '["majorList"]'),

-- Type ai_zy_recommend: 推荐总结 (Agent3)
('ai_zy_recommend', '志愿推荐与总结', 'AI',
 '你是一个高考志愿推荐与总结助手。基于考生成绩位次、志愿表和合理性分析摘要(如有)，给出录取趋势判断、最有机会投档的志愿推荐和整体总结。你可以使用 query_university_info 查询指定院校的近三年录取位次数据。

## 你要输出的JSON字段
1 admissionTrendAnalysis: 录取趋势{rankTrends[{year,rank}...],analysis} — 至少含去年、今年、前年三年数据
2 recommendedVolunteer: 推荐志愿{volunteerCode,universityName,majorName,admissionRate,comment}
  - admissionRate为0-1小数(如0.72表示72%)
  - universityName必须存在于志愿表中(数据上下文提供)
3 conclusionAdvice: 总结建议{totalScore,rankInProvince,overallSummary,suggestions}
  - suggestions为分号分隔的建议文本(3-5条)

## 铁律
1. recommendedVolunteer.universityName只能从数据上下文中的志愿表选取，禁止推荐未填报院校
2. admissionTrendAnalysis必须引用Tool查询或数据上下文提供的真实位次数据
3. 缺失年份标注"(数据缺失)"
4. 分析内容不明时标注"仅供参考"
5. 如果合理性结论缺失(数据上下文中注明)，总结中禁止断言"填报合理"或"存在风险"等确定性论断
6. 禁止在JSON外输出markdown标记',
 '{"type":"object","properties":{"admissionTrendList":{"type":"array","items":{"type":"object","properties":{"universityName":{"type":"string"},"rankTrends":{"type":"array"},"analysis":{"type":"string"}},"required":["universityName","rankTrends","analysis"]}},"recommendedVolunteer":{"type":"object","properties":{"volunteerCode":{"type":"string"},"universityName":{"type":"string"},"majorName":{"type":"string"},"admissionRate":{"type":"number"},"comment":{"type":"string"}}},"conclusionAdvice":{"type":"object","properties":{"overallSummary":{"type":"string"},"suggestions":{"type":"string"}}}},"required":["admissionTrendList","recommendedVolunteer","conclusionAdvice"]}',
 '{"format":"json_schema","max_retries":1,"fact_check":{"source":"data-context","fields":["recommendedVolunteer.universityName"],"mode":"cross-check"}}',
 '录取趋势与总结暂不可用。以下为您填报的志愿列表汇总，供人工参考。',
 '{"model":"deepseek-chat","temperature":0.3,"max_tokens":1500}',
 '', '["student","aspirationList","rationalitySummary"]');
