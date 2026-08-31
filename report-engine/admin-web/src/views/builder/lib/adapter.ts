/**
 * GrapesJS Adapter（API 设计 §八/§九）— 树 JSON ↔ GrapesJS 模型双向转换 + 契约→block。
 *
 * 设计要点：
 * - 每个 ATB 节点在 GrapesJS 中渲染为 <div data-atb-id data-atb-code data-atb-props data-atb-ds data-atb-style>；
 * - 组件实例态（props/dataSource/style）序列化为 data-* 属性，GrapesJS 只负责拖拽/嵌套/复制/删除，
 *   数据模型由树 JSON 承载（Adapter 单点转换，画布不碰数据模型）；
 * - 画布交互（拖/移动/选中/嵌套）交给 GrapesJS，最终效果走服务端预览接口（不下发渲染片段）。
 */

export interface AtbNode {
  id: string
  componentCode: string
  props?: Record<string, unknown>
  dataSource?: { type: 'static' | 'context' | 'agent'; [k: string]: unknown } | null
  style?: Record<string, unknown>
  children?: AtbNode[]
}

/** 树 JSON ↔ 节点对象 */
export function parseTree(json: string): AtbNode {
  const root = JSON.parse(json || '{"type":"page","props":{"width":750},"children":[]}')
  return root as AtbNode
}

/** 节点 → 树 JSON 字符串（page 根包装；themeId 可选，页面级主题 Schema §七） */
export function treeToJson(nodes: AtbNode[], themeId?: string): string {
  const props: Record<string, unknown> = { width: 750 }
  if (themeId) props.themeId = themeId
  return JSON.stringify({ type: 'page', props, children: nodes })
}

/** nanoid12（画布新节点 id） */
export function nanoid12(): string {
  const chars = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-'
  let s = ''
  for (let i = 0; i < 12; i++) s += chars[Math.floor(Math.random() * chars.length)]
  return s
}

/** 画布占位子节点样式（API §3.1 拍板 #10：block+缩略渲染；纯空 div 高度为 0 不可见） */
const PLACEHOLDER_STYLE: Record<string, string> = {
  minHeight: '28px',
  margin: '2px 0',
  padding: '6px 10px',
  border: '1px dashed rgba(102,102,102,0.45)',
  borderRadius: '4px',
  color: '#909399',
  fontSize: '12px',
  display: 'flex',
  alignItems: 'center',
  justifyContent: 'center',
}

/**
 * 画布占位子节点：虚线框 + 组件名。
 * 不可选/不可拖/不可复制（点击穿透到父节点）；带 data-atb-ph 标记，
 * 保存与预览走 data-atb-code 过滤（gjsToTree/gjsNodeToTree），不会进入树 JSON。
 */
function placeholderNode(label: string): Record<string, unknown> {
  return {
    tagName: 'div',
    attributes: { 'data-atb-ph': '1' },
    style: PLACEHOLDER_STYLE,
    content: label,
    editable: false,
    selectable: false,
    draggable: false,
    droppable: false,
    removable: false,
    copyable: false,
  }
}

/**
 * dataSource 绑定徽标（P1B：绑定后节点 badge 标识）。
 * 画布上以独立子节点呈现（data-atb-badge 标记，无 data-atb-code → 不进树 JSON）。
 * agent 显示 ⚡agentCode / context 显示 ☰path / static 显示 ═。
 */
const BADGE_STYLE: Record<string, string> = {
  display: 'inline-flex',
  alignItems: 'center',
  alignSelf: 'flex-start',
  margin: '2px 0 0 2px',
  padding: '0 8px',
  borderRadius: '10px',
  fontSize: '11px',
  lineHeight: '18px',
  fontWeight: '500',
  fontFamily: 'Consolas, Menlo, monospace',
  userSelect: 'none',
}

/** 徽标文案（按 dataSource.type） */
const BADGE_LABEL: Record<string, string> = { agent: '⚡ agent', context: '☰ context', static: '═ static' }
/** 徽标配色（按 dataSource.type） */
const BADGE_COLOR: Record<string, string> = { agent: '#7c3aed', context: '#2563eb', static: '#64748b' }

/** 构造 dataSource 绑定徽标节点（无绑定返回 null） */
export function badgeNode(ds?: { type?: string; agentCode?: string; path?: string } | null): Record<string, unknown> | null {
  if (!ds || !ds.type) return null
  const type = ds.type
  const sub = type === 'agent' ? ` ${ds.agentCode || ''}` : type === 'context' ? ` ${ds.path || ''}` : ''
  const color = BADGE_COLOR[type] || '#64748b'
  return {
    tagName: 'div',
    attributes: { 'data-atb-badge': type },
    style: { ...BADGE_STYLE, color, border: `1px solid ${color}40`, background: `${color}14` },
    content: `${BADGE_LABEL[type] || type}${sub}`,
    editable: false,
    selectable: false,
    draggable: false,
    droppable: false,
    removable: false,
    copyable: false,
  }
}

