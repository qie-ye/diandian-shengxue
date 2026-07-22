/**
 * 模板变量定义库
 * 
 * 运营拖拽变量到模板中，自动插入正确的FreeMarker语法
 * 按数据源分组，便于查找
 */

var VARIABLE_CATEGORIES = [
    {
        name: '学生信息',
        icon: 'mdi-account-school',
        variables: [
            { name: 'student.name', type: 'String', desc: '学生姓名', exampleValue: '张三' },
            { name: 'student.schoolName', type: 'String', desc: '学校名称', exampleValue: '长沙市第一中学' },
            { name: 'student.province', type: 'String', desc: '省份', exampleValue: '广东' },
            { name: 'student.grade', type: 'Number', desc: '年级', exampleValue: '高三' },
            { name: 'student.subjectCombination', type: 'String', desc: '选科组合', exampleValue: '物理+化学+生物' },
            { name: 'student.totalScore', type: 'Number', desc: '总分', exampleValue: '675' },
            { name: 'student.rank', type: 'Number', desc: '位次排名', exampleValue: '8500' },
            { name: 'student.phone', type: 'String', desc: '手机号', exampleValue: '13800138000' },
            { name: 'student.idCard', type: 'String', desc: '身份证号', exampleValue: '430***********0012' },
            { name: 'student.gender', type: 'String', desc: '性别', exampleValue: '男' },
            { name: 'student.wenli', type: 'String', desc: '文/理科', exampleValue: '物理类' },
            { name: 'student.graduationYear', type: 'Number', desc: '毕业年份', exampleValue: '2026' }
        ]
    },
    {
        name: '成绩数据',
        icon: 'mdi-chart-line',
        variables: [
            { name: 'scores', type: 'List', desc: '成绩列表', exampleValue: '[{...}]' },
            { name: 'scores[].examType', type: 'String', desc: '考试类型', exampleValue: '一模' },
            { name: 'scores[].examDate', type: 'String', desc: '考试日期', exampleValue: '2026-03-15' },
            { name: 'scores[].totalScore', type: 'Number', desc: '总分', exampleValue: '650' },
            { name: 'scores[].schoolRank', type: 'Number', desc: '校排名', exampleValue: '120' },
            { name: 'scores[].provinceRank', type: 'Number', desc: '省排名', exampleValue: '9200' },
            { name: 'scores[].yuwen', type: 'Number', desc: '语文', exampleValue: '120' },
            { name: 'scores[].shuxue', type: 'Number', desc: '数学', exampleValue: '135' },
            { name: 'scores[].yingyu', type: 'Number', desc: '英语', exampleValue: '130' },
            { name: 'scores[].wuli', type: 'Number', desc: '物理', exampleValue: '88' },
            { name: 'scores[].huaxue', type: 'Number', desc: '化学', exampleValue: '85' },
            { name: 'scores[].shengwu', type: 'Number', desc: '生物', exampleValue: '90' },
            { name: 'scores[].lishi', type: 'Number', desc: '历史', exampleValue: '75' },
            { name: 'scores[].dili', type: 'Number', desc: '地理', exampleValue: '80' },
            { name: 'scores[].zhengzhi', type: 'Number', desc: '政治', exampleValue: '82' }
        ]
    },
    {
        name: '志愿信息',
        icon: 'mdi-format-list-checkbox',
        variables: [
            { name: 'aspirationList', type: 'List', desc: '志愿列表', exampleValue: '[{...}]' },
            { name: 'aspirationList[].universityName', type: 'String', desc: '院校名称', exampleValue: '中山大学' },
            { name: 'aspirationList[].majorName', type: 'String', desc: '专业名称', exampleValue: '计算机科学与技术' },
            { name: 'aspirationList[].batch', type: 'String', desc: '批次', exampleValue: '本科批' },
            { name: 'aspirationList[].priority', type: 'Number', desc: '优先级', exampleValue: '1' },
            { name: 'aspirationList[].isAdjustable', type: 'Boolean', desc: '是否服从调剂', exampleValue: '是' }
        ]
    },
    {
        name: '推荐结果',
        icon: 'mdi-star-box',
        variables: [
            { name: 'recommendList', type: 'List', desc: '推荐院校列表', exampleValue: '[{...}]' },
            { name: 'recommendList[].uniName', type: 'String', desc: '院校名称', exampleValue: '华中科技大学' },
            { name: 'recommendList[].probability', type: 'String', desc: '匹配度/概率', exampleValue: '85%' },
            { name: 'recommendList[].tier', type: 'String', desc: '档位(冲/稳/保)', exampleValue: '稳' },
            { name: 'recommendList[].admissionScore', type: 'Number', desc: '录取分数', exampleValue: '665' },
            { name: 'recommendList[].planNum', type: 'Number', desc: '计划招生数', exampleValue: '120' },
            { name: 'recommendList[].lastYearScore', type: 'Number', desc: '去年录取分', exampleValue: '660' },
            { name: 'recommendList[].province', type: 'String', desc: '院校所在省份', exampleValue: '湖北' }
        ]
    },
    {
        name: '报告元数据',
        icon: 'mdi-file-document',
        variables: [
            { name: 'reportTitle', type: 'String', desc: '报告标题', exampleValue: '升学评估报告' },
            { name: 'reportType', type: 'String', desc: '报告类型', exampleValue: '志愿填报' },
            { name: 'generateDate', type: 'String', desc: '生成日期', exampleValue: '2026-07-20' },
            { name: 'reportLevel', type: 'String', desc: '报告级别', exampleValue: '标准版' },
            { name: 'userLevel', type: 'Number', desc: '用户付费等级', exampleValue: '2' }
        ]
    },
    {
        name: 'AI生成内容',
        icon: 'mdi-robot',
        variables: [
            { name: 'aiAdvice.summary', type: 'String', desc: 'AI建议摘要', exampleValue: '根据您的成绩...' },
            { name: 'aiAdvice.recommendations', type: 'List', desc: 'AI建议列表', exampleValue: '[{...}]' },
            { name: 'aiAdvice.riskWarnings', type: 'List', desc: '风险提示', exampleValue: '["注意批次截止时间"]' },
            { name: 'aiAnalysis.trendAnalysis', type: 'String', desc: '趋势分析', exampleValue: '成绩呈上升趋势...' },
            { name: 'aiAnalysis.strengthSubjects', type: 'List', desc: '优势学科', exampleValue: '["数学","物理"]' },
            { name: 'aiAnalysis.weakSubjects', type: 'List', desc: '薄弱学科', exampleValue: '["英语","语文"]' },
            { name: 'aiAnalysis.predictedScore', type: 'Object', desc: '预测分数', exampleValue: '{total:680}' },
            { name: 'aiPolicy.summary', type: 'String', desc: '政策摘要', exampleValue: '2026年本省实行...' },
            { name: 'aiPolicy.policyChanges', type: 'List', desc: '政策变化列表', exampleValue: '[{...}]' }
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
    const match = text.match(/^\$\{([^}!?]+)/);
    if (!match) return { type: 'unknown' };
    const inner = match[1].trim();
    // FreeMarker内置函数：以 . 开头
    if (/^\.\w/.test(inner)) return { type: 'builtin' };
    // 提取 ? 或 ! 之前的变量名
    const varName = inner.split('?')[0].split('!')[0].trim();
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
        const result = classifyVariable(node[textProp]);
        if (result.type === 'variable') {
            const label = VAR_LABEL_MAP[result.varName];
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
