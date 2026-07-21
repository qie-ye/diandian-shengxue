-- V4: 初始化6种Section Type预定义库 (对齐模板配置文档§2.3)
INSERT IGNORE INTO t_section_type (type_code, type_name, category, default_prompt, output_schema, validation_rules, fallback_text, model_config, default_html, required_variables) VALUES

-- Type 1: ai_advice (升学建议)
('ai_advice', '升学建议', 'AI',
 '你是一个升学报告撰写助手。严格基于提供的结构化数据撰写，不得猜测或编造任何信息。如果数据不足以得出结论，直接说明"数据不足，无法给出建议"。使用温和鼓励的语气，引用具体分数和排名数据，推荐院校时列出3-5所并按录取概率排序。',
  '{"type":"object","properties":{"content":{"type":"string","description":"建议正文"},"universities":{"type":"array","items":{"type":"object","properties":{"name":{"type":"string"},"tier":{"type":"string","enum":["sprint","steady","safe"]},"probability":{"type":"number","minimum":0,"maximum":1}}},"keyTakeaway":{"type":"string","description":"一句话总结"}},"required":["content","keyTakeaway"]}}',
 '{"format":"json_schema","fact_check":{"source":"data-asset","fields":["universities[].name"],"mode":"cross-check"},"max_retries":1}',
 'AI升学建议暂不可用。以下为基于历史数据的基础分析，请联系客服获取详细评估。',
 '{"model":"deepseek-chat","temperature":0.3,"max_tokens":2000}',
 '<section class="report-section ai-advice"><h2>升学建议</h2><div class="ai-content">${ai.advice.content}</div><#if ai.advice.universities??><div class="uni-recommendation"><h3>推荐院校</h3><#list ai.advice.universities as uni><div class="uni-card tier-${uni.tier}"><span class="uni-name">${uni.name}</span><span class="uni-tier">${uni.tier}</span></div></#list></div></#if><blockquote class="key-takeaway">${ai.advice.keyTakeaway}</blockquote></section>',
 '["student.name","student.score","student.provinceRank","recommend.universities"]'),

-- Type 2: ai_analysis (学情分析)
('ai_analysis', '学情分析', 'AI',
 '你是一个教育数据分析助手。基于输入的考试成绩进行客观分析。只描述数据反映的事实，不做主观推测。使用百分比和排名来量化分析结果，对比年级平均分和同省平均分，指出强弱科目并给出提升方向建议。禁止说"你很优秀"等评论性话语，改为"语文成绩高于年级平均分12%"。',
 '{"type":"object","properties":{"overview":{"type":"string","description":"总评"},"subjects":{"type":"array","items":{"type":"object","properties":{"name":{"type":"string"},"score":{"type":"number"},"vs_grade_avg":{"type":"number"},"level":{"type":"string","enum":["strong","normal","weak"]}}}},"trend":{"type":"string","description":"成绩趋势描述"}},"required":["overview"]}',
 '{"format":"json_schema","fact_check":{"source":"sql_local","fields":["subjects[].score"],"mode":"tolerance","tolerance":1},"max_retries":1}',
 '学情分析数据加载失败，请刷新页面后重试。',
 '{"model":"deepseek-chat","temperature":0.2,"max_tokens":2000}',
 '<section class="report-section ai-analysis"><h2>学情分析</h2><p class="overview">${ai.analysis.overview}</p><div class="subject-grid"><#list ai.analysis.subjects as s><div class="subject-row level-${s.level}"><span class="subj-name">${s.name}</span><span class="subj-score">${s.score}</span></div></#list></div><p class="trend">${ai.analysis.trend}</p></section>',
 '["student.name","scores","gradeAvg"]'),

-- Type 3: ai_summary (报告摘要)
('ai_summary', '报告摘要', 'AI',
 '你是一个报告摘要撰写助手。基于报告各部分的结论，用简洁的语言总结核心要点。3-5个要点，每个不超过50字。避免复述数据，提炼结论。如果你是家长，看完这3条就能做出判断。',
 '{"type":"object","properties":{"points":{"type":"array","items":{"type":"string"},"minItems":3,"maxItems":5},"overallScore":{"type":"number","minimum":1,"maximum":100,"description":"综合评分"}},"required":["points"]}',
 '{"format":"json_schema","max_retries":1}',
 '摘要生成失败，请查看完整报告。',
 '{"model":"deepseek-chat","temperature":0.5,"max_tokens":800}',
 '<section class="report-section ai-summary"><h2>报告摘要</h2><div class="summary-score">综合评分：${ai.summary.overallScore}</div><ul class="summary-points"><#list ai.summary.points as p><li>${p}</li></#list></ul></section>',
 '["student.name","report.sections"]'),

-- Type 4: ai_plan (升学规划)
('ai_plan', '升学规划', 'AI',
 '你是一个升学规划顾问。基于学生的当前成绩、目标院校和剩余时间，生成个性化备考计划。按月份拆分为阶段性目标（3-5个月份），每月包含核心任务+预期提升分数+具体行动项（2-3条）。最后给出风险提示。语气鼓励但不浮夸，用具体数字说话。',
  '{"type":"object","properties":{"goal":{"type":"string","description":"升学总目标"},"months":{"type":"array","items":{"type":"object","properties":{"month":{"type":"string"},"task":{"type":"string"},"target_score":{"type":"number"},"actions":{"type":"array","items":{"type":"string"}}}}},"riskWarning":{"type":"string"}},"required":["goal"]}',
 '{"format":"json_schema","max_retries":1}',
 '升学规划生成失败，请联系客服获取人工规划。',
 '{"model":"deepseek-chat","temperature":0.4,"max_tokens":2500}',
 '<section class="report-section ai-plan"><h2>升学规划</h2><p class="goal">${ai.plan.goal}</p><div class="month-plan"><#list ai.plan.months as m><div class="month-card"><h4>${m.month}</h4><p>${m.task}（目标+${m.target_score}分）</p><ul><#list m.actions as a><li>${a}</li></#list></ul></div></#list></div><p class="risk">${ai.plan.riskWarning}</p></section>',
 '["student.name","student.score","target.score","context.monthsRemaining"]'),

-- Type 5: data_table (数据表格)
('data_table', '数据表格', 'DATA',
 NULL, NULL, NULL, NULL, NULL,
 '<section class="report-section data-table"><#if section.title??><h2>${section.title}</h2></#if><table class="data-table"><thead><tr><#list headers as h><th>${h}</th></#list></tr></thead><tbody><#list rows as row><tr><#list row as cell><td>${cell!"-"}</td></#list></tr></#list></tbody></table></section>',
 '["headers","rows"]'),

-- Type 6: static_text (静态文案)
('static_text', '静态文案', 'STATIC',
 NULL, NULL, NULL, NULL, NULL,
 '<section class="report-section static-text"><#if section.title??><h2>${section.title}</h2></#if><div class="static-content">${section.content}</div></section>',
 '["section.title","section.content"]');
