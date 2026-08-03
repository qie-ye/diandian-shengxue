/**
 * 模板变量定义库 — E1 志愿AI诊断模版专用
 *
 * 运营拖拽变量到模板中，自动插入正确的FreeMarker语法
 * 按数据源分组，便于查找
 */

var VARIABLE_CATEGORIES = [
    {
        name: '考生信息',
        icon: 'mdi-account-school',
        variables: [
            { name: 'student.score', type: 'Number', desc: '高考总分', exampleValue: '600' },
            { name: 'student.rank', type: 'Number', desc: '全省位次', exampleValue: '25000' },
            { name: 'student.beatPercent', type: 'Number', desc: '超越百分比', exampleValue: '85' },
            { name: 'province', type: 'String', desc: '省份', exampleValue: '广东' },
            { name: 'subjectCombination', type: 'String', desc: '选科组合', exampleValue: '物理+化学+生物' },
            { name: 'batch', type: 'String', desc: '批次', exampleValue: '本科批' },
            { name: 'reportTitle', type: 'String', desc: '报告标题', exampleValue: '志愿填报分析报告' }
        ]
    },
    {
        name: '合理性诊断 (Agent1)',
        icon: 'mdi-check-circle',
        variables: [
            { name: 'ai.overallEvaluation', type: 'String', desc: '整体评价（卡1）', exampleValue: '志愿表整体结构清晰...' },
            { name: 'ai.rationalityCheck.subjectMatch', type: 'String', desc: '选科匹配（卡2）', exampleValue: '匹配，选科覆盖目标专业要求' },
            { name: 'ai.rationalityCheck.tierReasonable', type: 'String', desc: '梯度合理性（卡2）', exampleValue: '合理，冲稳保梯度清晰' },
            { name: 'ai.rationalityCheck.lackSafeVolunteer', type: 'String', desc: '保底志愿（卡2）', exampleValue: '安全，保底志愿覆盖充分' },
            { name: 'ai.rationalityCheck.noAdjustmentSelected', type: 'String', desc: '服从调剂（卡2）', exampleValue: '已勾选，降低退档风险' },
            { name: 'ai.rationalityCheck.majorFocused', type: 'String', desc: '专业聚焦度（卡2）', exampleValue: '聚焦，专业方向明确' },
            { name: 'ai.rationalityCheck.tooConcentratedRegion', type: 'String', desc: '地域分布（卡2）', exampleValue: '分散，院校地域分布合理' },
            { name: 'ai.scoreRankAnalysis.levelEvaluation', type: 'String', desc: '位次解读（卡3）', exampleValue: '该生处于全省中上水平' },
            { name: 'ai.batchInfo.suggestion', type: 'String', desc: '批次建议（卡4）', exampleValue: '建议保持冲稳保梯度' }
        ]
    },
    {
        name: '就业市场 (Agent2)',
        icon: 'mdi-briefcase',
        variables: [
            { name: 'ai.employmentTrend.overallTrend', type: 'String', desc: '就业总趋势（卡7）', exampleValue: '整体呈现向AI方向倾斜' },
            { name: 'ai.salaryChart', type: 'Object', desc: '薪酬图表SVG（卡6）', exampleValue: '{width,height,lines,...}' },
            { name: 'ai.empChart', type: 'Object', desc: '就业图表SVG（卡7）', exampleValue: '{width,height,lines,...}' },
            { name: 'ai.chart_salary_png', type: 'String', desc: '薪酬PNG降级（卡6）', exampleValue: 'base64...' },
            { name: 'ai.chart_employment_png', type: 'String', desc: '就业PNG降级（卡7）', exampleValue: 'base64...' }
        ]
    },
    {
        name: '专业解读 (Agent2b)',
        icon: 'mdi-book-open-page-variant',
        variables: [
            { name: 'ai.majorInsights', type: 'List', desc: '专业解读列表（卡5）', exampleValue: '[{...}]' },
            { name: 'ai.majorInsights[].majorName', type: 'String', desc: '专业名称', exampleValue: '计算机类' },
            { name: 'ai.majorInsights[].visionText', type: 'String', desc: '视力与体检解读', exampleValue: '双眼视力5.0符合要求' },
            { name: 'ai.majorInsights[].bodyText', type: 'String', desc: '身高与体能适应性', exampleValue: '学习场景以室内研发为主' },
            { name: 'ai.majorInsights[].intentText', type: 'String', desc: '个人意向匹配度', exampleValue: '霍兰德代码RIA高度吻合' },
            { name: 'ai.majorInsights[].evalText', type: 'String', desc: '个性化评价', exampleValue: '身体条件与兴趣测评双重匹配' }
        ]
    },
    {
        name: '推荐总结 (Agent3)',
        icon: 'mdi-star',
        variables: [
            { name: 'ai.conclusionAdvice.grade', type: 'String', desc: '综合评级（卡11）', exampleValue: 'A+ 级（结构优秀）' },
            { name: 'ai.conclusionAdvice.overallSummary', type: 'String', desc: '专家总评（卡11）', exampleValue: '志愿表填报策略合理...' },
            { name: 'ai.conclusionAdvice.conclusions', type: 'List', desc: '诊断结论列表（卡11）', exampleValue: '[{title,text}]' },
            { name: 'ai.conclusionAdvice.conclusions[].title', type: 'String', desc: '结论标题', exampleValue: '梯度结构合理' },
            { name: 'ai.conclusionAdvice.conclusions[].text', type: 'String', desc: '结论详情', exampleValue: '冲稳保比例恰当...' },
            { name: 'ai.conclusionAdvice.tips', type: 'List', desc: '操作建议列表（卡11）', exampleValue: '[{title,text}]' },
            { name: 'ai.conclusionAdvice.tips[].title', type: 'String', desc: '建议标题', exampleValue: '勾选服从调剂' },
            { name: 'ai.conclusionAdvice.tips[].text', type: 'String', desc: '建议详情', exampleValue: '降低退档风险' },
            { name: 'ai.conclusionAdvice.suggestions', type: 'String', desc: '建议文本（降级）', exampleValue: '保持现有梯度;增加省外院校' }
        ]
    },
    {
        name: '推荐专业数据',
        icon: 'mdi-database',
        variables: [
            { name: 'recommendMajors.majors', type: 'List', desc: '推荐专业列表', exampleValue: '[{...}]' },
            { name: 'recommendMajors.majors[].majorName', type: 'String', desc: '专业名称', exampleValue: '计算机类' },
            { name: 'recommendMajors.majors[].matchReason', type: 'String', desc: '推荐理由', exampleValue: '与感兴趣学科方向相关' },
            { name: 'recommendMajors.majors[].avgSalary', type: 'Number', desc: '应届起薪（年薪）', exampleValue: '96000' },
            { name: 'recommendMajors.majors[].avgThreeSalary', type: 'Number', desc: '毕业三年年薪', exampleValue: '144000' },
            { name: 'recommendMajors.majors[].avgFiveSalary', type: 'Number', desc: '毕业五年年薪', exampleValue: '240000' },
            { name: 'recommendMajors.majors[].employmentRate', type: 'String', desc: '就业率', exampleValue: '88%-94%' },
            { name: 'recommendMajors.majors[].empGrowth', type: 'String', desc: '就业增长率', exampleValue: '+2.7%' },
            { name: 'recommendMajors.majors[].industries', type: 'List', desc: '行业分布（卡8）', exampleValue: '[{name,pct}]' },
            { name: 'recommendMajors.majors[].industries[].name', type: 'String', desc: '行业名称', exampleValue: '软件/信息技术服务' },
            { name: 'recommendMajors.majors[].industries[].pct', type: 'Number', desc: '行业占比', exampleValue: '48' },
            { name: 'recommendMajors.majors[].jobs', type: 'List', desc: '推荐职位（卡9）', exampleValue: '[{name,badge,salary,...}]' },
            { name: 'recommendMajors.majors[].jobs[].name', type: 'String', desc: '职位名称', exampleValue: '全栈开发工程师' },
            { name: 'recommendMajors.majors[].jobs[].badge', type: 'String', desc: '职位标签', exampleValue: '高需求/能力全面' },
            { name: 'recommendMajors.majors[].jobs[].salary', type: 'String', desc: '薪资范围', exampleValue: '15k - 28k' },
            { name: 'recommendMajors.majors[].jobs[].demand', type: 'String', desc: '需求程度', exampleValue: '极高' },
            { name: 'recommendMajors.majors[].jobs[].desc', type: 'String', desc: '职位描述', exampleValue: '负责前后端整体架构设计' },
            { name: 'recommendMajors.majors[].jobs[].tags', type: 'List', desc: '技术标签', exampleValue: '["React/Vue","Node.js"]' },
            { name: 'recommendMajors.aiGenerated', type: 'Boolean', desc: 'AI兜底标识', exampleValue: 'true' }
        ]
    },
    {
        name: '冲稳保推荐',
        icon: 'mdi-target',
        variables: [
            { name: 'recommendation.rush.universityName', type: 'String', desc: '冲-院校名（卡10）', exampleValue: '中山大学' },
            { name: 'recommendation.rush.majorName', type: 'String', desc: '冲-专业名（卡10）', exampleValue: '计算机科学与技术' },
            { name: 'recommendation.rush.admissionRate', type: 'Number', desc: '冲-录取概率', exampleValue: '0.25' },
            { name: 'recommendation.rush.comment', type: 'String', desc: '冲-分析说明', exampleValue: '近三年最低录取位次约1500名' },
            { name: 'recommendation.steady.universityName', type: 'String', desc: '稳-院校名（卡10）', exampleValue: '华南理工大学' },
            { name: 'recommendation.steady.majorName', type: 'String', desc: '稳-专业名（卡10）', exampleValue: '软件工程' },
            { name: 'recommendation.steady.admissionRate', type: 'Number', desc: '稳-录取概率', exampleValue: '0.78' },
            { name: 'recommendation.steady.comment', type: 'String', desc: '稳-分析说明', exampleValue: '近三年录取位次稳定' },
            { name: 'recommendation.safety.universityName', type: 'String', desc: '保-院校名（卡10）', exampleValue: '暨南大学' },
            { name: 'recommendation.safety.majorName', type: 'String', desc: '保-专业名（卡10）', exampleValue: '电子信息工程' },
            { name: 'recommendation.safety.admissionRate', type: 'Number', desc: '保-录取概率', exampleValue: '0.96' },
            { name: 'recommendation.safety.comment', type: 'String', desc: '保-分析说明', exampleValue: '近三年录取位次远低于考生位次' }
        ]
    },
    {
        name: '录取历史',
        icon: 'mdi-history',
        variables: [
            { name: 'majorHistory.majors', type: 'List', desc: '历史录取列表', exampleValue: '[{...}]' },
            { name: 'majorHistory.majors[].collegeName', type: 'String', desc: '院校名称', exampleValue: '中山大学' },
            { name: 'majorHistory.majors[].majorName', type: 'String', desc: '专业名称', exampleValue: '计算机科学与技术' },
            { name: 'majorHistory.majors[].cwbType', type: 'String', desc: '冲稳保类型', exampleValue: 'CHONG' },
            { name: 'majorHistory.majors[].history', type: 'List', desc: '历年录取数据', exampleValue: '[{year,planNum,minRank,minScore}]' },
            { name: 'majorHistory.majors[].history[].year', type: 'Number', desc: '年份', exampleValue: '2025' },
            { name: 'majorHistory.majors[].history[].minRank', type: 'Number', desc: '最低位次', exampleValue: '18000' },
            { name: 'majorHistory.majors[].history[].minScore', type: 'Number', desc: '最低分数', exampleValue: '645' }
        ]
    },
    {
        name: '填报策略',
        icon: 'mdi-lightbulb',
        variables: [
            { name: 'strategyGuide.provincialNote', type: 'String', desc: '本省填报提示（卡4）', exampleValue: '广东实行院校专业组填报模式' }
        ]
    },
    {
        name: '元信息与降级',
        icon: 'mdi-cog',
        variables: [
            { name: 'ai.meta.rationality', type: 'String', desc: '合理性状态', exampleValue: 'OK/FALLBACK/SKIPPED' },
            { name: 'ai.meta.employment', type: 'String', desc: '就业分析状态', exampleValue: 'OK/FALLBACK/SKIPPED' },
            { name: 'ai.meta.majorInsight', type: 'String', desc: '专业解读状态', exampleValue: 'OK/FALLBACK' },
            { name: 'ai.meta.recommend', type: 'String', desc: '推荐状态', exampleValue: 'OK/FALLBACK/SKIPPED' },
            { name: 'ai.meta.overall', type: 'String', desc: '整体状态', exampleValue: 'OK/PARTIAL/ALL_FAILED' },
            { name: 'ai.fallback.rationality', type: 'String', desc: '合理性降级文案', exampleValue: '志愿合理性分析暂不可用' },
            { name: 'ai.fallback.employment', type: 'String', desc: '就业降级文案', exampleValue: '就业市场分析暂不可用' },
            { name: 'ai.fallback.recommend', type: 'String', desc: '推荐降级文案', exampleValue: '录取趋势与总结暂不可用' }
        ]
    }
];

