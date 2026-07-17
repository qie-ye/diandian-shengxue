/**
 * 点点升学 · 报告模板编辑器 - 主程序
 * 
 * 功能:
 * 1. GrapesJS编辑器初始化 + 自定义组件
 * 2. Monaco Editor集成（FreeMarker语法高亮）
 * 3. 变量拖拽面板
 * 4. 模板保存/加载/预览
 * 5. 数据源配置
 */

// ============ 全局状态 ============
const state = {
    editor: null,
    monacoEditor: null,
    currentTemplate: null,
    isModified: false,
    apiBase: '' // 同域部署
};

// ============ Toast通知 ============
function showToast(message, type = 'info') {
    const container = document.getElementById('toastContainer');
    const icons = { success: 'mdi-check-circle', error: 'mdi-alert-circle', warning: 'mdi-alert', info: 'mdi-information' };
    const toast = document.createElement('div');
    toast.className = `toast ${type}`;
    toast.innerHTML = `<i class="mdi ${icons[type]}"></i> ${message}`;
    container.appendChild(toast);
    setTimeout(() => {
        toast.style.opacity = '0';
        toast.style.transform = 'translateX(30px)';
        setTimeout(() => toast.remove(), 300);
    }, 3000);
}

// ============ Sidebar Tab切换 ============
document.querySelectorAll('.sidebar-tabs').forEach(tabGroup => {
    tabGroup.querySelectorAll('.tab').forEach(tab => {
        tab.addEventListener('click', () => {
            const parent = tab.closest('.sidebar');
            parent.querySelectorAll('.tab').forEach(t => t.classList.remove('active'));
            parent.querySelectorAll('.tab-content').forEach(c => c.classList.remove('active'));
            tab.classList.add('active');
            const tabId = `tab-${tab.dataset.tab}`;
            const content = document.getElementById(tabId);
            if (content) content.classList.add('active');
        });
    });
});

// ============ GrapesJS初始化 ============
function initEditor() {
    const editor = grapesjs.init({
        container: '#gjs-editor',
        height: '100%',
        width: 'auto',
        storageManager: false,
        assetManager: { assets: [], upload: false },
        canvas: {
            styles: [
                'https://cdn.jsdelivr.net/npm/@mdi/font@7.3.67/css/materialdesignicons.min.css'
            ]
        },
        deviceManager: {
            devices: [
                { name: 'A4纸张', width: '794px', height: '1123px' },
                { name: '手机', width: '375px' },
                { name: '平板', width: '768px' }
            ]
        },
        selectorManager: { componentFirst: true },
        styleManager: {
            sectors: [
                {
                    name: '排版',
                    open: true,
                    buildProps: ['font-family', 'font-size', 'font-weight', 'color', 'text-align', 'line-height', 'letter-spacing']
                },
                {
                    name: '背景',
                    open: false,
                    buildProps: ['background-color', 'background-image', 'background-size', 'background-repeat']
                },
                {
                    name: '边框',
                    open: false,
                    buildProps: ['border', 'border-radius', 'box-shadow']
                },
                {
                    name: '间距',
                    open: false,
                    buildProps: ['padding', 'margin']
                }
            ]
        },
        layerManager: { appendTo: '#layers-panel' },
        traitManager: { appendTo: '#traits-panel' },
        styleManager: { appendTo: '#styles-panel' },
        blockManager: {
            appendTo: '#blocks-panel',
            blocks: []
        },
        panels: { defaults: [] },
        plugins: ['gjs-blocks-basic'],
        pluginsOpts: {
            'gjs-blocks-basic': { flexGrid: true, stylePrefix: 'gjs-' }
        }
    });

    state.editor = editor;

    // 设置默认设备为A4
    editor.DeviceManager.select('A4纸张');

    // 注册自定义块
    registerCustomBlocks(editor);

    // 注册组件行为
    registerComponentBehaviors(editor);

    // 监听选中变化 → 更新数据源面板
    editor.on('component:selected', (component) => {
        updateDataSourcePanel(component);
    });

    // 监听修改 → 更新保存状态
    editor.on('change:changesCount', () => {
        state.isModified = true;
        updateSaveStatus('unsaved');
    });

    // 初始化Section和Variables面板
    initSectionsPanel();
    initVariablesPanel();

    console.log('[Editor] GrapesJS initialized');
}

