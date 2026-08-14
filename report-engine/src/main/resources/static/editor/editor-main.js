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
    apiBase: '', // 同域部署
    fmProtectMap: null, // 当前模板的 FreeMarker 保护映射（保存时还原）
    token: localStorage.getItem('admin_token') || null,
    username: localStorage.getItem('admin_username') || null
};

// ============ Auth Helper ============

/**
 * 带鉴权的 fetch 封装
 * 自动附加 Authorization 头，401 时跳转登录页
 */
async function authFetch(url, options) {
    options = options || {};
    options.headers = options.headers || {};
    if (state.token) {
        options.headers['Authorization'] = 'Bearer ' + state.token;
    }
    options.headers['Content-Type'] = options.headers['Content-Type'] || 'application/json';

    const resp = await fetch(url, options);

    if (resp.status === 401) {
        // Token 过期或无效，清除登录状态并跳转
        logout();
        return null;
    }
    return resp;
}

/**
 * 退出登录
 */
function logout() {
    localStorage.removeItem('admin_token');
    localStorage.removeItem('admin_username');
    localStorage.removeItem('admin_displayName');
    state.token = null;
    state.username = null;
    window.location.href = 'login.html';
}

/**
 * 检查登录状态，未登录则跳转
 */
function checkAuth() {
    if (!state.token) {
        window.location.href = 'login.html';
        return;
    }
    // 更新 UI
    var displayName = localStorage.getItem('admin_displayName') || state.username || 'Admin';
    var userEl = document.getElementById('currentUser');
    if (userEl) userEl.textContent = displayName;
}

// 页面加载时检查登录
checkAuth();

// ============ 权限校验（V39 RBAC，操作级） ============
// 当前用户角色（登录后从 my-permissions 拉取）
var currentRole = 'viewer';

/**
 * 校验当前用户角色是否达到所需角色（super_admin > admin > viewer）。
 * 权限不足时禁用保存/发布等操作按钮。
 */
function hasRoleLevel(requiredRole) {
    var levels = { viewer: 1, admin: 2, super_admin: 3 };
    var cur = levels[currentRole] || 1;
    var req = levels[requiredRole] || 2;
    return cur >= req;
}

/**
 * 加载当前用户角色（调 my-permissions），并按权限禁用编辑操作。
 * 模板编辑（save/publish/offline）需 admin 及以上。
 */
async function loadRoleAndGuard() {
    try {
        var resp = await authFetch('/api/admin/system/my-permissions');
        if (resp) {
            var json = await resp.json();
            if (json && json.data && json.data.role) {
                currentRole = json.data.role;
            }
        }
    } catch (e) {
        // 静默降级 viewer
    }
    // 模板编辑权限不足（viewer）：禁用保存/发布/取消发布
    if (!hasRoleLevel('admin')) {
        ['btnSaveTemplate', 'btnPublish', 'btnUnpublish'].forEach(function (id) {
            var btn = document.getElementById(id);
            if (btn) {
                btn.disabled = true;
                btn.style.opacity = '0.4';
                btn.style.cursor = 'not-allowed';
                btn.title = '权限不足（需要管理员角色）';
            }
        });
        console.warn('[Editor] 当前角色 ' + currentRole + '，模板编辑只读');
    }
}

// 页面加载时拉取角色并做权限防护
loadRoleAndGuard();

