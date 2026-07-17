/**
 * 模板变量定义库
 * 
 * 运营拖拽变量到模板中，自动插入正确的FreeMarker语法
 * 按数据源分组，便于查找
 */

const VARIABLE_CATEGORIES = [
    {
        name: 'student - 学生信息',
        icon: 'mdi-account-school',
        variables: [
            { name: 'student.name', type: 'String', desc: '学生姓名' },
            { name: 'student.schoolName', type: 'String', desc: '学校名称' },
            { name: 'student.province', type: 'String', desc: '省份' },
            { name: 'student.grade', type: 'Number', desc: '年级' },
            { name: 'student.subjectCombination', type: 'String', desc: '选科组合' },
            { name: 'student.totalScore', type: 'Number', desc: '总分' },
            { name: 'student.rank', type: 'Number', desc: '位次排名' },
            { name: 'student.phone', type: 'String', desc: '手机号' },
            { name: 'student.idCard', type: 'String', desc: '身份证号' },
            { name: 'student.gender', type: 'String', desc: '性别' },
            { name: 'student.wenli', type: 'String', desc: '文/理科' },
            { name: 'student.graduationYear', type: 'Number', desc: '毕业年份' }
        ]
    },
    {
        name: 'scores - 成绩数据',
        icon: 'mdi-chart-line',
        variables: [
            { name: 'scores', type: 'List', desc: '成绩列表' },
            { name: 'scores[].examType', type: 'String', desc: '考试类型' },
            { name: 'scores[].examDate', type: 'String', desc: '考试日期' },
            { name: 'scores[].totalScore', type: 'Number', desc: '总分' },
            { name: 'scores[].schoolRank', type: 'Number', desc: '校排名' },
            { name: 'scores[].provinceRank', type: 'Number', desc: '省排名' },
            { name: 'scores[].yuwen', type: 'Number', desc: '语文' },
            { name: 'scores[].shuxue', type: 'Number', desc: '数学' },
            { name: 'scores[].yingyu', type: 'Number', desc: '英语' },
            { name: 'scores[].wuli', type: 'Number', desc: '物理' },
            { name: 'scores[].huaxue', type: 'Number', desc: '化学' },
            { name: 'scores[].shengwu', type: 'Number', desc: '生物' },
            { name: 'scores[].lishi', type: 'Number', desc: '历史' },
            { name: 'scores[].dili', type: 'Number', desc: '地理' },
            { name: 'scores[].zhengzhi', type: 'Number', desc: '政治' }
        ]
    },
    {
        name: 'aspiration - 志愿信息',
        icon: 'mdi-format-list-checkbox',
        variables: [
            { name: 'aspirationList', type: 'List', desc: '志愿列表' },
            { name: 'aspirationList[].universityName', type: 'String', desc: '院校名称' },
            { name: 'aspirationList[].majorName', type: 'String', desc: '专业名称' },
            { name: 'aspirationList[].batch', type: 'String', desc: '批次' },
            { name: 'aspirationList[].priority', type: 'Number', desc: '优先级' },
            { name: 'aspirationList[].isAdjustable', type: 'Boolean', desc: '是否服从调剂' }
        ]
    },
    {
        name: 'recommend - 推荐结果',
        icon: 'mdi-star-box',
        variables: [
            { name: 'recommendList', type: 'List', desc: '推荐院校列表' },
            { name: 'recommendList[].uniName', type: 'String', desc: '院校名称' },
            { name: 'recommendList[].probability', type: 'String', desc: '匹配度/概率' },
            { name: 'recommendList[].tier', type: 'String', desc: '档位(冲/稳/保)' },
            { name: 'recommendList[].admissionScore', type: 'Number', desc: '录取分数' },
            { name: 'recommendList[].planNum', type: 'Number', desc: '计划招生数' },
            { name: 'recommendList[].lastYearScore', type: 'Number', desc: '去年录取分' },
            { name: 'recommendList[].province', type: 'String', desc: '院校所在省份' }
        ]
    },
    {
        name: 'report - 报告元数据',
        icon: 'mdi-file-document',
        variables: [
            { name: 'reportTitle', type: 'String', desc: '报告标题' },
            { name: 'reportType', type: 'String', desc: '报告类型' },
            { name: 'generateDate', type: 'String', desc: '生成日期' },
            { name: 'reportLevel', type: 'String', desc: '报告级别' },
            { name: 'userLevel', type: 'Number', desc: '用户付费等级' }
        ]
    },
    {
        name: 'ai - AI生成内容',
        icon: 'mdi-robot',
        variables: [
            { name: 'aiAdvice.summary', type: 'String', desc: 'AI建议摘要' },
            { name: 'aiAdvice.recommendations', type: 'List', desc: 'AI建议列表' },
            { name: 'aiAdvice.riskWarnings', type: 'List', desc: '风险提示' },
            { name: 'aiAnalysis.trendAnalysis', type: 'String', desc: '趋势分析' },
            { name: 'aiAnalysis.strengthSubjects', type: 'List', desc: '优势学科' },
            { name: 'aiAnalysis.weakSubjects', type: 'List', desc: '薄弱学科' },
            { name: 'aiAnalysis.predictedScore', type: 'Object', desc: '预测分数' },
            { name: 'aiPolicy.summary', type: 'String', desc: '政策摘要' },
            { name: 'aiPolicy.policyChanges', type: 'List', desc: '政策变化列表' }
        ]
    }
];

/**
 * 获取变量的FreeMarker语法
 */
function getVariableSyntax(varName, varType) {
    // 列表类型 - 生成循环
    if (varType === 'List' && !varName.includes('[]')) {
        return `<#list ${varName} as item>\n  ${itemSyntax(varName)}\n</#list>`;
    }
    // 数组元素访问
    if (varName.includes('[]')) {
        const base = varName.replace('[]', '');
        const field = varName.split('.').pop();
        return `\${item.${field}!"-"}`;
    }
    // 对象属性
    if (varType === 'Object' || varName.includes('.')) {
        return `\${${varName}!""}`;
    }
    // 基础类型
    const defaultVal = varType === 'Number' ? '0' : (varType === 'Boolean' ? 'false' : '""');
    return `\${${varName}!${defaultVal}}`;
}

function itemSyntax(listName) {
    const mappings = {
        'scores': '  <p>${item.examType!""}: ${item.totalScore!""}分 (排名: ${item.schoolRank!"-"})</p>',
        'aspirationList': '  <p>${item.universityName!""} - ${item.majorName!""}</p>',
        'recommendList': '  <p>${item.uniName!""} [${item.tier!""}] 匹配度: ${item.probability!""}</p>',
        'aiAdvice.recommendations': '  <p><strong>${item.category!""}</strong>: ${item.content!""}</p>',
        'aiAnalysis.strengthSubjects': '  <span>${item}</span>',
        'aiAnalysis.weakSubjects': '  <span>${item}</span>',
        'aiAdvice.riskWarnings': '  <li>${item}</li>',
        'aiPolicy.policyChanges': '  <div><strong>${item.title!""}</strong><p>${item.impact!""}</p></div>'
    };
    return mappings[listName] || '  <p>${item}</p>';
}