// ============ 注册自定义块 ============
function registerCustomBlocks(editor) {
    const bm = editor.BlockManager;

    // 添加基础布局块
    BASIC_BLOCKS.forEach(block => {
        bm.add(block.id, {
            label: block.label,
            category: block.category,
            media: block.media,
            content: block.content,
            activate: true
        });
    });

    // 添加升学规划专用Section块
    SECTION_BLOCKS.forEach(block => {
        bm.add(block.id, {
            label: block.label,
            category: block.category,
            media: block.icon,
            content: block.content,
            activate: true
        });
    });
}

// ============ 组件行为注册 ============
function registerComponentBehaviors(editor) {
    // 为Section组件添加自定义属性
    editor.DomComponents.addType('dd-section', {
        isComponent: el => el.hasAttribute && el.hasAttribute('data-section-type'),
        model: {
            defaults: {
                traits: [
                    {
                        type: 'select',
                        name: 'section-type',
                        label: '章节类型',
                        options: [
                            { value: 'static_header', name: '页头' },
                            { value: 'static_footer', name: '页脚' },
                            { value: 'data_table', name: '数据表格' },
                            { value: 'ai_advice', name: 'AI升学建议' },
                            { value: 'ai_analysis', name: 'AI数据分析' },
                            { value: 'ai_policy', name: 'AI政策解读' }
                        ]
                    },
                    {
                        type: 'number',
                        name: 'min-level',
                        label: '最低可见等级',
                        min: 1, max: 4, step: 1,
                        value: 1
                    },
                    {
                        type: 'text',
                        name: 'data-source',
                        label: '数据源配置',
                        placeholder: '{"type":"BUILTIN","function":"xxx"}'
                    },
                    {
                        type: 'checkbox',
                        name: 'ai-generated',
                        label: 'AI生成内容'
                    },
                    {
                        type: 'number',
                        name: 'ai-weight',
                        label: 'AI权重(0-1)',
                        min: 0, max: 1, step: 0.05,
                        value: 0
                    }
                ]
            }
        }
    });
}

// ============ Section面板初始化 ============
function initSectionsPanel() {
    const list = document.getElementById('sectionList');
    const sections = [
        { code: 'static_header', name: '报告页头', type: 'static', desc: 'Logo + 标题 + 学生信息', icon: 'mdi-page-layout-header' },
        { code: 'static_footer', name: '报告页脚', type: 'static', desc: '免责声明 + 生成时间', icon: 'mdi-page-layout-footer' },
        { code: 'data_table', name: '数据表格', type: 'data', desc: '成绩/院校等数据展示', icon: 'mdi-table' },
        { code: 'ai_advice', name: 'AI升学建议', type: 'ai', desc: '基于数据的升学建议', icon: 'mdi-lightbulb' },
        { code: 'ai_analysis', name: 'AI数据分析', type: 'ai', desc: '成绩趋势分析', icon: 'mdi-chart-bar' },
        { code: 'ai_policy', name: 'AI政策解读', type: 'ai', desc: '当年政策变化分析', icon: 'mdi-book-open' }
    ];

    list.innerHTML = sections.map(s => `
        <div class="section-item ${s.type}" draggable="true" data-section="${s.code}">
            <div class="icon"><i class="mdi ${s.icon}"></i></div>
            <div class="info">
                <div class="name">${s.name}</div>
                <div class="desc">${s.desc}</div>
            </div>
            <span class="tag">${s.type.toUpperCase()}</span>
        </div>
    `).join('');

    // 拖拽事件
    list.querySelectorAll('.section-item').forEach(item => {
        item.addEventListener('dragstart', (e) => {
            e.dataTransfer.setData('section-type', item.dataset.section);
            item.style.opacity = '0.5';
        });
        item.addEventListener('dragend', () => {
            item.style.opacity = '1';
        });
    });
}