// E1 完整报告样式（从 V19 迁移提取），保存模板时注入 htmlContent，保证发版后报告带完整样式
var E1_TEMPLATE_CSS = `
  @page { size: A4; margin: 14mm 12mm; @bottom-center { content: counter(page); font-size:10px; color:#9ca3af; } }
  * { margin:0; padding:0; }
  body { font-family:"PingFang SC","Microsoft YaHei","SimSun",sans-serif; color:#333; font-size:13px; line-height:1.8; }
  .page { width:794px; margin:0 auto; background:#ffffff; padding:28px 26px 40px 26px; }

  .report-header { background:#1f3d7a; border-radius:10px; padding:20px 24px; position:relative; }
  .report-header .rh-title { color:#ffffff; font-size:20px; font-weight:bold; letter-spacing:2px; }
  .report-header .rh-sub { color:#b9c8e8; font-size:11px; margin-top:6px; letter-spacing:1px; }
  .rh-badge { position:absolute; right:20px; top:20px; padding:3px 14px; border-radius:14px; font-size:12px; font-weight:bold; }
  .badge-ok { background:#22c55e; color:#fff; }
  .badge-risk { background:#f59e0b; color:#fff; }
  .badge-pending { background:#64748b; color:#fff; }

  .sec { margin-top:26px; page-break-inside:auto; }
  .card, .zny-card, .score-card, .chart-box { page-break-inside:avoid; }
  .sec-title-table { width:100%; border-collapse:collapse; }
  .sec-icon { width:26px; height:26px; border-radius:6px; color:#fff; font-size:13px; font-weight:bold; text-align:center; line-height:26px; }
  .sec-name { font-size:15px; font-weight:bold; color:#1f2937; padding-left:8px; }
  .sec-badge { display:inline-block; font-size:11px; color:#3b82f6; border:1px solid #93c5fd; border-radius:10px; padding:1px 10px; background:#eff6ff; line-height:18px; }

  .card { border:1px solid #e5e9f0; border-radius:10px; padding:14px 16px; margin-top:10px; background:#fff; }
  .text-justify { text-align:justify; }
  .hl-blue { color:#2563eb; font-weight:bold; }

  .check-item { margin-top:10px; }
  .check-table { width:100%; border-collapse:collapse; }
  .check-icon { width:22px; height:22px; border-radius:11px; color:#fff; text-align:center; line-height:22px; font-size:12px; font-weight:bold; }
  .ci-ok { background:#22c55e; } .ci-warn { background:#f59e0b; } .ci-risk { background:#ef4444; }
  .check-head { font-size:13px; font-weight:bold; color:#1f2937; padding-left:8px; }
  .check-body { margin:6px 0 0 30px; padding:8px 12px; background:#f8fafc; border:1px solid #eef1f6; border-radius:8px; color:#555; font-size:12px; }

  .major-head-table { width:100%; border-collapse:collapse; }
  .major-top { display:inline-block; background:#2563eb; color:#fff; border-radius:4px; font-size:12px; font-weight:bold; padding:2px 8px; white-space:nowrap; }
  .major-name { font-size:14px; font-weight:bold; color:#111827; padding-left:10px; }
  .major-cat { font-size:11px; color:#6b7280; padding-left:8px; }
  .major-freq { font-size:11px; color:#2563eb; text-align:right; }
  .sub-title-table { width:100%; border-collapse:collapse; margin-top:12px; }
  .sub-icon { width:20px; height:20px; border-radius:10px; color:#fff; text-align:center; line-height:20px; font-size:11px; }
  .sub-title { font-size:13px; font-weight:bold; color:#1f2937; padding-left:6px; }
  .quote-box { margin:8px 0 0 26px; padding:8px 12px; background:#f8fafc; border-left:3px solid #2563eb; border-radius:0 8px 8px 0; color:#555; font-size:12px; }

  .chart-box { border:1px solid #eef1f6; border-radius:10px; padding:12px; margin-top:10px; background:#fff; }
  .chart-legend { text-align:center; font-size:11px; color:#555; margin-bottom:6px; }
  .legend-dot { display:inline-block; width:16px; height:3px; border-radius:2px; vertical-align:middle; margin:0 4px 2px 12px; }

  .mdata-head-table { width:100%; border-collapse:collapse; }
  .mdata-dot { width:10px; height:10px; border-radius:5px; }
  .mdata-name { font-size:13px; font-weight:bold; padding-left:8px; color:#1f2937; }
  .mdata-tag { font-size:11px; color:#16a34a; border:1px solid #bbf7d0; background:#f0fdf4; border-radius:8px; padding:1px 8px; text-align:right; white-space:nowrap; }
  .data-3col { width:100%; border-collapse:collapse; margin-top:8px; }
  .data-3col td { width:33%; text-align:center; padding:4px 0; }
  .data-label { font-size:11px; color:#9ca3af; }
  .data-value { font-size:13px; font-weight:bold; color:#1f2937; }
  .note-box { margin-top:10px; background:#eff6ff; border-radius:8px; padding:8px 12px; font-size:11px; color:#3b6fd4; line-height:1.7; }

  .bar-row { margin-top:10px; }
  .bar-label-table { width:100%; border-collapse:collapse; }
  .bar-label { font-size:12px; color:#374151; }
  .bar-pct { font-size:12px; color:#6b7280; text-align:right; }
  .bar-track { background:#f1f3f7; border-radius:6px; height:12px; margin-top:4px; }
  .bar-fill { height:12px; border-radius:6px; }

  .job-grid { width:100%; border-collapse:separate; border-spacing:8px 8px; margin:2px -8px 0 -8px; }
  .job-cell { width:50%; vertical-align:top; }
  .job-card { border:1px solid #e5e9f0; border-radius:10px; padding:12px 14px; background:#fff; height:100%; }
  .job-name { font-size:13px; font-weight:bold; color:#1f2937; }
  .job-badge { font-size:10px; color:#2563eb; background:#eff6ff; border-radius:4px; padding:1px 6px; margin-left:6px; white-space:nowrap; }
  .job-salary { font-size:13px; font-weight:bold; color:#dc2626; margin-top:6px; }
  .job-req { font-size:11px; color:#6b7280; margin-left:8px; }
  .job-desc { font-size:11px; color:#555; margin-top:4px; line-height:1.6; }
  .tag { display:inline-block; font-size:10px; color:#4b5563; background:#f3f4f6; border-radius:4px; padding:0 6px; margin:6px 4px 0 0; line-height:16px; }

  .zny-card { border:1px solid #e5e9f0; border-radius:10px; margin-top:12px; background:#fff; }
  .zny-head { padding:12px 14px 8px 14px; }
  .zny-head-table { width:100%; border-collapse:collapse; }
  .zny-level { border-radius:6px; color:#fff; font-size:12px; font-weight:bold; padding:3px 10px; white-space:nowrap; }
  .zny-school { font-size:15px; font-weight:bold; color:#1f2937; padding-left:10px; }
  .zny-prob { font-size:12px; font-weight:bold; text-align:right; white-space:nowrap; }
  .zny-major { margin:0 14px; background:#f8fafc; border-radius:8px; padding:6px 12px; font-size:12px; color:#374151; }
  .rank-table { width:100%; border-collapse:collapse; margin-top:6px; }
  .rank-table td { text-align:center; border:1px solid #eef1f6; padding:5px 2px; background:#fff; }
  .rank-label { font-size:10px; color:#9ca3af; }
  .rank-value { font-size:12px; font-weight:bold; color:#1f2937; }
  .rank-cur .rank-value { color:#2563eb; }
  .zny-analysis { margin:8px 14px 12px 14px; font-size:11px; color:#6b7280; line-height:1.7; }
  .zny-body { padding:10px 14px 12px 14px; border-top:1px dashed #eef1f6; }

  .score-card { background:#1f3d7a; border-radius:12px; padding:20px 18px; margin-top:10px; color:#fff; text-align:center; }
  .score-title { font-size:14px; letter-spacing:1px; color:#dbe4f5; }
  .score-grade { font-size:26px; font-weight:bold; color:#ffd34d; margin-top:4px; }
  .score-3col { width:100%; border-collapse:separate; border-spacing:8px 0; margin-top:14px; }
  .score-3col td { width:33%; background:#2a4d92; border-radius:8px; padding:10px 6px; text-align:center; vertical-align:middle; }
  .score-num { font-size:15px; font-weight:bold; color:#ffffff; }
  .score-cap { font-size:10px; color:#b9c8e8; margin-top:2px; }
  .concl-num { width:20px; height:20px; border-radius:10px; background:#2563eb; color:#fff; font-size:11px; text-align:center; line-height:20px; font-weight:bold; }
  .tip-icon { width:20px; height:20px; border-radius:4px; background:#2563eb; color:#fff; font-size:11px; text-align:center; line-height:20px; }
  .footer-note { margin-top:30px; text-align:center; color:#9ca3af; font-size:10px; border-top:1px solid #eef1f6; padding-top:12px; }

  .fallback-card { background:#fff; border:1px solid #e5e9f0; border-radius:10px; padding:20px; margin-top:12px; page-break-inside:avoid; }
  .fallback-text { font-size:13px; color:#94a3b8; text-align:center; padding:12px 0; }
  .fallback-table { width:100%; border-collapse:collapse; margin-top:12px; }
  .fallback-table th { background:#f1f5f9; padding:8px 12px; text-align:left; font-size:12px; color:#475569; font-weight:bold; border-bottom:1px solid #e2e8f0; }
  .fallback-table td { padding:8px 12px; font-size:12px; border-bottom:1px solid #e2e8f0; color:#333; }
`;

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
                { name: 'A4纸张', width: '794px', height: '6000px' },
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

    // 画布滚轮穿透：GrapesJS 注入 iframe body overflow:hidden，
    // 鼠标滚轮在画布上无法触发外层滚动。把 iframe 的滚轮事件转发到 frames 容器。
    enableCanvasWheelScroll();
}

