-- R__seed.sql: 开发用种子数据（Repeatable Migration，INSERT IGNORE避免冲突）

-- 演示模板
INSERT IGNORE INTO t_report_template (template_code, template_name, category, html_content, version, status, data_source_config, theme_id) VALUES
('demo_test', '演示模板', 'MULTI',
 '<!DOCTYPE html>
<html>
<head>
    <meta charset="UTF-8">
    <title>${reportTitle!"测试报告"}</title>
    <style>
        body { font-family: "SimSun", serif; padding: 20px; color: #1e293b; }
        .header { text-align: center; border-bottom: 2px solid #2563eb; padding-bottom: 20px; margin-bottom: 30px; }
        .header h1 { color: #2563eb; margin: 10px 0; }
        .student-info { display: flex; justify-content: center; gap: 30px; margin: 15px 0; }
        .section { margin: 25px 0; padding: 15px; background: #f8fafc; border-radius: 8px; }
        .section h2 { color: #1a1a2e; border-left: 4px solid #2563eb; padding-left: 10px; }
        table.data-table { width: 100%; border-collapse: collapse; margin: 15px 0; }
        table.data-table th { background: #e2e8f0; padding: 10px; text-align: left; }
        table.data-table td { padding: 8px 10px; border-bottom: 1px solid #e2e8f0; }
        .footer { text-align: center; font-size: 12px; color: #64748b; margin-top: 40px; padding-top: 20px; border-top: 1px solid #e2e8f0; }
        .ai-content { line-height: 1.8; }
        .confidence-high { color: #10b981; }
        .confidence-medium { color: #f59e0b; }
        .confidence-low { color: #ef4444; }
    </style>
</head>
<body>
    <div class="header">
        <h1>${reportTitle!"升学评估报告"}</h1>
        <div class="student-info">
            <span>姓名: ${student.name!"未填写"}</span>
            <span>学校: ${student.schoolName!"未填写"}</span>
            <span>省份: ${student.province!"未填写"}</span>
        </div>
    </div>

    <div class="section">
        <h2>学生基本信息</h2>
        <p>年级: ${student.grade!"-"} | 选科: ${student.subjectCombination!"-"}</p>
        <p>总分: ${student.totalScore!"-"} | 位次: ${student.rank!"-"}</p>
    </div>

    <#if scores??>
    <div class="section">
        <h2>成绩记录</h2>
        <table class="data-table">
            <thead><tr><th>考试类型</th><th>日期</th><th>总分</th><th>校排名</th></tr></thead>
            <tbody>
            <#list scores as s>
                <tr><td>${s.examType!"-"}</td><td>${s.examDate!"-"}</td><td>${s.totalScore!"-"}</td><td>${s.schoolRank!"-"}</td></tr>
            </#list>
            </tbody>
        </table>
    </div>
    </#if>

    <#if aiAnalysis??>
    <div class="section">
        <h2>AI 分析</h2>
        <div class="ai-content">${aiAnalysis!"暂无分析内容"}</div>
    </div>
    </#if>

    <#if recommendList??>
    <div class="section">
        <h2>推荐院校</h2>
        <table class="data-table">
            <thead><tr><th>院校</th><th>匹配度</th><th>档位</th></tr></thead>
            <tbody>
            <#list recommendList as r>
                <tr><td>${r.uniName!"-"}</td><td>${r.probability!"-"}</td><td>${r.tier!"-"}</td></tr>
            </#list>
            </tbody>
        </table>
    </div>
    </#if>

    <div class="footer">
        <p>本报告由点点升学智能生成 | 仅供参考</p>
        <p>生成时间: ${.now?string("yyyy年MM月dd日 HH:mm")}</p>
    </div>
</body>
</html>',
 'v1.0', 2,
 '{"sources":[{"id":"student","type":"BUILTIN","config":{"function":"demoStudent","resultKey":"student"}},{"id":"scores","type":"BUILTIN","config":{"function":"demoScores","resultKey":"scores"}},{"id":"date","type":"BUILTIN","config":{"function":"getCurrentDate","resultKey":"generateDate"}}],"executionOrder":["student","scores","date"]}',
 1);

-- 演示模板的章节配置
SET @demo_template_id = (SELECT id FROM t_report_template WHERE template_code = 'demo_test');

INSERT IGNORE INTO t_template_section (template_id, section_code, section_name, type_code, min_level, render_order, ai_generated, ai_weight) VALUES
(@demo_template_id, 'header', '报告页头', 'static_header', 1, 1, 0, 0),
(@demo_template_id, 'student_info', '学生信息', 'data_table', 1, 2, 0, 0),
(@demo_template_id, 'scores', '成绩记录', 'data_table', 1, 3, 0, 0),
(@demo_template_id, 'ai_analysis', 'AI分析', 'ai_analysis', 2, 4, 1, 0.25),
(@demo_template_id, 'recommend', '推荐院校', 'ai_advice', 3, 5, 1, 0.35),
(@demo_template_id, 'footer', '报告页脚', 'static_footer', 1, 6, 0, 0);
