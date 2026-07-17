-- V8: 12份报告模板迁移（从旧系统 questionType 映射到新引擎 template_code）
-- 模板HTML使用统一的FreeMarker布局，运营后续可通过编辑器调整

-- ===== 升学评估解读 A1~A3 =====
INSERT IGNORE INTO t_report_template (template_code, template_name, category, html_content, version, status, version_gray_percent, agent_gray_percent) VALUES

('shengxue_A1', '升学评估-基础版', 'EVALUATION', '#include("base_layout.ftl")', '1.0', 2, 100, 0),
('shengxue_A2', '升学评估-标准版', 'EVALUATION', '#include("base_layout.ftl")', '1.0', 2, 100, 0),
('shengxue_A3', '升学评估-专业版', 'EVALUATION', '#include("base_layout.ftl")', '1.0', 2, 100, 50),

-- ===== 选科沙盘 B1~B2 =====
('xuanke_B1', '选科沙盘-兴趣测评', 'SUBJECT', '#include("base_layout.ftl")', '1.0', 2, 100, 0),
('xuanke_B2', '选科沙盘-选科分析', 'SUBJECT', '#include("base_layout.ftl")', '1.0', 2, 100, 0),

-- ===== 多元升学 C1~C2 =====
('duoyuan_C1', '多元升学-强基计划', 'MULTI', '#include("base_layout.ftl")', '1.0', 2, 100, 0),
('duoyuan_C2', '多元升学-综合评价', 'MULTI', '#include("base_layout.ftl")', '1.0', 2, 100, 0),

-- ===== 学情诊断 D1~D3 =====
('xueqing_D1', '学情诊断-基础版', 'DIAGNOSIS', '#include("base_layout.ftl")', '1.0', 2, 100, 0),
('xueqing_D2', '学情诊断-标准版', 'DIAGNOSIS', '#include("base_layout.ftl")', '1.0', 2, 100, 0),
('xueqing_D3', '学情诊断-深度版', 'DIAGNOSIS', '#include("base_layout.ftl")', '1.0', 2, 100, 50),

-- ===== 志愿AI诊断 E1~E2 =====
('zhiyuan_E1', '志愿AI诊断', 'VOLUNTEER', '#include("base_layout.ftl")', '1.0', 2, 100, 50),
('zhiyuan_E2', '志愿AI诊断(冲稳保)', 'VOLUNTEER', '#include("base_layout.ftl")', '1.0', 2, 100, 50);

-- ===== 各模板章节配置 =====
-- 升学评估 A1 (基础版): 页头 + 学生信息 + 数据表格
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'header', '报告页头', 'static_header', 1, 1, 0, 0
FROM t_report_template t WHERE t.template_code = 'shengxue_A1';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'student_info', '学生信息', 'data_table', 1, 2, 0, 0
FROM t_report_template t WHERE t.template_code = 'shengxue_A1';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'footer', '报告页脚', 'static_footer', 1, 3, 0, 0
FROM t_report_template t WHERE t.template_code = 'shengxue_A1';

-- 升学评估 A2 (标准版): + 成绩分析AI
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'score_analysis', '成绩分析', 'ai_analysis', 2, 3, 1, 0.25
FROM t_report_template t WHERE t.template_code = 'shengxue_A2';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, s.section_code, s.section_name, s.type_code, s.min_level, s.render_order, s.ai_generated, s.ai_weight
FROM t_template_section s, t_report_template t
WHERE s.template_id = (SELECT id FROM t_report_template WHERE template_code = 'shengxue_A1')
AND t.template_code = 'shengxue_A2';

-- 升学评估 A3 (专业版): + 升学建议AI + 政策解读AI
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'ai_advice', '升学建议', 'ai_advice', 3, 4, 1, 0.25
FROM t_report_template t WHERE t.template_code = 'shengxue_A3';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'ai_policy', '政策解读', 'ai_policy', 4, 5, 1, 0.15
FROM t_report_template t WHERE t.template_code = 'shengxue_A3';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, s.section_code, s.section_name, s.type_code, s.min_level, s.render_order, s.ai_generated, s.ai_weight
FROM t_template_section s, t_report_template t
WHERE s.template_id = (SELECT id FROM t_report_template WHERE template_code = 'shengxue_A2')
AND t.template_code = 'shengxue_A3';