// ============ 画布滚轮穿透 ============
function enableCanvasWheelScroll() {
    setTimeout(() => {
        let iframe = null;
        try {
            iframe = state.editor.Canvas.getFrameEl();
        } catch (e) { /* Canvas API 不可用 */ }
        if (!iframe) iframe = document.querySelector('#gjs-editor iframe');
        const frames = document.querySelector('.gjs-cv-canvas__frames');
        if (!iframe || !frames) { setTimeout(enableCanvasWheelScroll, 800); return; }
        try {
            iframe.contentWindow.addEventListener('wheel', (e) => {
                // Ctrl/⌘+滚轮保留给 GrapesJS 画布缩放
                if (e.ctrlKey || e.metaKey) return;
                e.preventDefault();
                frames.scrollTop += e.deltaY;
            }, { passive: false });
            console.log('[Editor] 画布滚轮穿透已启用');
        } catch (err) {
            console.warn('[Editor] 画布滚轮穿透绑定失败:', err.message);
        }
    }, 600);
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
                            { value: 'ai_policy', name: 'AI政策解读' },
                            // E1 志愿AI诊断系列
                            { value: 'e1_header', name: 'E1·报告头' },
                            { value: 'e1_footer', name: 'E1·报告脚注' },
                            { value: 'e1_rationality_text', name: 'E1·合理性解读(卡1)' },
                            { value: 'e1_rationality_check', name: 'E1·6项检查(卡2)' },
                            { value: 'e1_score_rank', name: 'E1·位次解读(卡3)' },
                            { value: 'e1_batch_info', name: 'E1·批次解读(卡4)' },
                            { value: 'e1_major_insight', name: 'E1·专业解读(卡5)' },
                            { value: 'e1_salary_chart', name: 'E1·薪酬趋势(卡6)' },
                            { value: 'e1_employment_chart', name: 'E1·就业趋势(卡7)' },
                            { value: 'e1_industry_bar', name: 'E1·行业分布(卡8)' },
                            { value: 'e1_job_grid', name: 'E1·适合职位(卡9)' },
                            { value: 'e1_recommendation', name: 'E1·冲稳保(卡10)' },
                            { value: 'e1_conclusion', name: 'E1·总结建议(卡11)' }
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
        var resp = await authFetch(state.apiBase + '/api/admin/template/' + (templateId || 0) + '/variable-catalog');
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
                    '<div class="ds-card-detail" title="' + detail + '">' + detail + '</div>' +
                '</div>' +
                '<div class="ds-card-meta">' +
                    '<span class="ds-card-type" style="color:' + typeColor + '">' + typeLabel + '</span>' +
                    (resultKey ? '<span class="ds-card-key" title="' + resultKey + '">' + resultKey + '</span>' : '') +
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
    require.config({ paths: { 'vs': './vendor/monaco/vs' } });

    require(['vs/editor/editor.main'], () => {
        // 使用 Monaco 内置 FreeMarker 语言包（方括号+${}，官方维护，两种语法都支持）
        var FTL = 'freemarker2.tag-bracket.interpolation-dollar';

        // 注册FreeMarker主题（复用自定义主题规则）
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
        monaco.languages.registerCompletionItemProvider(FTL, {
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
                            label: v.desc + '  [#list]',
                            kind: monaco.languages.CompletionItemKind.Snippet,
                            detail: v.type + ' · ' + v.name,
                            documentation: { value: '**' + v.desc + '**\n\n`' + v.type + '` · 示例: ' + (v.exampleValue || '-') + '\n\n插入 `[#list]` 循环模板' },
                            insertText: '[#list ' + v.name + ' as item]\n  ${1}\n[/#list]',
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

    // 获取当前HTML内容（还原 FreeMarker 指令，Monaco 显示原始模板源码）
    const html = restoreFreeMarker(state.editor.getHtml(), state.fmProtectMap);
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
            language: FTL,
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

// ============ FreeMarker 指令保护（防 GrapeJS 破坏） ============
// GrapeJS 会把 <#if>/<#list>/<#assign> 等 FreeMarker 指令当 HTML 标签解析，
// 导致 </#xxx> 闭合标签丢失、属性内联指令被重写，保存后模板损坏。
// 方案：加载进画布前把指令替换为唯一 token（纯文本，GrapeJS 不解析），
//       保存导出后按 token 映射还原为原始指令。
var FM_PREFIX = '%%FMDIR';

// 返回 { html: 保护后的html, map: token->原始指令 数组 }
function protectFreeMarker(html) {
    var map = [];
    var idx = 0;
    var out = html;
    // 1) FreeMarker 注释 <#-- ... --> 整体保护（含多行）
    out = out.replace(/<#--[\s\S]*?-->/g, function(m) {
        var token = FM_PREFIX + idx + '%%';
        idx++; map.push(m); return token;
    });
    // 2) 宏调用/指令开标签: <#xxx ...> 或 <@xxx .../>（含属性值里的 >）
    out = out.replace(/<[#@]([a-zA-Z][\w]*)(?:"[^"]*"|'[^']*'|[^>])*>/g, function(m) {
        var token = FM_PREFIX + idx + '%%';
        idx++; map.push(m); return token;
    });
    // 3) 闭标签: </#xxx> 或 </@xxx>
    out = out.replace(/<\/([#@])([a-zA-Z][\w]*)>/g, function(m) {
        var token = FM_PREFIX + idx + '%%';
        idx++; map.push(m); return token;
    });
    return { html: out, map: map };
}

// 还原：把保护 html 中的 token 替换回原始 FreeMarker 指令
// GrapeJS/DOM 解析时 token 可能被小写化(%%fmdir0%%)、序列化为 token="" 或 token="..."
// 因此用大小写不敏感 + 兼容属性形式匹配
function restoreFreeMarker(protectedHtml, map) {
    var out = protectedHtml || '';
    if (map) {
        map.forEach(function(orig, i) {
            var re = new RegExp('%%fmdir' + i + '%%(?:=""|="[^"]*")?', 'gi');
            out = out.replace(re, orig);
        });
    }
    return out;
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

// ============ 发布状态UI ============
// 根据当前模板状态控制"取消发布"按钮显隐：非草稿(已发布2/灰度1/下线3)可取消发布
function updatePublishUI() {
    const btn = document.getElementById('btnUnpublish');
    if (!btn) return;
    const s = state.currentTemplate ? state.currentTemplate.status : 0;
    btn.style.display = (s === 2 || s === 1 || s === 3) ? '' : 'none';
}

async function unpublishTemplate() {
    if (!state.currentTemplate || !state.currentTemplate.id) {
        showToast('请先打开模板', 'warning');
        return;
    }
    if (!confirm('确认取消发布当前模板？取消后模板回到草稿状态，可继续编辑或删除。')) return;
    try {
        const resp = await authFetch(`${state.apiBase}/api/admin/template/${state.currentTemplate.id}/unpublish`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' }
        });
        if (!resp) return;
        const result = await resp.json();
        if (result.code === 0) {
            if (state.currentTemplate) state.currentTemplate.status = 0;
            updatePublishUI();
            showToast('模板已取消发布，回到草稿', 'success');
            if (typeof loadTemplate === 'function') loadTemplate();
        } else {
            showToast('取消发布失败: ' + (result.message || '未知错误'), 'error');
        }
    } catch (e) {
        showToast('取消发布失败: ' + e.message, 'error');
    }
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

/**
 * 移动卡片顺序后，按画布上的实际渲染顺序重新编号 E1 卡片的标题。
 * 只处理带编号的卡片块（跳过 e1_header / e1_footer），
 * 把 .sec-name 开头的数字（如 "5. 专业解读"）改为按顺序递增的序号。
 */
function renumberE1Cards() {
    if (!state.editor) return;
    const comps = state.editor.getWrapper().find('[data-section-type]');
    let num = 0;
    comps.forEach(comp => {
        const typeCode = comp.getAttributes()['data-section-type'];
        if (!typeCode || !typeCode.startsWith('e1_')) return;
        if (typeCode === 'e1_header' || typeCode === 'e1_footer') return;
        num++;
        comp.find('.sec-name').forEach(el => {
            const children = el.components();
            if (!children || !children.length) return;
            const first = children.at(0);
            if (!first) return;
            const txt = first.get('content');
            if (typeof txt === 'string' && /^\s*\d+\.\s*/.test(txt)) {
                first.set('content', txt.replace(/^\s*\d+\.\s*/, num + '. '));
            }
        });
    });
}

async function doSave(config) {
    renumberE1Cards(); // 移动卡片后按画布顺序重新编号，再取 HTML
    const rawHtml = state.editor.getHtml();
    // 还原 FreeMarker 指令（加载时被 token 保护，保存导出后还原）
    const html = restoreFreeMarker(rawHtml, state.fmProtectMap);
    const css = state.editor.getCss();
    // 渲染管线只用 htmlContent，忽略 css_content。
    // 因此把 CSS 内联进 htmlContent，使保存的模板自包含样式，发版后报告不丢样式。
    // html 形如 <body>...</body>，直接拼接成完整文档。
    // 注入完整 E1 报告样式（保证发版后报告是 E1 完整视觉），再叠加画布上的组件样式
    const fullHtml = `<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><style>${E1_TEMPLATE_CSS}
${css}</style></head>${html}</html>`;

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
            aiGenerated: (typeCode.startsWith('ai_') || typeCode.startsWith('e1_')) ? 1 : 0,
            aiWeight: block?.content?.attributes?.['data-ai-weight'] || 0,
            dataSource: dsConfig ? JSON.parse(dsConfig) : block?.dataSource,
            freemarker: block?.freemarker || ''
        });
    });

    // 构建数据源配置 — 后端期望 JSON 数组 (List<Map>)
    const dataSourceConfig = sections
        .filter(s => s.dataSource)
        .map(s => s.dataSource);

    const payload = {
        // 更新已有模板时携带 id，后端才能走"更新"而非"新建同名"判断
        id: config.id,
        templateCode: config.templateCode,
        templateName: config.templateName,
        category: config.category,
        htmlContent: fullHtml,
        cssContent: css,
        dataSourceConfig: JSON.stringify(dataSourceConfig),
        status: config.id ? undefined : 0 // 已有模板不覆盖状态，新建模板才置草稿
    };

    try {
        const resp = await authFetch(`${state.apiBase}/api/admin/template/save`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        if (!resp) return;
        const result = await resp.json();

        if (result.code === 0) {
            // 保存成功时记录返回的模板 id，发布时需要用到
            state.currentTemplate = Object.assign({}, config, result.data ? { id: result.data.id } : {});
            state.isModified = false;
            document.getElementById('currentTemplateName').textContent = config.templateName;
            updateSaveStatus('saved');
            updatePublishUI();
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

// ============ 打开模板对话框 ============
async function loadTemplate() {
    const modal = document.getElementById('openModal');
    const list = document.getElementById('openTemplateList');
    const search = document.getElementById('openSearch');
    modal.classList.add('active');
    search.value = '';
    list.innerHTML = '<div style="text-align:center;color:var(--text-light);padding:20px;">加载中...</div>';

    // 拉取模板列表（只取最近 50 条）
    let templates = [];
    try {
        const resp = await authFetch(`${state.apiBase}/api/admin/template/list?size=50`);
        if (!resp) return;
        const result = await resp.json();
        if (result.code === 0 && result.data?.content) {
            templates = result.data.content;
        }
    } catch (e) {
        list.innerHTML = '<div class="open-empty">加载失败: ' + e.message + '</div>';
        return;
    }

    function renderList(items) {
        if (items.length === 0) {
            list.innerHTML = '<div class="open-empty">没有模板，请先保存一个模板</div>';
            return;
        }
        var catMap = { EVALUATION: '升学评估', VOLUNTEER: '志愿填报', DIAGNOSIS: '学情诊断', SUBJECT: '选科规划', MULTI: '综合报告' };
        list.innerHTML = items.map(function(t) {
            var catName = catMap[t.category] || t.category || '';
            var statusCls = t.status === 2 ? 'published' : (t.status === 1 ? 'gray' : (t.status === 3 ? 'offline' : 'draft'));
            var statusText = t.status === 2 ? '已发布' : (t.status === 1 ? '灰度' : (t.status === 3 ? '已下线' : '草稿'));
            var unpublishBtn = (t.status === 2 || t.status === 1 || t.status === 3)
                ? '<button class="open-item-unpublish" data-id="' + t.id + '" data-code="' + t.templateCode + '" title="取消发布">' +
                    '<i class="mdi mdi-undo-variant"></i></button>' : '';
            return '<div class="open-item" data-id="' + t.id + '">' +
                '<div class="open-item-icon"><i class="mdi mdi-file-document"></i></div>' +
                '<div class="open-item-body">' +
                    '<div class="open-item-name">' + t.templateName + '</div>' +
                    '<div class="open-item-meta">' +
                        '<span class="open-item-code">' + t.templateCode + '</span>' +
                        (catName ? '<span class="open-item-category">' + catName + '</span>' : '') +
                        '<span class="open-item-status ' + statusCls + '">' + statusText + '</span>' +
                    '</div>' +
                '</div>' +
                unpublishBtn +
                '<button class="open-item-delete" data-id="' + t.id + '" data-code="' + t.templateCode + '" title="删除模板">' +
                    '<i class="mdi mdi-trash-can-outline"></i>' +
                '</button>' +
                '</div>';
        }).join('');

        // 点击列表项 → 加载模板
        list.querySelectorAll('.open-item').forEach(function(item) {
            item.addEventListener('click', function(e) {
                // 点击删除/取消发布按钮时不触发打开
                if (e.target.closest('.open-item-delete') || e.target.closest('.open-item-unpublish')) return;
                openTemplate(item.dataset.id);
            });
        });
        // 点击取消发布按钮
        list.querySelectorAll('.open-item-unpublish').forEach(function(btn) {
            btn.addEventListener('click', function(e) {
                e.stopPropagation();
                unpublishFromList(btn.dataset.id, btn.dataset.code);
            });
        });
        // 点击删除按钮 → 删除模板
        list.querySelectorAll('.open-item-delete').forEach(function(btn) {
            btn.addEventListener('click', function(e) {
                e.stopPropagation();
                deleteTemplate(btn.dataset.id, btn.dataset.code);
            });
        });
    }

    // 从列表取消发布模板
    async function unpublishFromList(id, code) {
        if (!confirm('确认取消发布模板「' + code + '」？取消后回到草稿状态，可继续编辑或删除。')) return;
        try {
            const resp = await authFetch(`${state.apiBase}/api/admin/template/${id}/unpublish`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' }
            });
            if (!resp) return;
            const result = await resp.json();
            if (result.code === 0) {
                showToast('模板已取消发布: ' + code, 'success');
                // 若取消发布的是当前打开模板，同步状态
                if (state.currentTemplate && String(state.currentTemplate.id) === String(id)) {
                    state.currentTemplate.status = 0;
                    updatePublishUI();
                }
                loadTemplate();
            } else {
                showToast('取消发布失败: ' + (result.message || '未知错误'), 'error');
            }
        } catch (e) {
            showToast('取消发布失败: ' + e.message, 'error');
        }
    }

    // 删除模板
    async function deleteTemplate(id, code) {
        // 使用中的模板（当前打开在画布上）不能删除，需先切换到其他模板
        if (state.currentTemplate && String(state.currentTemplate.id) === String(id)) {
            showToast('「' + code + '」正在使用中，请先打开其他模板后再删除', 'warning');
            return;
        }
        if (!confirm('确认删除模板「' + code + '」？删除后不可恢复。')) return;
        try {
            const resp = await authFetch(`${state.apiBase}/api/admin/template/${id}`, {
                method: 'DELETE',
                headers: { 'Content-Type': 'application/json' }
            });
            if (!resp) return;
            const result = await resp.json();
            if (result.code === 0) {
                showToast('模板已删除: ' + code, 'success');
                // 刷新列表
                loadTemplate();
            } else {
                showToast('删除失败: ' + result.message, 'error');
            }
        } catch (e) {
            showToast('删除失败: ' + e.message, 'error');
        }
    }

    renderList(templates);

    // 搜索过滤（客户端过滤，50 条以内）
    search.addEventListener('input', function() {
        var q = search.value.toLowerCase();
        var filtered = templates.filter(function(t) {
            return t.templateName.toLowerCase().indexOf(q) >= 0 || t.templateCode.toLowerCase().indexOf(q) >= 0;
        });
        renderList(filtered);
    });
}

async function openTemplate(id) {
    // 脏检查确认
    if (state.isModified) {
        if (!confirm('画布有未保存修改。加载模板将丢弃当前修改，是否继续？')) return;
    }
    try {
        const resp = await authFetch(`${state.apiBase}/api/admin/template/${id}`);
        if (!resp) return;
        const result = await resp.json();
        if (result.code === 0 && result.data) {
            const tmpl = result.data;
            // 保护 FreeMarker 指令，避免 GrapeJS 解析破坏 <#if>/<#list> 等
            const protectedHtml = protectFreeMarker(tmpl.htmlContent);
            state.fmProtectMap = protectedHtml.map;
            state.editor.setComponents(protectedHtml.html);
            state.currentTemplate = { templateCode: tmpl.templateCode, templateName: tmpl.templateName, category: tmpl.category, id: tmpl.id, status: tmpl.status };
            document.getElementById('currentTemplateName').textContent = tmpl.templateName;
            state.isModified = false;
            updateSaveStatus('saved');
            updatePublishUI();
            document.getElementById('openModal').classList.remove('active');
            showToast('模板加载成功', 'success');
            loadVariableCatalog(tmpl.id).then(function() {
                if (initVariablesPanel.renderAllVars) initVariablesPanel.renderAllVars();
            });
        } else {
            showToast('模板加载失败: ' + (result.message || '未知错误'), 'error');
        }
    } catch (e) {
        showToast('加载失败: ' + e.message, 'error');
    }
}

async function previewTemplate() {
    renumberE1Cards(); // 预览前同样按画布顺序重新编号
    const html = restoreFreeMarker(state.editor.getHtml(), state.fmProtectMap);
    const css = state.editor.getCss();
    // 与保存一致：注入完整 E1 报告样式，否则预览无样式
    const fullHtml = `<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><style>${E1_TEMPLATE_CSS}
${css}</style></head>${html}</html>`;

    // 调后端无状态预览（无需先保存），用 mock 数据渲染 FreeMarker
    try {
        const resp = await authFetch(`${state.apiBase}/api/admin/template/preview`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ htmlContent: fullHtml })
        });
        if (!resp) return;
        const result = await resp.json();
        const rendered = (result.code === 0 && result.data) ? result.data : fullHtml;

        const modal = document.getElementById('previewModal');
        modal.classList.add('active');
        const frame = document.getElementById('previewFrame');
        // rendered 已是完整 HTML 文档（含 head/style），直接作为 iframe 内容
        frame.srcdoc = rendered;
    } catch (e) {
        showToast('预览渲染失败: ' + e.message, 'error');
    }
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
        const resp = await authFetch(`${state.apiBase}/api/admin/template/publish`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                templateId: state.currentTemplate.id,
                versionGrayPercent: versionGray,
                agentGrayPercent: agentGray,
                version: version
            })
        });
        if (!resp) return;
        const result = await resp.json();

        if (result.code === 0) {
            showToast('模板发布成功', 'success');
            document.getElementById('publishModal').classList.remove('active');
            // 刷新当前模板状态与模板列表，正确显示"已发布"标识
            if (state.currentTemplate) {
                state.currentTemplate.status = versionGray >= 100 ? 2 : 1;
            }
            updatePublishUI();
            if (typeof loadTemplate === 'function') loadTemplate();
        } else {
            showToast('发布失败: ' + result.message, 'error');
        }
    } catch (e) {
        showToast('发布失败: ' + e.message, 'error');
    }
}

