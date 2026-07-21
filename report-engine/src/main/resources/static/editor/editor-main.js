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
            ],
            appendTo: '#styles-panel'
        },
        layerManager: { appendTo: '#layers-panel' },
        traitManager: { appendTo: '#traits-panel' },
        blockManager: {
            appendTo: '#blocks-panel',
            blocks: []
        },
        panels: { defaults: [] },
        plugins: ['gjs-blocks-basic'],
        pluginsOpts: {
            'gjs-blocks-basic': { flexGrid: true, stylePrefix: 'gjs-', blocks: [] }
        }
    });

    state.editor = editor;

    // 中文化 GrapesJS 内置 UI 标签
    editor.I18n.addMessages({
        zh: {
            styleManager: {
                properties: {
                    'font-family': '字体',
                    'font-size': '字号',
                    'font-weight': '字重',
                    'color': '文字颜色',
                    'text-align': '对齐方式',
                    'line-height': '行高',
                    'letter-spacing': '字间距',
                    'background-color': '背景色',
                    'background-image': '背景图',
                    'background-size': '背景尺寸',
                    'background-repeat': '背景重复',
                    'border': '边框',
                    'border-width': '边框宽度',
                    'border-style': '边框样式',
                    'border-color': '边框颜色',
                    'border-radius': '圆角',
                    'box-shadow': '阴影',
                    'padding': '内边距',
                    'padding-top': '上内边距',
                    'padding-right': '右内边距',
                    'padding-bottom': '下内边距',
                    'padding-left': '左内边距',
                    'margin': '外边距',
                    'margin-top': '上外边距',
                    'margin-right': '右外边距',
                    'margin-bottom': '下外边距',
                    'margin-left': '左外边距',
                    'width': '宽度',
                    'height': '高度',
                    'max-width': '最大宽度',
                    'min-height': '最小高度',
                    'display': '显示方式',
                    'position': '定位',
                    'top': '顶部',
                    'right': '右侧',
                    'bottom': '底部',
                    'left': '左侧',
                    'float': '浮动',
                    'clear': '清除浮动',
                    'overflow': '溢出',
                    'opacity': '透明度',
                    'z-index': '层级',
                    'cursor': '光标',
                    'transition': '过渡',
                    'transform': '变换',
                    'text-decoration': '文字装饰',
                    'text-transform': '文字转换',
                    'white-space': '空白处理',
                    'word-break': '断词',
                    'vertical-align': '垂直对齐'
                },
                sectors: {
                    general: '常规',
                    layout: '布局',
                    typography: '版式',
                    decorations: '装饰',
                    extra: '扩展',
                    flex: '盒子模型',
                    dimension: '尺寸'
                }
            },
            traitManager: {
                empty: '请先选择一个组件',
                label: '组件设置'
            },
            selectorManager: {
                label: '类名',
                emptyState: '- 状态 -'
            },
            panels: {
                buttons: {
                    titles: {
                        preview: '预览',
                        fullscreen: '全屏',
                        'sw-visibility': '查看组件',
                        'export-template': '查看代码',
                        'open-sm': '样式管理器',
                        'open-tm': '设置',
                        'open-layers': '图层管理器',
                        'open-blocks': '区块'
                    }
                }
            },
            deviceManager: {
                device: '设备',
                devices: {
                    desktop: '桌面',
                    tablet: '平板',
                    mobilePortrait: '手机'
                }
            },
            domComponents: {
                names: {
                    text: '文字',
                    image: '图片',
                    video: '视频',
                    link: '链接',
                    map: '地图',
                    table: '表格',
                    row: '行',
                    cell: '单元格'
                }
            }
        }
    });

    // 设置默认设备为A4
    editor.DeviceManager.select('A4纸张');

    // 注册自定义块
    registerCustomBlocks(editor);

    // 注册组件行为
    registerComponentBehaviors(editor);

    // 监听选中变化 → 更新数据源面板 + 变量筛选
    editor.on('component:selected', (component) => {
        updateDataSourcePanel(component);
        filterVariablesBySection(component);
    });

    // 取消选中时也刷新数据源面板（显示总览）
    editor.on('component:deselected', () => {
        updateDataSourcePanel();
    });

    // 拦截变量拖放 → 插入 dd-var-tag 组件（画布显示中文标签，导出还原 FreeMarker）
    // 使用 canvas:dragdata 在插入前替换内容，避免 canvas:drop 的重复/目标错误问题
    editor.on('canvas:dragdata', (dataTransfer, result) => {
        var varName = dataTransfer && dataTransfer.getData ? dataTransfer.getData('variable') : null;
        if (!varName) return;
        var varDef = null;
        VARIABLE_CATEGORIES.forEach(function(cat) {
            cat.variables.forEach(function(v) { if (v.name === varName) varDef = v; });
        });
        var varType = varDef ? varDef.type : 'String';
        var syntax = getVariableSyntax(varName, varType);
        var label = VAR_LABEL_MAP[varName] || varName;
        result.content = {
            tagName: 'span',
            type: 'dd-var-tag',
            classes: ['dd-var-tag'],
            content: label,
            attributes: {
                'data-dd-var': varName,
                'data-dd-type': varType,
                'title': label + ' · ' + varName
            }
        };
    });

    // 监听修改 → 更新保存状态
    editor.on('change:changesCount', () => {
        state.isModified = true;
        updateSaveStatus('unsaved');
    });

    // 初始化Variables面板
    initVariablesPanel();

    console.log('[Editor] GrapesJS initialized');

    // 初始化数据源面板（显示总览）
    updateDataSourcePanel();
}