// ============ 变量面板初始化 ============
function initVariablesPanel() {
    const container = document.getElementById('varCategories');

    function renderVars(filter = '') {
        container.innerHTML = VARIABLE_CATEGORIES.map(cat => {
            const vars = cat.variables.filter(v =>
                v.name.toLowerCase().includes(filter.toLowerCase()) ||
                v.desc.toLowerCase().includes(filter.toLowerCase())
            );
            if (vars.length === 0) return '';

            return `
                <div class="var-category">
                    <div class="var-category-title">
                        <i class="mdi ${cat.icon}"></i> ${cat.name}
                    </div>
                    ${vars.map(v => `
                        <div class="var-item" draggable="true" data-var="${v.name}" data-type="${v.type}">
                            <span class="var-name">\${${v.name}}</span>
                            <span class="var-type">${v.type}</span>
                        </div>
                    `).join('')}
                </div>
            `;
        }).join('');

        // 注册拖拽事件
        container.querySelectorAll('.var-item').forEach(item => {
            item.addEventListener('dragstart', (e) => {
                const varName = item.dataset.var;
                const varType = item.dataset.type;
                const syntax = getVariableSyntax(varName, varType);
                e.dataTransfer.setData('text/plain', syntax);
                e.dataTransfer.setData('variable', varName);
                item.style.opacity = '0.5';
            });
            item.addEventListener('dragend', () => {
                item.style.opacity = '1';
            });
        });
    }

    // 搜索过滤
    document.getElementById('varSearch').addEventListener('input', (e) => {
        renderVars(e.target.value);
    });

    renderVars();
}

// ============ 数据源配置面板 ============
function updateDataSourcePanel(component) {
    const panel = document.getElementById('datasourceConfig');
    const sectionType = component?.getAttributes()?.['data-section-type'];

    if (!sectionType) {
        panel.innerHTML = `
            <div class="empty-state">
                <i class="mdi mdi-database-outline"></i>
                <p>选择一个 Section 组件来配置数据源</p>
            </div>`;
        return;
    }

    const block = SECTION_BLOCKS.find(b => b.typeCode === sectionType);
    const ds = block?.dataSource;

    panel.innerHTML = `
        <div class="ds-form">
            <div class="form-group">
                <label>章节类型</label>
                <input type="text" value="${sectionType}" readonly style="background:#f1f5f9;">
            </div>
            <div class="form-group">
                <label>数据源类型</label>
                <select id="dsType">
                    <option value="BUILTIN" ${ds?.type === 'BUILTIN' ? 'selected' : ''}>BUILTIN (内置函数)</option>
                    <option value="SQL_LOCAL" ${ds?.type === 'SQL_LOCAL' ? 'selected' : ''}>SQL_LOCAL (本地SQL)</option>
                    <option value="REMOTE" ${ds?.type === 'REMOTE' ? 'selected' : ''}>REMOTE (HTTP远程)</option>
                    <option value="AI" ${ds?.type === 'AI' ? 'selected' : ''}>AI (大模型生成)</option>
                </select>
                <div class="help-text">选择数据获取方式</div>
            </div>
            <div class="form-group">
                <label>配置JSON</label>
                <textarea id="dsConfig" rows="6">${JSON.stringify(ds || { type: 'BUILTIN' }, null, 2)}</textarea>
                <div class="help-text">数据源的具体配置参数</div>
            </div>
            <div class="form-group">
                <label>结果变量名</label>
                <input type="text" id="dsResultKey" value="${ds?.resultKey || 'data'}" placeholder="data">
                <div class="help-text">模板中引用该数据的变量名</div>
            </div>
            <button class="btn btn-primary btn-sm" onclick="applyDataSource()" style="width:100%;">
                <i class="mdi mdi-check"></i> 应用配置
            </button>
        </div>
    `;
}

function applyDataSource() {
    const type = document.getElementById('dsType')?.value;
    const config = document.getElementById('dsConfig')?.value;
    const resultKey = document.getElementById('dsResultKey')?.value;

    try {
        const parsed = JSON.parse(config);
        parsed.type = type;
        if (resultKey) parsed.resultKey = resultKey;

        const selected = state.editor.getSelected();
        if (selected) {
            selected.addAttributes({ 'data-source-config': JSON.stringify(parsed) });
        }

        showToast('数据源配置已应用', 'success');
        state.isModified = true;
        updateSaveStatus('unsaved');
    } catch (e) {
        showToast('配置JSON格式错误: ' + e.message, 'error');
    }
}

// ============ Monaco Editor ============
let monacoReady = false;