// ============ 运营配置（生成时间仪式感） ============

let configData = null;
let configTemplates = [];   // 运营配置下拉框的模板列表 {code, name, category}

/** 模块（category）中文名 */
const CONFIG_MODULE_LABELS = {
    'VOLUNTEER': '志愿分析',
    'EVALUATION': '升学评估',
    'SUBJECT': '选科',
    'MULTI': '多元升学',
    'DIAGNOSIS': '学情诊断'
};
function configModuleLabel(cat) { return CONFIG_MODULE_LABELS[cat] || (cat || '其他'); }

/** 切换运营配置页面（仿看板切换模式） */
function toggleConfigView() {
    const cv = document.getElementById('configView');
    const ev = document.querySelector('.editor-wrapper');
    const dv = document.getElementById('dashboardView');
    const tb = document.getElementById('btnConfig');
    const editorBtns = document.querySelectorAll('.editor-only-btn');
    if (cv.style.display === 'none' || cv.style.display === '') {
        if (dv) dv.style.display = 'none';
        cv.style.display = 'block';
        ev.style.display = 'none';
        tb.innerHTML = '<i class="mdi mdi-pencil"></i> 返回编辑器';
        editorBtns.forEach(b => b.style.display = 'none');
        loadConfigPage();
    } else {
        cv.style.display = 'none';
        ev.style.display = '';
        tb.innerHTML = '<i class="mdi mdi-cog-outline"></i> 运营配置';
        editorBtns.forEach(b => b.style.display = '');
    }
}