// ============ 块hint映射表（label -> hint） ============
var BLOCK_HINTS = {};

// ============ 注册自定义块 ============
function registerCustomBlocks(editor) {
    const bm = editor.BlockManager;

    // GrapesJS 内置块的中文说明（gjs-blocks-basic 插件自带的英文块）
    BLOCK_HINTS['1 Column'] = '一列布局';
    BLOCK_HINTS['2 Columns'] = '两列并排';
    BLOCK_HINTS['3 Columns'] = '三列并排';
    BLOCK_HINTS['Text'] = '文本框';
    BLOCK_HINTS['Link'] = '超链接';
    BLOCK_HINTS['Image'] = '图片';
    BLOCK_HINTS['Video'] = '视频';
    BLOCK_HINTS['Map'] = '地图';

    // 添加基础布局块
    BASIC_BLOCKS.forEach(block => {
        BLOCK_HINTS[block.label] = block.hint || '';
        bm.add(block.id, {
            label: block.label,
            category: block.category,
            media: block.media,
            content: block.content,
            activate: true
        });
    });

    // 添加升学规划专用Section块（画布变量占位符化）
    SECTION_BLOCKS.forEach(block => {
        BLOCK_HINTS[block.label] = block.hint || '';
        const content = transformVarPlaceholders(JSON.parse(JSON.stringify(block.content)));
        bm.add(block.id, {
            label: block.label,
            category: block.category,
            media: block.icon,
            content: content,
            activate: true
        });
    });
}

// 注入单个面板中的所有块 hint
function injectAllHints(panel) {
    var blocks = panel.querySelectorAll('.gjs-block');
    for (var i = 0; i < blocks.length; i++) {
        if (blocks[i].querySelector('.gjs-block-hint')) continue;
        var labelEl = blocks[i].querySelector('.gjs-block-label');
        if (!labelEl) continue;
        var labelText = (labelEl.textContent || '').trim();
        var hint = BLOCK_HINTS[labelText];
        if (hint) {
            var hintEl = document.createElement('div');
            hintEl.className = 'gjs-block-hint';
            hintEl.textContent = hint;
            blocks[i].appendChild(hintEl);
        }
    }
}