/**
 * 获取变量的FreeMarker语法
 */
// 根据变量名查询类型（默认 String）
function getVarType(varName) {
    for (var i = 0; i < VARIABLE_CATEGORIES.length; i++) {
        var vars = VARIABLE_CATEGORIES[i].variables;
        for (var j = 0; j < vars.length; j++) {
            if (vars[j].name === varName) return vars[j].type;
        }
    }
    return 'String';
}

function getVariableSyntax(varName, varType) {
    // 列表类型 - 生成循环
    if (varType === 'List' && !varName.includes('[]')) {
        return `[#list ${varName} as item]\n  ${itemSyntax(varName)}\n[/#list]`;
    }
    // 数组元素访问
    if (varName.includes('[]')) {
        var base = varName.replace('[]', '');
        var field = varName.split('.').pop();
        return `\${item.${field}!"-"}`;
    }
    // 对象属性
    if (varType === 'Object' || varName.includes('.')) {
        return `\${${varName}!""}`;
    }
    // 基础类型
    var defaultVal = varType === 'Number' ? '0' : (varType === 'Boolean' ? 'false' : '""');
    return `\${${varName}!${defaultVal}}`;
}

function itemSyntax(listName) {
    var mappings = {
        'ai.majorInsights': '  <p>${item.majorName!""}: ${item.evalText!""}</p>',
        'ai.conclusionAdvice.conclusions': '  <p><strong>${item.title!""}</strong>: ${item.text!""}</p>',
        'ai.conclusionAdvice.tips': '  <p><strong>${item.title!""}</strong>: ${item.text!""}</p>',
        'recommendMajors.majors': '  <p>${item.majorName!""} | 就业率: ${item.employmentRate!"-"} | 年薪: ${item.avgSalary!"-"}</p>',
        'majorHistory.majors': '  <p>${item.collegeName!""} - ${item.majorName!""} [${item.cwbType!""}]</p>'
    };
    return mappings[listName] || '  <p>${item}</p>';
}