function initMonaco(callback) {
    require.config({ paths: { 'vs': 'https://cdn.jsdelivr.net/npm/monaco-editor@0.45.0/min/vs' } });

    require(['vs/editor/editor.main'], () => {
        // 注册FreeMarker语言
        monaco.languages.register({ id: 'freemarker' });
        monaco.languages.setLanguageConfiguration('freemarker', {
            brackets: [
                ['<#', '>'], ['</#', '>'], ['${', '}'], ['[', ']'], ['(', ')']
            ],
            autoClosingPairs: [
                { open: '<#', close: '>' },
                { open: '${', close: '}' },
                { open: '"', close: '"' },
                { open: "'", close: "'" }
            ]
        });

        monaco.languages.setMonarchTokensProvider('freemarker', {
            defaultToken: '',
            tokenPostfix: '.ftl',
            brackets: [
                { token: 'delimiter.tag', open: '<#', close: '>' },
                { token: 'delimiter.tag', open: '</#', close: '>' },
                { token: 'delimiter.interpolation', open: '${', close: '}' }
            ],
            keywords: [
                'if', 'else', 'elseif', 'list', 'as', 'break', 'continue',
                'switch', 'case', 'default', 'macro', 'nested', 'return',
                'include', 'import', 'assign', 'local', 'global',
                'attempt', 'recover', 'compress', 'noautoesc',
                'function', 'visit', 'recurse', 'fallback'
            ],
            builtins: [
                'now', 'date', 'time', 'datetime', 'string', 'number',
                'html', 'js_string', 'json_string', 'upper_case', 'lower_case',
                'capitalize', 'trim', 'contains', 'matches', 'replace',
                'split', 'join', 'size', 'length', 'index_of', 'last_index_of'
            ],
            operators: [
                'gt', 'gte', 'lt', 'lte', 'eq', 'ne', 'and', 'or', 'not', 'is'
            ],
            tokenizer: {
                root: [
                    [/<#[\s\w]+/, { token: 'keyword.tag', next: '@ftlTag' }],
                    [/<\/#[\s\w]+/, { token: 'keyword.tag', next: '@ftlTag' }],
                    [/\$\{/, { token: 'delimiter.interpolation', next: '@interpolation' }],
                    [/<!--/, 'comment', '@comment'],
                    [/<[\w-]+/, { token: 'delimiter.html', next: '@htmlTag' }],
                    [/<\/[\w-]+/, { token: 'delimiter.html' }],
                    { include: '@whitespace' }
                ],
                ftlTag: [
                    [/>/, 'delimiter.tag', '@pop'],
                    [/"[^"]*"/, 'string'],
                    [/'[^']*'/, 'string'],
                    [/\b(?:if|else|elseif|list|as|macro|assign|include|import|function|attempt|recover|compress|switch|case|break|continue|nested|return|local|global|noautoesc)\b/, 'keyword'],
                    [/\b(?:gt|gte|lt|lte|eq|ne|and|or|not|is)\b/, 'operator'],
                    [/\b(?:now|date|time|datetime|string|number|html|upper_case|lower_case|capitalize|trim|contains|matches|replace|split|join|size|length)\b/, 'predefined'],
                    [/\$\{[^}]+\}/, 'expression'],
                    [/\w+/, 'identifier']
                ],
                interpolation: [
                    [/\}/, 'delimiter.interpolation', '@pop'],
                    [/\b(?:string|number|html|date|time|datetime|capitalize|upper_case|lower_case|trim|contains)\b/, 'predefined'],
                    [/\b(?:gt|gte|lt|lte|eq|ne)\b/, 'operator'],
                    [/!/, 'operator'],
                    [/\?/, 'operator'],
                    [/\w+(?:\.\w+)*/, 'variable'],
                    { include: '@whitespace' }
                ],
                htmlTag: [
                    [/\s+/, ''],
                    [/\w+/, 'attribute.name'],
                    [/=/, 'delimiter'],
                    [/"[^"]*"/, 'string'],
                    [/'[^']*'/, 'string'],
                    [/>/, 'delimiter.html', '@pop'],
                    [/\$\{[^}]+\}/, 'expression']
                ],
                comment: [
                    [/-->/, 'comment', '@pop'],
                    [/[^-]+/, 'comment'],
                    [/./, 'comment']
                ],
                whitespace: [
                    [/\s+/, '']
                ]
            }
        });

        // 注册FreeMarker主题
        monaco.editor.defineTheme('freemarkerTheme', {
            base: 'vs',
            inherit: true,
            rules: [
                { token: 'keyword.tag', foreground: '7B1FA2', fontStyle: 'bold' },
                { token: 'keyword', foreground: '1565C0' },
                { token: 'delimiter.interpolation', foreground: 'E65100' },
                { token: 'delimiter.tag', foreground: '7B1FA2' },
                { token: 'expression', foreground: 'BF360C' },
                { token: 'variable', foreground: '00695C' },
                { token: 'predefined', foreground: '6A1B9A' },
                { token: 'operator', foreground: 'AD1457' },
                { token: 'string', foreground: '2E7D32' },
                { token: 'comment', foreground: '9E9E9E', fontStyle: 'italic' }
            ],
            colors: {
                'editor.lineHighlightBackground': '#FFF8E1',
                'editor.selectionBackground': '#FFE0B2'
            }
        });

        monacoReady = true;
        if (callback) callback();
    });
}