// 渲染后将hint注入到块DOM中（MutationObserver 持久注入 + 首次即时注入）
function injectBlockHints() {
    var panel = document.getElementById('blocks-panel');
    if (!panel) { setTimeout(injectBlockHints, 300); return; }

    var observer = new MutationObserver(function() {
        injectAllHints(panel);
    });
    observer.observe(panel, { childList: true, subtree: true });

    // 首次注入已渲染的块
    injectAllHints(panel);
}
injectBlockHints._retries = 0;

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

    // 变量占位符组件：画布显示中文标签，导出时还原为FreeMarker语法
    editor.DomComponents.addType('dd-var-tag', {
        isComponent: function(el) {
            if (el.nodeType !== 1) return false;
            if (el.classList && el.classList.contains('dd-var-tag')) return true;
            if (el.hasAttribute && el.hasAttribute('data-dd-var')) return true;
            return false;
        },
        model: {
            defaults: { textable: 0, droppable: false, classes: ['dd-var-tag'] },
            toHTML: function() {
                var varName = this.getAttributes()['data-dd-var'];
                var varType = this.getAttributes()['data-dd-type'] || 'String';
                if (!varName) { return this._defaultToHTML(); }
                // 由 data-dd-var + data-dd-type 重新生成 FreeMarker（属性里不存 FreeMarker，避免后端渲染时被解析）
                var fm = getVariableSyntax(varName, varType);
                var tag = this.get('tagName') || 'span';
                var styleObj = this.get('style') || {};
                var styleParts = [];
                for (var k in styleObj) {
                    if (styleObj.hasOwnProperty(k)) {
                        styleParts.push(k.replace(/([A-Z])/g, '-$1').toLowerCase() + ':' + styleObj[k]);
                    }
                }
                var styleStr = styleParts.join(';');
                var classes = this.get('classes') || [];
                var classNames = [];
                if (Array.isArray(classes)) { classNames = classes; }
                else if (classes.models) { classNames = classes.models.map(function(m) { return (m.get('name') || '').replace(/^\./, ''); }); }
                var cls = classNames.filter(function(c) { return c && c !== 'dd-var-tag'; }).join(' ');
                return '<' + tag + ' class="dd-var-tag' + (cls ? ' ' + cls : '') + '"' +
                    ' data-dd-var="' + varName + '"' +
                    ' data-dd-type="' + varType + '"' +
                    (styleStr ? ' style="' + styleStr + '"' : '') + '>' + fm + '</' + tag + '>';
            },
            _defaultToHTML: function() {
                var comps = this.components();
                var inner = comps.map(function(c) { return c.toHTML(); }).join('');
                return '<' + (this.get('tagName') || 'span') + '>' + inner + '</' + (this.get('tagName') || 'span') + '>';
            }
        },
        view: {
            // 画布上始终显示中文标签（加载模板后 model 里是 FreeMarker，仅改 DOM 显示，不影响导出）
            onRender: function() {
                var model = this.model;
                var varName = model.getAttributes()['data-dd-var'];
                if (!varName) return;
                var label = (typeof VAR_LABEL_MAP !== 'undefined' && VAR_LABEL_MAP[varName]) || varName;
                if (label && this.el.textContent !== label) {
                    this.el.textContent = label;
                }
            }
        }
    });
}

// ============ 变量目录动态加载（阶段三） ============
async function loadVariableCatalog(templateId) {
    try {
        var resp = await fetch(state.apiBase + '/api/admin/template/' + (templateId || 0) + '/variable-catalog');
        var result = await resp.json();
        if (result.code === 0 && result.data && result.data.categories) {
            // 将后端 CatalogVariable 格式转换为前端 VARIABLE_CATEGORIES 格式
            VARIABLE_CATEGORIES = result.data.categories.map(function(cat) {
                return {
                    name: cat.name,
                    icon: cat.icon,
                    variables: cat.variables.map(function(v) {
                        return { name: v.code, type: v.type, desc: v.label, exampleValue: v.exampleValue };
                    })
                };
            });
            rebuildVarLabelMap();
            console.log('[Editor] Variable catalog loaded from API');
        } else {
            console.warn('[Editor] Variable catalog API returned unexpected format, using static data');
        }
    } catch (e) {
        console.warn('[Editor] Failed to load variable catalog from API, using static data:', e.message);
    }
}

// ============ 变量面板初始化 ============
// 记录各分类的折叠状态（跨搜索/筛选保持）
var collapsedVarCats = {};

// 渲染单个变量分类（带折叠按钮）
function renderVarCategory(cat, filtered) {
    if (filtered.length === 0) return '';
    var isCollapsed = collapsedVarCats[cat.name] ? ' collapsed' : '';
    var items = filtered.map(function(v) {
        return '<div class="var-item" draggable="true" data-var="' + v.name + '" data-type="' + v.type + '"' +
            ' title="' + v.desc + ' · ' + v.type + ' · 示例: ' + (v.exampleValue || '-') + '">' +
            '<span class="var-label">' + v.desc + '</span>' +
            '<span class="var-code">${' + v.name + '}</span>' +
            '<span class="var-type">' + v.type + '</span>' +
            '</div>';
    }).join('');
    return '<div class="var-category' + isCollapsed + '">' +
        '<div class="var-category-title" data-cat="' + cat.name + '">' +
            '<i class="mdi mdi-chevron-down var-cat-chevron"></i>' +
            '<i class="mdi ' + cat.icon + '"></i> ' + cat.name + ' (' + filtered.length + ')' +
        '</div>' +
        '<div class="var-category-items">' + items + '</div>' +
        '</div>';
}