/** 加载配置 + 模板列表并渲染 */
async function loadConfigPage() {
    try {
        // 预加载模板列表（供多级下拉框选择）
        const listResp = await authFetch(state.apiBase + '/api/admin/template/list?size=50');
        const listBody = await listResp.json();
        configTemplates = (listBody.code === 0 && listBody.data && listBody.data.content)
            ? listBody.data.content.map(t => ({ code: t.templateCode, name: t.templateName, category: t.category }))
            : [];

        const resp = await authFetch(state.apiBase + '/api/admin/config/generation-time');
        const body = await resp.json();
        if (body.code !== 0) { showToast('加载配置失败: ' + body.message, 'error'); return; }
        configData = body.data || {};
        renderConfigForm(configData);
    } catch (e) {
        showToast('加载配置失败: ' + e.message, 'error');
    }
}

function renderConfigForm(cfg) {
    document.getElementById('cfgEnabled').checked = !!cfg.enabled;
    document.getElementById('cfgDefaultMinutes').value = cfg.defaultMinutes != null ? cfg.defaultMinutes : 5;
    document.getElementById('cfgSourceMode').value = cfg.sourceMode || 'MANUAL';

    const container = document.getElementById('configGroups');
    container.innerHTML = '';

    // 按模块分组收集已配置的行
    const rowsByModule = {};
    const templates = cfg.templates || {};
    for (const code of Object.keys(templates)) {
        const byLevel = templates[code] || {};
        const label = moduleLabelOfCode(code);
        for (const level of Object.keys(byLevel)) {
            const ov = byLevel[level];
            if (ov && ov.overrideMinutes != null) {
                if (!rowsByModule[label]) rowsByModule[label] = [];
                rowsByModule[label].push({ code, level, minutes: ov.overrideMinutes });
            }
        }
    }

    // 按固定模块顺序渲染分组（可收起）
    const order = ['志愿分析', '升学评估', '选科', '多元升学', '学情诊断', '其他'];
    const modules = Object.keys(rowsByModule).sort((a, b) => {
        const ia = order.indexOf(a); const ib = order.indexOf(b);
        return (ia < 0 ? 99 : ia) - (ib < 0 ? 99 : ib);
    });
    if (modules.length === 0) {
        container.innerHTML = '<div style="text-align:center;padding:16px;color:var(--text-light);font-size:13px;">暂无单独配置，全部走兜底默认分钟</div>';
    }
    for (const mod of modules) {
        const group = ensureConfigGroup(mod);
        const tbody = group.querySelector('tbody');
        for (const r of rowsByModule[mod]) {
            tbody.appendChild(buildConfigRow(r.code, r.level, r.minutes));
        }
    }
}