/**
 * 树节点 → GrapesJS component 定义。
 * @param node ATB 节点（page 根时取其 children）
 * @param names componentCode → 中文名映射（占位标签用；缺省回退 componentCode）
 * @param containers 容器组件 code 集合——非容器 droppable=false，画布源头禁止非法嵌套（Schema §8.2 硬规则的前端防线）
 */
export function treeToGjsNode(node: AtbNode, names?: Record<string, string>, containers?: Set<string>): Record<string, unknown> {
  const attrs: Record<string, string> = {
    'data-atb-id': node.id || nanoid12(),
    'data-atb-code': node.componentCode,
  }
  if (node.props && Object.keys(node.props).length > 0) attrs['data-atb-props'] = JSON.stringify(node.props)
  if (node.dataSource) attrs['data-atb-ds'] = JSON.stringify(node.dataSource)
  if (node.style && Object.keys(node.style).length > 0) attrs['data-atb-style'] = JSON.stringify(node.style)
  const gjs: Record<string, unknown> = { tagName: 'div', attributes: attrs }
  // 非容器组件禁止拖入子组件（24 组件仅 section/grid_2col 是容器），否则保存时触发服务端 11007 硬校验
  if (containers && !containers.has(node.componentCode)) gjs.droppable = false
  const children: Record<string, unknown>[] = []
  // 绑定徽标置首位（独立子节点，不含 data-atb-code → 不进入树 JSON）
  const badge = badgeNode(node.dataSource as { type?: string; agentCode?: string; path?: string })
  if (badge) children.push(badge)
  if (node.children && node.children.length > 0) {
    children.push(...node.children.map((c) => treeToGjsNode(c, names, containers)))
  } else {
    // 无子节点时挂占位子节点，保证拖入/载入的组件在画布上可见可点（拖入与载入同一路径，行为一致）
    children.push(placeholderNode(names?.[node.componentCode] || node.componentCode))
  }
  gjs.components = children
  return gjs
}

/** 顶层 ATB 节点数组 → GrapesJS components */
export function treeToGjs(root: AtbNode, names?: Record<string, string>, containers?: Set<string>): Record<string, unknown>[] {
  return (root.children || []).map((c) => treeToGjsNode(c, names, containers))
}

/** 从 GrapesJS 顶层 DOM 元素还原 ATB 节点 */
export function gjsNodeToTree(el: Element): AtbNode {
  const get = (k: string) => el.getAttribute(k)
  const node: AtbNode = {
    id: get('data-atb-id') || nanoid12(),
    componentCode: get('data-atb-code') || '',
  }
  const propsRaw = get('data-atb-props')
  if (propsRaw) {
    try {
      node.props = JSON.parse(propsRaw)
    } catch {
      /* 忽略损坏属性 */
    }
  }
  const dsRaw = get('data-atb-ds')
  if (dsRaw) {
    try {
      node.dataSource = JSON.parse(dsRaw)
    } catch {
      /* 忽略 */
    }
  }
  const styleRaw = get('data-atb-style')
  if (styleRaw) {
    try {
      node.style = JSON.parse(styleRaw)
    } catch {
      /* 忽略 */
    }
  }
  const children = Array.from(el.children)
  if (children.length > 0) {
    node.children = children.filter((c) => c.getAttribute('data-atb-code')).map((c) => gjsNodeToTree(c))
  }
  return node
}

/** 从 GrapesJS editor 提取树 JSON */
export function gjsToTree(editor: any, themeId?: string): string {
  // 用 wrapper 的 DOM 元素（editor.getWrapper().getEl()）——它位于画布 iframe 内且含全部顶层组件；
  // 不要用 getCanvas().getBody()（多 iframe 场景可能取到无组件的 frame，导致保存空树）
  const wrapperEl: Element | null = editor?.getWrapper?.().getEl?.() || null
  if (!wrapperEl) return treeToJson([], themeId)
  const rootEls = Array.from(wrapperEl.children)
    .filter((el) => el.getAttribute('data-atb-code'))
    .map((el) => gjsNodeToTree(el))
  return treeToJson(rootEls, themeId)
}

// ========== 组件栏 block 缩略图（纯视觉提示，非契约数据；未命中 componentCode 时回退分类通用图） ==========

