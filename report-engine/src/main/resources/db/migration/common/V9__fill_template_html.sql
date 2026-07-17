-- V9: 填充12份模板的 FreeMarker HTML 内容（自包含，无需外部 include）

-- 共享 CSS 部分
SET @css = '<style>
  body{font-family:SimSun,serif;padding:30px;color:#1e293b;line-height:1.8}
  .header{text-align:center;border-bottom:2px solid #2563eb;padding-bottom:15px;margin-bottom:25px}
  .header h1{color:#2563eb;margin:10px 0}
  .student-info{display:flex;justify-content:center;gap:25px;margin:12px 0;color:#475569}
  .section{margin:20px 0;padding:15px;background:#f8fafc;border-radius:8px}
  .section h2{color:#1a1a2e;border-left:4px solid #2563eb;padding-left:10px;margin-bottom:12px}
  table.data-table{width:100%;border-collapse:collapse;margin:10px 0}
  table.data-table th{background:#e2e8f0;padding:8px 12px;text-align:left;font-weight:600}
  table.data-table td{padding:8px 12px;border-bottom:1px solid #e2e8f0}
  table.data-table tr:nth-child(even){background:#f1f5f9}
  .ai-content{line-height:2;padding:10px 0}
  .ai-content h3{color:#2563eb;margin:15px 0 8px}
  .footer{text-align:center;font-size:11px;color:#94a3b8;margin-top:30px;padding-top:15px;border-top:1px solid #e2e8f0}
  .note{color:#94a3b8;font-size:12px;font-style:italic}
  .badge{display:inline-block;padding:2px 8px;border-radius:4px;font-size:12px}
  .badge-chong{background:#fef2f2;color:#dc2626}
  .badge-wen{background:#fffbeb;color:#d97706}
  .badge-bao{background:#ecfdf5;color:#059669}
</style>';

SET @header_common = '<div class="header">
  <h1>${reportTitle!"升学报告"}</h1>
  <div class="student-info">
    <span>姓名：${student.name!"-"}</span>
    <span>学校：${student.schoolName!"-"}</span>
    <span>${.now?string("yyyy年MM月dd日")}</span>
  </div>
</div>';

SET @footer_common = '<div class="footer">
  <p>本报告由点点升学系统生成 | 数据来源：学校录入系统</p>
  <p class="note">报告中AI分析内容仅供参考，实际志愿填报请以官方发布为准</p>
</div>';

-- ===== A1: 升学评估-基础版 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"升学评估报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生基本信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>学校</td><td>${student.schoolName!"-"}</td></tr>',
  '<tr><td>省份</td><td>${student.province!"-"}</td><td>选科</td><td>${student.subjectCombination!"-"}</td></tr>',
  '<tr><td>总分</td><td>${student.totalScore!"-"}</td><td>位次</td><td>${student.rank!"-"}</td></tr></table></div>',
  @footer_common, '</body></html>'
) WHERE template_code = 'shengxue_A1';

-- ===== A2: 升学评估-标准版 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"升学评估报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生基本信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>学校</td><td>${student.schoolName!"-"}</td></tr>',
  '<tr><td>省份</td><td>${student.province!"-"}</td><td>选科</td><td>${student.subjectCombination!"-"}</td></tr>',
  '<tr><td>总分</td><td>${student.totalScore!"-"}</td><td>位次</td><td>${student.rank!"-"}</td></tr></table></div>',
  '<#if aiAnalysis??><div class="section"><h2>AI成绩分析</h2><div class="ai-content">${aiAnalysis}</div></div></#if>',
  @footer_common, '</body></html>'
) WHERE template_code = 'shengxue_A2';

-- ===== A3: 升学评估-专业版 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"升学评估报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生基本信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>学校</td><td>${student.schoolName!"-"}</td></tr>',
  '<tr><td>省份</td><td>${student.province!"-"}</td><td>选科</td><td>${student.subjectCombination!"-"}</td></tr>',
  '<tr><td>总分</td><td>${student.totalScore!"-"}</td><td>位次</td><td>${student.rank!"-"}</td></tr></table></div>',
  '<#if scores?? && scores?size gt 0><div class="section"><h2>历史成绩</h2><table class="data-table"><tr><th>考试</th><th>总分</th><th>排名</th></tr>',
  '<#list scores as s><tr><td>${s.examType!"-"}</td><td>${s.totalScore!"-"}</td><td>${s.schoolRank!"-"}</td></tr></#list></table></div></#if>',
  '<#if aiAnalysis??><div class="section"><h2>成绩趋势分析</h2><div class="ai-content">${aiAnalysis}</div></div></#if>',
  '<#if aiAdvice??><div class="section"><h2>升学建议</h2><div class="ai-content">${aiAdvice}</div></div></#if>',
  @footer_common, '</body></html>'
) WHERE template_code = 'shengxue_A3';

-- ===== B1: 选科沙盘-兴趣测评 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"选科沙盘报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生基本信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>省份</td><td>${student.province!"-"}</td></tr>',
  '<tr><td>学校</td><td>${student.schoolName!"-"}</td><td>当前选科</td><td>${student.subjectCombination!"未选择"}</td></tr></table></div>',
  '<div class="section"><h2>学科能力评估</h2><table class="data-table"><tr><th>科目</th><th>成绩</th><th>擅长程度</th></tr>',
  '<#assign subjects=["语文","数学","英语","物理","化学","生物","历史","地理","政治"]>',
  '<#list subjects as s><tr><td>${s}</td><td>${(student[s+"Score"])!"-"}</td><td>${(student[s+"Level"])!"-"}</td></tr></#list></table></div>',
  @footer_common, '</body></html>'
) WHERE template_code = 'xuanke_B1';

-- ===== B2: 选科沙盘-选科分析 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"选科分析报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生基本信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>省份</td><td>${student.province!"-"}</td></tr>',
  '<tr><td>学校</td><td>${student.schoolName!"-"}</td><td>当前选科</td><td>${student.subjectCombination!"未选择"}</td></tr></table></div>',
  '<#if aiAnalysis??><div class="section"><h2>选科分析</h2><div class="ai-content">${aiAnalysis}</div></div></#if>',
  '<#if aiAdvice??><div class="section"><h2>选科建议</h2><div class="ai-content">${aiAdvice}</div></div></#if>',
  @footer_common, '</body></html>'
) WHERE template_code = 'xuanke_B2';

-- ===== C1: 多元升学-强基计划 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"多元升学报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生基本信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>省份</td><td>${student.province!"-"}</td></tr>',
  '<tr><td>总分</td><td>${student.totalScore!"-"}</td><td>位次</td><td>${student.rank!"-"}</td></tr></table></div>',
  '<#if recommendList?? && recommendList?size gt 0><div class="section"><h2>推荐院校</h2><table class="data-table"><tr><th>院校</th><th>专业</th><th>要求</th></tr>',
  '<#list recommendList as r><tr><td>${r.universityName!"-"}</td><td>${r.major!"-"}</td><td>${r.requirement!"-"}</td></tr></#list></table></div></#if>',
  '<#if aiAnalysis??><div class="section"><h2>强基分析</h2><div class="ai-content">${aiAnalysis}</div></div></#if>',
  @footer_common, '</body></html>'
) WHERE template_code = 'duoyuan_C1';

-- ===== C2: 多元升学-综合评价 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"多元升学报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生基本信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>省份</td><td>${student.province!"-"}</td></tr>',
  '<tr><td>总分</td><td>${student.totalScore!"-"}</td><td>位次</td><td>${student.rank!"-"}</td></tr></table></div>',
  '<#if aiAnalysis??><div class="section"><h2>升学方案分析</h2><div class="ai-content">${aiAnalysis}</div></div></#if>',
  @footer_common, '</body></html>'
) WHERE template_code = 'duoyuan_C2';

-- ===== D1: 学情诊断-基础版 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"学情诊断报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>学校</td><td>${student.schoolName!"-"}</td></tr>',
  '<tr><td>总分</td><td>${student.totalScore!"-"}</td><td>位次</td><td>${student.rank!"-"}</td></tr></table></div>',
  '<#if scores?? && scores?size gt 0><div class="section"><h2>历史成绩</h2><table class="data-table"><tr><th>考试</th><th>总分</th><th>排名</th></tr>',
  '<#list scores as s><tr><td>${s.examType!"-"}</td><td>${s.totalScore!"-"}</td><td>${s.schoolRank!"-"}</td></tr></#list></table></div></#if>',
  @footer_common, '</body></html>'
) WHERE template_code = 'xueqing_D1';

-- ===== D2: 学情诊断-标准版 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"学情诊断报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>学校</td><td>${student.schoolName!"-"}</td></tr>',
  '<tr><td>总分</td><td>${student.totalScore!"-"}</td><td>位次</td><td>${student.rank!"-"}</td></tr></table></div>',
  '<#if scores?? && scores?size gt 0><div class="section"><h2>历史成绩</h2><table class="data-table"><tr><th>考试</th><th>总分</th><th>排名</th></tr>',
  '<#list scores as s><tr><td>${s.examType!"-"}</td><td>${s.totalScore!"-"}</td><td>${s.schoolRank!"-"}</td></tr></#list></table></div></#if>',
  '<#if aiAnalysis??><div class="section"><h2>成绩趋势</h2><div class="ai-content">${aiAnalysis}</div></div></#if>',
  @footer_common, '</body></html>'
) WHERE template_code = 'xueqing_D2';

-- ===== D3: 学情诊断-深度版 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"学情诊断报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>学校</td><td>${student.schoolName!"-"}</td></tr>',
  '<tr><td>总分</td><td>${student.totalScore!"-"}</td><td>位次</td><td>${student.rank!"-"}</td></tr></table></div>',
  '<#if scores?? && scores?size gt 0><div class="section"><h2>历史成绩</h2><table class="data-table"><tr><th>考试</th><th>总分</th><th>排名</th></tr>',
  '<#list scores as s><tr><td>${s.examType!"-"}</td><td>${s.totalScore!"-"}</td><td>${s.schoolRank!"-"}</td></tr></#list></table></div></#if>',
  '<#if aiAnalysis??><div class="section"><h2>成绩趋势分析</h2><div class="ai-content">${aiAnalysis}</div></div></#if>',
  '<#if aiAdvice??><div class="section"><h2>深度诊断报告</h2><div class="ai-content">${aiAdvice}</div></div></#if>',
  @footer_common, '</body></html>'
) WHERE template_code = 'xueqing_D3';

-- ===== E1: 志愿AI诊断 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"志愿诊断报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>省份</td><td>${student.province!"-"}</td></tr>',
  '<tr><td>总分</td><td>${student.totalScore!"-"}</td><td>位次</td><td>${student.rank!"-"}</td></tr>',
  '<tr><td>选科</td><td colspan="3">${student.subjectCombination!"-"}</td></tr></table></div>',
  '<#if aiAnalysis??><div class="section"><h2>志愿分析</h2><div class="ai-content">${aiAnalysis}</div></div></#if>',
  '<#if aiAdvice??><div class="section"><h2>升学建议</h2><div class="ai-content">${aiAdvice}</div></div></#if>',
  '<#if aiPolicy??><div class="section"><h2>政策解读</h2><div class="ai-content">${aiPolicy}</div></div></#if>',
  @footer_common, '</body></html>'
) WHERE template_code = 'zhiyuan_E1';

-- ===== E2: 志愿AI诊断+冲稳保 =====
UPDATE t_report_template SET html_content = CONCAT(
  '<!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"志愿诊断报告"}</title>', @css, '</head><body>',
  @header_common,
  '<div class="section"><h2>学生信息</h2><table class="data-table">',
  '<tr><td>姓名</td><td>${student.name!"-"}</td><td>省份</td><td>${student.province!"-"}</td></tr>',
  '<tr><td>总分</td><td>${student.totalScore!"-"}</td><td>位次</td><td>${student.rank!"-"}</td></tr>',
  '<tr><td>选科</td><td colspan="3">${student.subjectCombination!"-"}</td></tr></table></div>',
  '<#if chongList?? && chongList?size gt 0><div class="section"><h2><span class="badge badge-chong">冲</span>冲刺院校</h2><table class="data-table"><tr><th>院校</th><th>最低分</th><th>位次</th></tr>',
  '<#list chongList as c><tr><td>${c.universityName!"-"}</td><td>${c.minScore!"-"}</td><td>${c.minRank!"-"}</td></tr></#list></table></div></#if>',
  '<#if wenList?? && wenList?size gt 0><div class="section"><h2><span class="badge badge-wen">稳</span>稳妥院校</h2><table class="data-table"><tr><th>院校</th><th>最低分</th><th>位次</th></tr>',
  '<#list wenList as w><tr><td>${w.universityName!"-"}</td><td>${w.minScore!"-"}</td><td>${w.minRank!"-"}</td></tr></#list></table></div></#if>',
  '<#if baoList?? && baoList?size gt 0><div class="section"><h2><span class="badge badge-bao">保</span>保底院校</h2><table class="data-table"><tr><th>院校</th><th>最低分</th><th>位次</th></tr>',
  '<#list baoList as b><tr><td>${b.universityName!"-"}</td><td>${b.minScore!"-"}</td><td>${b.minRank!"-"}</td></tr></#list></table></div></#if>',
  '<#if aiAnalysis??><div class="section"><h2>冲稳保分析</h2><div class="ai-content">${aiAnalysis}</div></div></#if>',
  @footer_common, '</body></html>'
) WHERE template_code = 'zhiyuan_E2';