/** 根据 templateCode 查模块标签（模板列表里查不到则归"其他"） */
function moduleLabelOfCode(code) {
    const t = configTemplates.find(x => x.code === code);
    return configModuleLabel(t ? t.category : null);
}

/** 确保某模块分组容器存在（不存在则创建并挂到 configGroups） */
function ensureConfigGroup(label) {
    const container = document.getElementById('configGroups');
    let group = Array.from(container.querySelectorAll('.cfg-module'))
        .find(g => g.dataset.module === label);
    if (!group) {
        group = document.createElement('div');
        group.className = 'cfg-module';
        group.dataset.module = label;
        group.innerHTML = `
            <div class="cfg-module-head">${label} <span class="cfg-module-arrow">▾</span></div>
            <div class="cfg-module-body">
                <table>
                    <thead>
                        <tr>
                            <th>模板</th>
                            <th style="width:110px;">等级 level</th>
                            <th style="width:160px;">overrideMinutes (1~1440)</th>
                            <th style="width:70px;"></th>
                        </tr>
                    </thead>
                    <tbody></tbody>
                </table>
            </div>
        `;
        group.querySelector('.cfg-module-head').addEventListener('click', () => group.classList.toggle('collapsed'));
        container.appendChild(group);
    }
    return group;
}

/** 新增一行调参入口（未配置的放入"未配置"分组） */
function addConfigRow(code, level, minutes) {
    const label = code ? moduleLabelOfCode(code) : '未配置';
    const group = ensureConfigGroup(label);
    // "未配置" 分组置顶
    if (label === '未配置') {
        document.getElementById('configGroups').prepend(group);
    }
    group.querySelector('tbody').appendChild(buildConfigRow(code, level, minutes));
}