function openCodeEditor() {
    if (!monacoReady) {
        showToast('编辑器加载中，请稍候...', 'info');
        return;
    }

    const modal = document.getElementById('codeModal');
    modal.classList.add('active');

    // 获取当前HTML内容
    const html = state.editor.getHtml();
    const css = state.editor.getCss();
    const fullHtml = `<!DOCTYPE html>
<html>
<head>
<style>
${css}
</style>
</head>
<body>
${html}
</body>
</html>`;

    // 创建或更新Monaco Editor
    if (!state.monacoEditor) {
        state.monacoEditor = monaco.editor.create(document.getElementById('monacoEditor'), {
            value: fullHtml,
            language: 'freemarker',
            theme: 'freemarkerTheme',
            automaticLayout: true,
            minimap: { enabled: false },
            fontSize: 13,
            lineNumbers: 'on',
            roundedSelection: false,
            scrollBeyondLastLine: false,
            wordWrap: 'on',
            tabSize: 2,
            folding: true,
            renderWhitespace: 'selection'
        });

        // 光标位置更新
        state.monacoEditor.onDidChangeCursorPosition((e) => {
            document.getElementById('codeInfo').textContent = `行 ${e.position.lineNumber}, 列 ${e.position.column}`;
        });
    } else {
        state.monacoEditor.setValue(fullHtml);
    }
}

// ============ 保存状态更新 ============
function updateSaveStatus(status) {
    const el = document.getElementById('saveStatus');
    const labels = {
        unsaved: '<span class="dot unsaved"></span>未保存',
        saved: '<span class="dot saved"></span>已保存',
        error: '<span class="dot error"></span>保存失败'
    };
    el.innerHTML = labels[status] || labels.unsaved;
}

// ============ 模板操作 ============
async function saveTemplate() {
    const modal = document.getElementById('saveModal');

    if (!state.currentTemplate) {
        modal.classList.add('active');
        return;
    }

    // 直接保存已有模板
    await doSave(state.currentTemplate);
}