// ============ 变量中文映射表 ============
var VAR_LABEL_MAP = {};

function rebuildVarLabelMap() {
    VAR_LABEL_MAP = {};
    VARIABLE_CATEGORIES.forEach(cat => {
        cat.variables.forEach(v => {
            VAR_LABEL_MAP[v.name] = v.desc;
        });
    });
}
rebuildVarLabelMap();

// ============ 画布变量占位符：分类与转换 ============

/**
 * 三分法判断文本节点内容的类型
 * @param {string} text 节点文本
 * @returns {{ type: 'variable'|'builtin'|'directive', varName?: string }}
 */
function classifyVariable(text) {
    if (!text || !/\$\{/.test(text)) return { type: 'unknown' };
    // 只处理以 ${ 开头的纯变量表达式
    var match = text.match(/^\$\{([^}!?]+)/);
    if (!match) return { type: 'unknown' };
    var inner = match[1].trim();
    // FreeMarker内置函数：以 . 开头
    if (/^\.\w/.test(inner)) return { type: 'builtin' };
    // 提取 ? 或 ! 之前的变量名
    var varName = inner.split('?')[0].split('!')[0].trim();
    return { type: 'variable', varName };
}

/**
 * 递归遍历 content JSON 树，将 ${...} 文本节点替换为中文占位符
 * @param {*} node content 树节点
 * @returns {*} 转换后的节点
 */
function transformVarPlaceholders(node) {
    if (!node || typeof node !== 'object') return node;
    if (Array.isArray(node)) return node.map(transformVarPlaceholders);

    // 文本节点含 ${...}（支持 text 和 components 两种属性）
    var textProp = node.text !== undefined ? 'text' : (node.components !== undefined && typeof node.components === 'string' ? 'components' : null);
    if (textProp && /\$\{/.test(node[textProp])) {
        // 整段是指令块 (<#list / <#if / [#list] / [#if])，不替换
        if (/^(<#|<\/#|\[#|\[\/#)/.test(node[textProp].trim())) return node;
        var result = classifyVariable(node[textProp]);
        if (result.type === 'variable') {
            var label = VAR_LABEL_MAP[result.varName];
            if (label) {
                return Object.assign({}, node, {
                    [textProp]: label,
                    type: 'dd-var-tag',
                    classes: [...(node.classes || []), 'dd-var-tag'],
                    attributes: Object.assign({}, node.attributes, {
                        'data-dd-var': result.varName,
                        'data-dd-type': getVarType(result.varName),
                        'title': label + ' · ' + result.varName
                    })
                });
            }
        }
        // builtin / unknown / 无映射 — 保持原样
        return node;
    }
    // 递归处理子组件（只对数组递归，字符串跳过）
    if (Array.isArray(node.components)) {
        node.components = node.components.map(transformVarPlaceholders);
    }
    return node;
}