/** 构建一行（模板多级可收起下拉 + level + 分钟 + 删除） */
function buildConfigRow(code, level, minutes) {
    const tr = document.createElement('tr');

    // 按模块分组构建可收起下拉
    const groups = {};
    for (const t of configTemplates) {
        const label = configModuleLabel(t.category);
        if (!groups[label]) groups[label] = [];
        groups[label].push(t);
    }
    let groupHtml = '';
    for (const cat of Object.keys(groups)) {
        const items = groups[cat].map(t =>
            '<div class="tpl-item' + (t.code === code ? ' selected' : '') + '" data-code="' + t.code + '">'
            + '<span class="tpl-item-code">' + t.code + '</span>'
            + (t.name ? '<span class="tpl-item-name">' + t.name + '</span>' : '') + '</div>'
        ).join('');
        groupHtml += '<div class="tpl-group">'
            + '<div class="tpl-group-header">' + cat + ' <span class="tpl-arrow">▾</span></div>'
            + '<div class="tpl-group-body">' + items + '</div>'
            + '</div>';
    }
    const selectedText = code ? code : '请选择模板';

    tr.innerHTML = `
        <td>
            <div class="tpl-select">
                <input type="hidden" class="cfg-code" value="${code || ''}">
                <button type="button" class="tpl-trigger">${selectedText}</button>
                <div class="tpl-dropdown">${groupHtml}</div>
            </div>
        </td>
        <td><input type="number" class="cfg-level" min="1" max="4" value="${level != null ? level : 1}"></td>
        <td><input type="number" class="cfg-minutes" min="1" max="1440" value="${minutes != null ? minutes : ''}" placeholder="1~1440"></td>
        <td><button class="btn-remove-row" onclick="this.closest('tr').remove()">删除</button></td>
    `;

    // 事件绑定：触发器开合、分组收起、项选择
    const select = tr.querySelector('.tpl-select');
    const trigger = tr.querySelector('.tpl-trigger');
    const hidden = tr.querySelector('.cfg-code');
    trigger.addEventListener('click', (e) => {
        e.stopPropagation();
        document.querySelectorAll('.tpl-select.open').forEach(s => { if (s !== select) s.classList.remove('open'); });
        select.classList.toggle('open');
    });
    tr.querySelectorAll('.tpl-group-header').forEach(h => {
        h.addEventListener('click', (e) => {
            e.stopPropagation();
            h.parentElement.classList.toggle('collapsed');
        });
    });
    tr.querySelectorAll('.tpl-item').forEach(item => {
        item.addEventListener('click', () => {
            hidden.value = item.dataset.code;
            trigger.textContent = item.querySelector('.tpl-item-code').textContent;
            select.querySelectorAll('.tpl-item').forEach(i => i.classList.remove('selected'));
            item.classList.add('selected');
            select.classList.remove('open');
        });
    });
    return tr;
}