/** 按组件形状的缩略 SVG 内容（viewBox 0 0 48 30，stroke=currentColor） */
const BLOCK_ICON_SHAPES: Record<string, string> = {
  // 布局
  section: '<rect x="2" y="3" width="44" height="24" rx="2"/><line x1="7" y1="9" x2="24" y2="9"/><line x1="7" y1="15" x2="41" y2="15"/><line x1="7" y1="21" x2="32" y2="21"/>',
  grid_2col: '<rect x="2" y="4" width="20" height="22" rx="2"/><rect x="26" y="4" width="20" height="22" rx="2"/>',
  report_page_header: '<rect x="2" y="4" width="44" height="10" rx="2"/><line x1="7" y1="8" x2="22" y2="8"/><line x1="36" y1="8" x2="41" y2="8"/><line x1="7" y1="19" x2="30" y2="19"/><line x1="7" y1="24" x2="20" y2="24"/>',
  report_page_footer: '<line x1="6" y1="22" x2="42" y2="22"/><line x1="14" y1="26" x2="34" y2="26"/>',
  // 基础
  text: '<line x1="4" y1="8" x2="44" y2="8"/><line x1="4" y1="15" x2="44" y2="15"/><line x1="4" y1="22" x2="30" y2="22"/>',
  heading: '<line x1="4" y1="10" x2="44" y2="10" stroke-width="3"/><line x1="4" y1="20" x2="26" y2="20"/>',
  image: '<rect x="2" y="3" width="44" height="24" rx="2"/><circle cx="14" cy="11" r="2.5"/><path d="M8 25 L18 15 L24 21 L30 13 L40 25"/>',
  divider: '<line x1="4" y1="15" x2="44" y2="15"/>',
  spacer: '<rect x="2" y="6" width="44" height="18" rx="2" stroke-dasharray="4 3"/>',
  // 业务
  score_table: '<rect x="2" y="4" width="44" height="22" rx="2"/><line x1="2" y1="11" x2="46" y2="11"/><line x1="2" y1="18" x2="46" y2="18"/><line x1="16" y1="4" x2="16" y2="26"/><line x1="32" y1="4" x2="32" y2="26"/>',
  student_info_card: '<rect x="2" y="3" width="44" height="24" rx="2"/><circle cx="13" cy="12" r="4"/><path d="M7 24 c1.5 -5 10 -5 11.5 0"/><line x1="24" y1="10" x2="42" y2="10"/><line x1="24" y1="16" x2="38" y2="16"/><line x1="24" y1="22" x2="33" y2="22"/>',
  bar_chart: '<line x1="6" y1="26" x2="46" y2="26"/><rect x="9" y="14" width="6" height="12"/><rect x="21" y="8" width="6" height="18"/><rect x="33" y="18" width="6" height="8"/>',
  line_chart: '<polyline points="6,22 16,12 24,18 34,7 44,14"/>',
  industry_bar_list: '<rect x="2" y="3" width="44" height="24" rx="2"/><line x1="7" y1="9" x2="26" y2="9"/><rect x="7" y="11" width="26" height="4" rx="1"/><line x1="7" y1="18" x2="20" y2="18"/><rect x="7" y="20" width="14" height="4" rx="1"/>',
  job_grid: '<rect x="2" y="4" width="20" height="10" rx="2"/><rect x="26" y="4" width="20" height="10" rx="2"/><rect x="2" y="17" width="20" height="10" rx="2"/><rect x="26" y="17" width="20" height="10" rx="2"/>',
}

/** 分类通用缩略（componentCode 未命中时回退） */
const CATEGORY_ICON_SHAPES: Record<string, string> = {
  layout: '<rect x="2" y="4" width="44" height="22" rx="2"/><line x1="17" y1="6" x2="17" y2="24"/>',
  basic: '<line x1="4" y1="8" x2="44" y2="8"/><line x1="4" y1="15" x2="44" y2="15"/><line x1="4" y1="22" x2="30" y2="22"/>',
  business: '<rect x="2" y="3" width="44" height="24" rx="2"/><line x1="8" y1="10" x2="40" y2="10"/><line x1="8" y1="16" x2="34" y2="16"/><line x1="8" y1="22" x2="26" y2="22"/>',
  agent: '<rect x="2" y="3" width="44" height="24" rx="2"/><path d="M24 7.5 l2.3 4.7 5.2 .8 -3.8 3.6 .9 5.1 -4.6 -2.4 -4.6 2.4 .9 -5.1 -3.8 -3.6 5.2 -.8 z"/>',
}

/** 生成 block 缩略图 HTML（SVG 线条图，颜色随 currentColor 由面板 CSS 控制） */
function blockMedia(componentCode: string, category: string): string {
  const shape = BLOCK_ICON_SHAPES[componentCode] || CATEGORY_ICON_SHAPES[category] || CATEGORY_ICON_SHAPES.basic
  return `<svg viewBox="0 0 48 30" width="44" height="28" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">${shape}</svg>`
}

/**
 * 组件栏契约 → GrapesJS block（默认 props 生成初始节点；sampleData 用于缩略预览，服务端最终效果）
 * @returns GrapesJS blocks 定义数组
 */
export function contractToBlocks(groups: { category: string; name: string; components: any[] }[]): Record<string, unknown>[] {
  const blocks: Record<string, unknown>[] = []
  for (const g of groups) {
    for (const c of g.components) {
      const node: AtbNode = {
        id: nanoid12(),
        componentCode: c.componentCode,
        props: c.defaultProps ? { ...c.defaultProps } : {},
      }
      blocks.push({
        id: `atb-${c.componentCode}`,
        label: c.name,
        category: g.name,
        media: blockMedia(c.componentCode, g.category),
        content: treeToGjsNode(node, { [c.componentCode]: c.name },
          c.container ? new Set([c.componentCode]) : new Set()),
        select: true,
        activate: true,
      })
    }
  }
  return blocks
}