async function doSave(config) {
    const html = state.editor.getHtml();
    const css = state.editor.getCss();

    // 收集Section信息
    const sections = [];
    const components = state.editor.getWrapper().find('[data-section-type]');
    components.forEach((comp, idx) => {
        const attrs = comp.getAttributes();
        const typeCode = attrs['data-section-type'];
        const block = SECTION_BLOCKS.find(b => b.typeCode === typeCode);
        const dsConfig = attrs['data-source-config'];

        sections.push({
            sectionCode: typeCode + '_' + idx,
            sectionName: block?.label || typeCode,
            typeCode: typeCode,
            minLevel: parseInt(attrs['min-level'] || attrs['data-min-level'] || '1'),
            renderOrder: idx,
            aiGenerated: typeCode.startsWith('ai_') ? 1 : 0,
            aiWeight: block?.content?.attributes?.['data-ai-weight'] || 0,
            dataSource: dsConfig ? JSON.parse(dsConfig) : block?.dataSource,
            freemarker: block?.freemarker || ''
        });
    });

    // 构建数据源配置
    const dataSourceConfig = {
        sources: sections.filter(s => s.dataSource).map(s => ({
            id: s.sectionCode,
            type: s.dataSource.type,
            config: s.dataSource,
            resultKey: s.dataSource.resultKey
        })),
        executionOrder: sections.filter(s => s.dataSource).map(s => s.sectionCode)
    };

    const payload = {
        templateCode: config.templateCode,
        templateName: config.templateName,
        category: config.category,
        htmlContent: html,
        cssContent: css,
        dataSourceConfig: JSON.stringify(dataSourceConfig),
        status: 0 // 草稿
    };

    try {
        const resp = await fetch(`${state.apiBase}/api/admin/template/save`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        const result = await resp.json();

        if (result.code === 0) {
            state.currentTemplate = config;
            state.isModified = false;
            document.getElementById('currentTemplateName').textContent = config.templateName;
            updateSaveStatus('saved');
            showToast('模板保存成功', 'success');
            document.getElementById('saveModal').classList.remove('active');
        } else {
            showToast('保存失败: ' + result.message, 'error');
            updateSaveStatus('error');
        }
    } catch (e) {
        showToast('保存失败: ' + e.message, 'error');
        updateSaveStatus('error');
    }
}

async function loadTemplate() {
    // 简化实现：弹出prompt输入模板代码
    const code = prompt('请输入模板代码 (如: demo_test):');
    if (!code) return;

    try {
        const resp = await fetch(`${state.apiBase}/api/admin/template/list?templateCode=${code}`);
        const result = await resp.json();

        if (result.code === 0 && result.data?.content?.length > 0) {
            const tmpl = result.data.content[0];
            state.editor.setComponents(tmpl.htmlContent);
            state.currentTemplate = {
                templateCode: tmpl.templateCode,
                templateName: tmpl.templateName,
                category: tmpl.category
            };
            document.getElementById('currentTemplateName').textContent = tmpl.templateName;
            showToast('模板加载成功', 'success');
        } else {
            showToast('模板不存在', 'warning');
        }
    } catch (e) {
        showToast('加载失败: ' + e.message, 'error');
    }
}

function previewTemplate() {
    const html = state.editor.getHtml();
    const css = state.editor.getCss();

    const fullHtml = `<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<style>
body { font-family: 'SimSun', serif; padding: 20px; color: #1e293b; background: white; }
${css}
</style>
</head>
<body>
${html}
</body>
</html>`;

    const modal = document.getElementById('previewModal');
    modal.classList.add('active');

    const frame = document.getElementById('previewFrame');
    frame.srcdoc = fullHtml;
}

// ============ 发布 ============
async function publishTemplate() {
    if (!state.currentTemplate) {
        showToast('请先保存模板', 'warning');
        return;
    }

    const modal = document.getElementById('publishModal');
    modal.classList.add('active');
}

async function doPublish() {
    const version = document.getElementById('publishVersion').value;
    const versionGray = parseInt(document.getElementById('publishVersionGray').value);
    const agentGray = parseInt(document.getElementById('publishAgentGray').value);

    try {
        const resp = await fetch(`${state.apiBase}/api/admin/template/publish`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                templateId: state.currentTemplate.id,
                versionGrayPercent: versionGray,
                agentGrayPercent: agentGray,
                version: version
            })
        });
        const result = await resp.json();

        if (result.code === 0) {
            showToast('模板发布成功', 'success');
            document.getElementById('publishModal').classList.remove('active');
        } else {
            showToast('发布失败: ' + result.message, 'error');
        }
    } catch (e) {
        showToast('发布失败: ' + e.message, 'error');
    }
}

// ============ 事件绑定 ============
document.getElementById('btnEditCode').addEventListener('click', openCodeEditor);
document.getElementById('closeCodeModal').addEventListener('click', () => document.getElementById('codeModal').classList.remove('active'));
document.getElementById('btnCancelCode').addEventListener('click', () => document.getElementById('codeModal').classList.remove('active'));
document.getElementById('btnConfirmCode').addEventListener('click', () => {
    const value = state.monacoEditor.getValue();
    // 提取body内容
    const bodyMatch = value.match(/<body>([\s\S]*?)<\/body>/);
    if (bodyMatch) {
        state.editor.setComponents(bodyMatch[1].trim());
        state.isModified = true;
        updateSaveStatus('unsaved');
    }
    document.getElementById('codeModal').classList.remove('active');
    showToast('代码已应用', 'success');
});