/** 点击页面空白关闭所有模板下拉 */
document.addEventListener('click', () => {
    document.querySelectorAll('.tpl-select.open').forEach(s => s.classList.remove('open'));
});

/** 保存配置：组装 JSON → PUT */
async function saveConfig() {
    const cfg = {
        enabled: document.getElementById('cfgEnabled').checked,
        defaultMinutes: parseInt(document.getElementById('cfgDefaultMinutes').value || '5', 10),
        sourceMode: 'MANUAL',
        statsWindowDays: (configData && configData.statsWindowDays) || 7,
        statsMinSeconds: (configData && configData.statsMinSeconds) || 3,
        statsMaxSeconds: (configData && configData.statsMaxSeconds) || 120,
        minSamples: (configData && configData.minSamples) || 5,
        templates: {}
    };
    const rows = document.querySelectorAll('#configGroups tr');
    for (const tr of rows) {
        const codeEl = tr.querySelector('.cfg-code');
        if (!codeEl) continue;
        const code = codeEl.value.trim();
        const level = tr.querySelector('.cfg-level').value.trim();
        const minutes = tr.querySelector('.cfg-minutes').value.trim();
        if (!code || !level) continue;
        if (!minutes || parseInt(minutes, 10) < 1 || parseInt(minutes, 10) > 1440) {
            showToast('overrideMinutes 必须在 1~1440 之间: ' + code + '/' + level, 'error');
            return;
        }
        if (!cfg.templates[code]) cfg.templates[code] = {};
        cfg.templates[code][level] = { overrideMinutes: parseInt(minutes, 10) };
    }
    try {
        const resp = await authFetch(state.apiBase + '/api/admin/config/generation-time', {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(cfg)
        });
        const body = await resp.json();
        if (body.code !== 0) { showToast('保存失败: ' + body.message, 'error'); return; }
        configData = body.data;
        showToast('配置已保存并即时生效', 'success');
    } catch (e) {
        showToast('保存失败: ' + e.message, 'error');
    }
}

/** 重置为 yml 默认 */
async function resetConfig() {
    try {
        const resp = await authFetch(state.apiBase + '/api/admin/config/generation-time', { method: 'DELETE' });
        const body = await resp.json();
        if (body.code !== 0) { showToast('重置失败: ' + body.message, 'error'); return; }
        configData = body.data;
        renderConfigForm(configData);
        showToast('已恢复 yml 默认配置', 'success');
    } catch (e) {
        showToast('重置失败: ' + e.message, 'error');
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
        // Monaco 源码含原始 FreeMarker，加载回画布前保护，防止 GrapeJS 破坏
        const protectedHtml = protectFreeMarker(bodyMatch[1].trim());
        state.fmProtectMap = protectedHtml.map;
        state.editor.setComponents(protectedHtml.html);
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
document.getElementById('closeOpenModal').addEventListener('click', () => document.getElementById('openModal').classList.remove('active'));

document.getElementById('btnPreview').addEventListener('click', previewTemplate);
document.getElementById('closePreviewModal').addEventListener('click', () => document.getElementById('previewModal').classList.remove('active'));

document.getElementById('btnPublish').addEventListener('click', publishTemplate);
document.getElementById('btnUnpublish').addEventListener('click', unpublishTemplate);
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

    // 加载默认模板内容 — E1 11卡片骨架（若 URL 带 templateId 则跳过，自动打开指定模板）
    var urlParams = new URLSearchParams(location.search);
    var urlTemplateId = urlParams.get('templateId');
    if (urlTemplateId) {
        setTimeout(() => {
            console.log('[Editor] 自动打开模板:', urlTemplateId);
            openTemplate(urlTemplateId);
        }, 600);
        return;
    }
    setTimeout(() => {
        state.editor.setComponents(`
            <div style="max-width:794px;margin:0 auto;padding:28px 26px 40px 26px;background:white;min-height:1000px;">
                <div style="text-align:center;padding:60px 0;">
                    <div style="font-size:36px;margin-bottom:16px;color:#c9a96e;">&#x1F4CB;</div>
                    <h2 style="font-size:18px;color:#1a1a2e;margin-bottom:10px;">&#x5FD7;&#x613F;&#x586B;&#x62A5;&#x5206;&#x6790;&#x62A5;&#x544A;&#x6A21;&#x677F;&#x7F16;&#x8F91;&#x5668;</h2>
                    <div style="font-size:13px;color:#64748b;line-height:2;margin-bottom:20px;">
                        &#x2460; &#x4ECE;&#x5DE6;&#x4FA7; "E1&#x00B7;&#x7ED3;&#x6784;" &#x62D6;&#x5165;&#x62A5;&#x544A;&#x9875;&#x5934;<br/>
                        &#x2461; &#x6309;&#x987A;&#x5E8F;&#x62D6;&#x5165; 11 &#x5F20;&#x5361;&#x7247;&#xFF08;&#x5361;1 &#x5230;&#x5361;11&#xFF09;<br/>
                        &#x2462; &#x62D6;&#x5165;&#x62A5;&#x544A;&#x9875;&#x811A;<br/>
                        &#x2463; &#x4FDD;&#x5B58;&#x5E76;&#x70B9;&#x51FB;&#x9884;&#x89C8;&#x67E5;&#x770B;&#x6E32;&#x67D3;&#x6548;&#x679C;
                    </div>
                    <div style="display:flex;gap:12px;justify-content:center;flex-wrap:wrap;">
                        <div style="background:#1f3d7a;color:white;padding:10px 24px;border-radius:8px;font-size:14px;font-weight:500;">&#x2190; &#x4ECE;&#x5DE6;&#x4FA7; "E1&#x00B7;&#x7ED3;&#x6784;" &#x5F00;&#x59CB;</div>
                        <div style="background:#f1f5f9;color:#64748b;padding:10px 24px;border-radius:8px;font-size:13px;">Ctrl+S &#x4FDD;&#x5B58; / Ctrl+P &#x9884;&#x89C8;</div>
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