// 绑定分类标题的折叠/展开点击事件
function attachVarCatToggle(container) {
    container.querySelectorAll('.var-category-title').forEach(function(title) {
        title.addEventListener('click', function() {
            var catName = title.dataset.cat;
            var category = title.parentElement;
            var nowCollapsed = !category.classList.contains('collapsed');
            category.classList.toggle('collapsed', nowCollapsed);
            collapsedVarCats[catName] = nowCollapsed;
        });
    });
}

function initVariablesPanel() {
    const container = document.getElementById('varCategories');

    function renderVars(filter = '') {
        container.innerHTML = VARIABLE_CATEGORIES.map(function(cat) {
            var filtered = cat.variables.filter(function(v) {
                var f = filter.toLowerCase();
                return v.name.toLowerCase().indexOf(f) >= 0 || v.desc.indexOf(f) >= 0;
            });
            return renderVarCategory(cat, filtered);
        }).join('');

        attachVarCatToggle(container);

        // 注册拖拽事件
        container.querySelectorAll('.var-item').forEach(function(item) {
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

    // 暴露给外部调用（修复闭包作用域问题）
    initVariablesPanel._renderVars = renderVars;

    // 搜索过滤
    document.getElementById('varSearch').addEventListener('input', function(e) {
        if (currentSectionVars) {
            filterVariablesBySection(state.editor.getSelected());
        } else {
            renderVars(e.target.value);
        }
    });

    renderVars();
}

var currentSectionVars = null;

function extractVarsFromBlock(block) {
    if (!block || !block.freemarker) return [];
    var pattern = /\$\{([a-zA-Z_][\w.]*)/g;
    var vars = new Set();
    var m;
    while ((m = pattern.exec(block.freemarker)) !== null) {
        var name = m[1].split('!')[0].split('?')[0].trim();
        if (!/^(\.now|item)\b/.test(name)) vars.add(name);
    }
    return Array.from(vars);
}

function filterVariablesBySection(component) {
    var filterEl = document.getElementById('varChapterFilter');
    var nameEl = document.getElementById('currentSectionName');
    if (!filterEl || !nameEl) return;

    var sectionType = component && component.getAttributes ? component.getAttributes()['data-section-type'] : null;
    if (!sectionType) {
        filterEl.style.display = 'none';
        currentSectionVars = null;
        initVariablesPanel.renderAllVars();
        return;
    }

    var block = SECTION_BLOCKS.find(function(b) { return b.typeCode === sectionType; });
    if (!block) {
        filterEl.style.display = 'none';
        currentSectionVars = null;
        initVariablesPanel.renderAllVars();
        return;
    }

    var vars = extractVarsFromBlock(block);
    currentSectionVars = vars;
    filterEl.style.display = 'block';
    nameEl.textContent = block.label || sectionType;

    var container = document.getElementById('varCategories');
    var filter = document.getElementById('varSearch').value;
    container.innerHTML = VARIABLE_CATEGORIES.map(function(cat) {
        var filtered = cat.variables.filter(function(v) {
            return vars.indexOf(v.name) >= 0;
        });
        if (filter.length) {
            filtered = filtered.filter(function(v) {
                var f = filter.toLowerCase();
                return v.name.toLowerCase().indexOf(f) >= 0 || v.desc.indexOf(f) >= 0;
            });
        }
        return renderVarCategory(cat, filtered);
    }).join('');

    attachVarCatToggle(container);

    if (!container.innerHTML.trim()) {
        container.innerHTML = '<div style="padding:20px;text-align:center;color:#94a3b8;">此章节未使用已知变量</div>';
    }
}

// Expose for search reset
initVariablesPanel.renderAllVars = function() {
    currentSectionVars = null;
    document.getElementById('varChapterFilter').style.display = 'none';
    if (initVariablesPanel._renderVars) {
        initVariablesPanel._renderVars(document.getElementById('varSearch').value);
    }
};

// ============ 数据源配置面板 ============
function updateDataSourcePanel(component) {
    const panel = document.getElementById('datasourceConfig');
    const sectionType = component?.getAttributes()?.['data-section-type'];

    if (!sectionType) {
        var typeLabels = { BUILTIN: '内置函数', SQL_LOCAL: '本地SQL', REMOTE: 'HTTP远程', AI: 'AI大模型' };
        var typeColors = { BUILTIN: '#2563eb', SQL_LOCAL: '#16a34a', REMOTE: '#7c3aed', AI: '#d97706' };
        var cards = SECTION_BLOCKS.map(function(b) {
            var ds = b.dataSource;
            var typeLabel = ds ? (typeLabels[ds.type] || ds.type) : '无数据源';
            var typeColor = ds ? (typeColors[ds.type] || '#94a3b8') : '#94a3b8';
            var detail = ds
                ? (ds.model || ds.function || ds.dataView || '')
                : '静态内容';
            var resultKey = ds ? ds.resultKey || '' : '';
            return '<div class="ds-card" data-section="' + b.typeCode + '" title="点击配置 ' + b.label + '">' +
                '<div class="ds-card-icon">' + (b.icon || '') + '</div>' +
                '<div class="ds-card-body">' +
                    '<div class="ds-card-name">' + b.label + '</div>' +
                    '<div class="ds-card-detail">' + detail + '</div>' +
                '</div>' +
                '<div class="ds-card-meta">' +
                    '<span class="ds-card-type" style="color:' + typeColor + '">' + typeLabel + '</span>' +
                    (resultKey ? '<span class="ds-card-key">' + resultKey + '</span>' : '') +
                '</div>' +
            '</div>';
        }).join('');
        panel.innerHTML = '<div class="ds-overview">' +
            '<div class="ds-overview-title">数据源总览</div>' +
            '<div class="ds-overview-list">' + cards + '</div>' +
            '<div class="ds-overview-tip">点击卡片编辑对应章节的数据源</div>' +
        '</div>';

        // 点击卡片 → 选中画布上对应组件 → 切换到编辑模式
        panel.querySelectorAll('.ds-card').forEach(function(card) {
            card.addEventListener('click', function() {
                var typeCode = card.dataset.section;
                var comps = state.editor.getWrapper().find('[data-section-type="' + typeCode + '"]');
                if (comps.length > 0) {
                    state.editor.select(comps[0]);
                } else {
                    showToast('请先将「' + (card.querySelector('.ds-card-name')?.textContent || typeCode) + '」拖入画布', 'warning');
                }
            });
        });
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

        // 注册变量自动补全
        monaco.languages.registerCompletionItemProvider('freemarker', {
            triggerCharacters: ['$'],
            provideCompletionItems: function(model, position) {
                var textUntilPos = model.getValueInRange({
                    startLineNumber: position.lineNumber, startColumn: 1,
                    endLineNumber: position.lineNumber, endColumn: position.column
                });
                var suggestions = [];
                var allVars = [];
                VARIABLE_CATEGORIES.forEach(function(cat) {
                    cat.variables.forEach(function(v) { allVars.push(v); });
                });
                allVars.forEach(function(v) {
                    if (v.type === 'List' && !v.name.includes('[]')) {
                        suggestions.push({
                            label: v.desc + '  <#list>',
                            kind: monaco.languages.CompletionItemKind.Snippet,
                            detail: v.type + ' · ' + v.name,
                            documentation: { value: '**' + v.desc + '**\n\n`' + v.type + '` · 示例: ' + (v.exampleValue || '-') + '\n\n插入 `<#list>` 循环模板' },
                            insertText: '<#list ' + v.name + ' as item>\n  ${1}\n</#list>',
                            insertTextRules: monaco.languages.CompletionItemInsertTextRule.InsertAsSnippet
                        });
                    } else {
                        suggestions.push({
                            label: v.desc + '    ${' + v.name + '}',
                            kind: monaco.languages.CompletionItemKind.Variable,
                            detail: v.type,
                            documentation: { value: '**' + v.desc + '**\n\n类型: `' + v.type + '`\n\n示例: ' + (v.exampleValue || '-') },
                            insertText: '${' + v.name + '}'
                        });
                    }
                });
                return { suggestions: suggestions };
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
                category: tmpl.category,
                id: tmpl.id
            };
            document.getElementById('currentTemplateName').textContent = tmpl.templateName;
            showToast('模板加载成功', 'success');
            loadVariableCatalog(tmpl.id).then(function() {
                if (initVariablesPanel.renderAllVars) initVariablesPanel.renderAllVars();
            });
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
    // Monaco 失败时降级（只影响源码编辑弹窗），不阻塞编辑器主体
    try {
        initMonaco(() => {
            console.log('[Editor] Monaco Editor ready');
        });
    } catch (e) {
        console.warn('[Editor] Monaco 加载失败，源码编辑功能不可用:', e.message);
    }
    initEditor();
    injectBlockHints();
    loadVariableCatalog().then(() => {
        if (initVariablesPanel.renderAllVars) {
            initVariablesPanel.renderAllVars();
        }
    });

    // 加载默认模板内容
    setTimeout(() => {
        state.editor.setComponents(`
            <div style="max-width:700px;margin:0 auto;padding:40px 20px;background:white;min-height:1000px;">
                <div style="text-align:center;padding:80px 0;">
                    <div style="font-size:48px;margin-bottom:20px;color:#c9a96e;">&#x1F4CB;</div>
                    <h2 style="font-size:20px;color:#1a1a2e;margin-bottom:12px;">&#x4ECE;&#x8FD9;&#x91CC;&#x5F00;&#x59CB;&#x521B;&#x5EFA;&#x62A5;&#x544A;&#x6A21;&#x677F;</h2>
                    <div style="font-size:13px;color:#64748b;line-height:2;margin-bottom:24px;">
                        &#x2460; &#x4ECE;&#x5DE6;&#x4FA7;&#x62D6;&#x5165;&#x5185;&#x5BB9;&#x5757;&#xFF08;&#x62A5;&#x544A;&#x9875;&#x5934;&#x3001;&#x5B66;&#x751F;&#x4FE1;&#x606F;&#x5361;&#x3001;&#x6210;&#x7EE9;&#x8868;&#x683C;&#x2026;&#xFF09;<br/>
                        &#x2461; &#x62D6;&#x62FD;&#x8C03;&#x6574;&#x987A;&#x5E8F;&#xFF0C;&#x70B9;&#x51FB;&#x53EF;&#x7F16;&#x8F91;<br/>
                        &#x2462; &#x5728;&#x53F3;&#x4FA7;&#x300C;&#x6570;&#x636E;&#x6E90;&#x300D;&#x914D;&#x7F6E;&#x6570;&#x636E;&#x6765;&#x6E90;<br/>
                        &#x2463; &#x4FDD;&#x5B58;&#x5E76;&#x53D1;&#x5E03;
                    </div>
                    <div style="display:flex;gap:12px;justify-content:center;flex-wrap:wrap;">
                        <div style="background:var(--accent,#c9a96e);color:white;padding:10px 24px;border-radius:8px;font-size:14px;font-weight:500;">&#x2190; &#x4ECE;&#x5DE6;&#x4FA7;&#x62D6;&#x5165;&#x7B2C;&#x4E00;&#x4E2A;&#x5757;</div>
                        <div style="background:#f1f5f9;color:#64748b;padding:10px 24px;border-radius:8px;font-size:13px;">&#x70B9;&#x53F3;&#x4E0A;&#x89D2; ? &#x67E5;&#x770B;&#x4F7F;&#x7528;&#x5E2E;&#x52A9;</div>
                    </div>
                </div>
            </div>
        `);
    }, 500);

    showToast('编辑器已就绪，按 Ctrl+S 保存，Ctrl+P 预览', 'success');
});

// ============ 帮助面板 ============
(function() {
    var panel = document.getElementById('helpPanel');
    var btnHelp = document.getElementById('btnHelp');
    var btnClose = document.getElementById('helpClose');
    if (!panel || !btnHelp || !btnClose) return;

    btnHelp.addEventListener('click', function() {
        panel.classList.toggle('open');
        if (panel.classList.contains('open')) populateHelpBlocks();
    });
    btnClose.addEventListener('click', function() { panel.classList.remove('open'); });

    // 帮助面板内 tab 切换
    panel.querySelectorAll('.help-tab').forEach(function(tab) {
        tab.addEventListener('click', function() {
            panel.querySelectorAll('.help-tab').forEach(function(t) { t.classList.remove('active'); });
            panel.querySelectorAll('.help-section').forEach(function(s) { s.classList.remove('active'); });
            tab.classList.add('active');
            var sec = document.getElementById('hsec-' + tab.dataset.htab);
            if (sec) sec.classList.add('active');
        });
    });

    // 填充组件说明列表
    function populateHelpBlocks() {
        var list = document.getElementById('helpBlocksList');
        if (!list || list.children.length > 0) return;
        var allBlocks = (typeof SECTION_BLOCKS !== 'undefined' ? SECTION_BLOCKS : []).concat(
            typeof BASIC_BLOCKS !== 'undefined' ? BASIC_BLOCKS : []
        );
        list.innerHTML = allBlocks.map(function(b) {
            return '<div class="help-block-item">' +
                '<div class="hb-name">' + b.label + '</div>' +
                (b.hint ? '<div class="hb-hint">' + b.hint + '</div>' : '') +
            '</div>';
        }).join('');
    }
})();