document.getElementById('btnFormatCode').addEventListener('click', () => {
    state.monacoEditor.getAction('editor.action.formatDocument').run();
});

document.getElementById('btnSaveTemplate').addEventListener('click', saveTemplate);
document.getElementById('closeSaveModal').addEventListener('click', () => document.getElementById('saveModal').classList.remove('active'));
document.getElementById('btnCancelSave').addEventListener('click', () => document.getElementById('saveModal').classList.remove('active'));
document.getElementById('btnConfirmSave').addEventListener('click', () => {
    const config = {
        templateCode: document.getElementById('saveTemplateCode').value,
        templateName: document.getElementById('saveTemplateName').value,
        category: document.getElementById('saveTemplateCategory').value
    };
    if (!config.templateCode || !config.templateName) {
        showToast('请填写模板代码和名称', 'warning');
        return;
    }
    doSave(config);
});

document.getElementById('btnLoadTemplate').addEventListener('click', loadTemplate);

document.getElementById('btnPreview').addEventListener('click', previewTemplate);
document.getElementById('closePreviewModal').addEventListener('click', () => document.getElementById('previewModal').classList.remove('active'));

document.getElementById('btnPublish').addEventListener('click', publishTemplate);
document.getElementById('closePublishModal').addEventListener('click', () => document.getElementById('publishModal').classList.remove('active'));
document.getElementById('btnCancelPublish').addEventListener('click', () => document.getElementById('publishModal').classList.remove('active'));
document.getElementById('btnConfirmPublish').addEventListener('click', doPublish);

// 灰度滑块值显示
document.getElementById('publishVersionGray').addEventListener('input', (e) => {
    document.getElementById('versionGrayValue').textContent = e.target.value + '%';
});
document.getElementById('publishAgentGray').addEventListener('input', (e) => {
    document.getElementById('agentGrayValue').textContent = e.target.value + '%';
});

// ============ 快捷键 ============
document.addEventListener('keydown', (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key === 's') {
        e.preventDefault();
        saveTemplate();
    }
    if ((e.ctrlKey || e.metaKey) && e.key === 'p') {
        e.preventDefault();
        previewTemplate();
    }
    if (e.key === 'Escape') {
        document.querySelectorAll('.modal.active').forEach(m => m.classList.remove('active'));
    }
});

// ============ 初始化入口 ============
document.addEventListener('DOMContentLoaded', () => {
    initMonaco(() => {
        console.log('[Editor] Monaco Editor ready');
    });
    initEditor();

    // 加载默认模板内容
    setTimeout(() => {
        state.editor.setComponents(`
            <div style="max-width: 700px; margin: 0 auto; padding: 20px; background: white; min-height: 1000px;">
                <div style="text-align: center; padding: 30px 20px; border-bottom: 3px solid #c9a96e; margin-bottom: 20px;">
                    <div style="font-size: 14px; color: #c9a96e; font-weight: 600; margin-bottom: 10px;">&#x70B9;&#x70B9;&#x5347;&#x5B66;</div>
                    <h1 style="font-size: 24px; color: #1a1a2e; margin: 10px 0;">&#x5347;&#x5B66;&#x8BC4;&#x4F30;&#x62A5;&#x544A;</h1>
                    <div style="font-size: 13px; color: #64748b;">&#x5F20;&#x540C;&#x5B66; | &#x957F;&#x6C99;&#x4E00;&#x4E2D; | 2026&#x5E74;07&#x6708;10&#x65E5;</div>
                </div>
                <div style="text-align: center; color: #94a3b8; padding: 100px 0;">
                    <i class="mdi mdi-shape-plus" style="font-size: 48px; display: block; margin-bottom: 20px;"></i>
                    <p>&#x4ECE;&#x5DE6;&#x4FA7;&#x7EC4;&#x4EF6;&#x9762;&#x677F;&#x62D6;&#x62FD;&#x7EC4;&#x4EF6;&#x5230;&#x6B64;&#x5904;</p>
                </div>
            </div>
        `);
    }, 500);

    showToast('编辑器已就绪，按 Ctrl+S 保存，Ctrl+P 预览', 'success');
});