-- 选科沙盘 B1 (兴趣测评)
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'section_code', 'section_name', 'type_code', 1, s.render_order, s.ai_generated, s.ai_weight
FROM t_template_section s, t_report_template t
WHERE s.template_id = (SELECT id FROM t_report_template WHERE template_code = 'shengxue_A2')
AND t.template_code = 'xuanke_B1';

-- 选科沙盘 B2 (选科分析): + AI建议
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'subject_advice', '选科建议', 'ai_advice', 2, 4, 1, 0.30
FROM t_report_template t WHERE t.template_code = 'xuanke_B2';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, s.section_code, s.section_name, s.type_code, s.min_level, s.render_order, s.ai_generated, s.ai_weight
FROM t_template_section s, t_report_template t
WHERE s.template_id = (SELECT id FROM t_report_template WHERE template_code = 'xuanke_B1')
AND t.template_code = 'xuanke_B2';

-- 多元升学 C1/C2
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'section_code', 'section_name', 'type_code', 1, s.render_order, s.ai_generated, s.ai_weight
FROM t_template_section s, t_report_template t
WHERE s.template_id = (SELECT id FROM t_report_template WHERE template_code = 'shengxue_A2')
AND t.template_code = 'duoyuan_C1';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'plan_analysis', '升学方案分析', 'ai_analysis', 2, 4, 1, 0.30
FROM t_report_template t WHERE t.template_code = 'duoyuan_C2';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, s.section_code, s.section_name, s.type_code, s.min_level, s.render_order, s.ai_generated, s.ai_weight
FROM t_template_section s, t_report_template t
WHERE s.template_id = (SELECT id FROM t_report_template WHERE template_code = 'duoyuan_C1')
AND t.template_code = 'duoyuan_C2';

-- 学情诊断 D1/D2/D3
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'section_code', 'section_name', 'type_code', 1, s.render_order, s.ai_generated, s.ai_weight
FROM t_template_section s, t_report_template t
WHERE s.template_id = (SELECT id FROM t_report_template WHERE template_code = 'shengxue_A1')
AND t.template_code = 'xueqing_D1';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'trend_analysis', '成绩趋势', 'ai_analysis', 2, 3, 1, 0.25
FROM t_report_template t WHERE t.template_code = 'xueqing_D2';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, s.section_code, s.section_name, s.type_code, s.min_level, s.render_order, s.ai_generated, s.ai_weight
FROM t_template_section s, t_report_template t
WHERE s.template_id = (SELECT id FROM t_report_template WHERE template_code = 'xueqing_D1')
AND t.template_code = 'xueqing_D2';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'deep_analysis', '深度诊断', 'ai_advice', 3, 4, 1, 0.20
FROM t_report_template t WHERE t.template_code = 'xueqing_D3';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, s.section_code, s.section_name, s.type_code, s.min_level, s.render_order, s.ai_generated, s.ai_weight
FROM t_template_section s, t_report_template t
WHERE s.template_id = (SELECT id FROM t_report_template WHERE template_code = 'xueqing_D2')
AND t.template_code = 'xueqing_D3';

-- 志愿AI诊断 E1/E2
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'section_code', 'section_name', 'type_code', 1, s.render_order, s.ai_generated, s.ai_weight
FROM t_template_section s, t_report_template t
WHERE s.template_id = (SELECT id FROM t_report_template WHERE template_code = 'shengxue_A3')
AND t.template_code = 'zhiyuan_E1';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, 'chong_wen_bao', '冲稳保推荐', 'ai_analysis', 3, 5, 1, 0.30
FROM t_report_template t WHERE t.template_code = 'zhiyuan_E2';
INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight)
SELECT t.id, s.section_code, s.section_name, s.type_code, s.min_level, s.render_order, s.ai_generated, s.ai_weight
FROM t_template_section s, t_report_template t
WHERE s.template_id = (SELECT id FROM t_report_template WHERE template_code = 'zhiyuan_E1')
AND t.template_code = 'zhiyuan_E2';
