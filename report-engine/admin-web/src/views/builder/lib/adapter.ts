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

/** 节点 → 树 JSON 字符串（page 根包装） */
export function treeToJson(nodes: AtbNode[]): string {
  return JSON.stringify({ type: 'page', props: { width: 750 }, children: nodes })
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
 * 树节点 → GrapesJS component 定义。
 * @param node ATB 节点（page 根时取其 children）
 * @param names componentCode → 中文名映射（占位标签用；缺省回退 componentCode）
 */
export function treeToGjsNode(node: AtbNode, names?: Record<string, string>): Record<string, unknown> {
  const attrs: Record<string, string> = {
    'data-atb-id': node.id || nanoid12(),
    'data-atb-code': node.componentCode,
  }
  if (node.props && Object.keys(node.props).length > 0) attrs['data-atb-props'] = JSON.stringify(node.props)
  if (node.dataSource) attrs['data-atb-ds'] = JSON.stringify(node.dataSource)
  if (node.style && Object.keys(node.style).length > 0) attrs['data-atb-style'] = JSON.stringify(node.style)
  const gjs: Record<string, unknown> = { tagName: 'div', attributes: attrs }
  if (node.children && node.children.length > 0) {
    gjs.components = node.children.map((c) => treeToGjsNode(c, names))
  } else {
    // 无子节点时挂占位子节点，保证拖入/载入的组件在画布上可见可点（拖入与载入同一路径，行为一致）
    gjs.components = [placeholderNode(names?.[node.componentCode] || node.componentCode)]
  }
  return gjs
}

/** 顶层 ATB 节点数组 → GrapesJS components */
export function treeToGjs(root: AtbNode, names?: Record<string, string>): Record<string, unknown>[] {
  return (root.children || []).map((c) => treeToGjsNode(c, names))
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
export function gjsToTree(editor: any): string {
  // 用 wrapper 的 DOM 元素（editor.getWrapper().getEl()）——它位于画布 iframe 内且含全部顶层组件；
  // 不要用 getCanvas().getBody()（多 iframe 场景可能取到无组件的 frame，导致保存空树）
  const wrapperEl: Element | null = editor?.getWrapper?.().getEl?.() || null
  if (!wrapperEl) return treeToJson([])
  const rootEls = Array.from(wrapperEl.children)
    .filter((el) => el.getAttribute('data-atb-code'))
    .map((el) => gjsNodeToTree(el))
  return treeToJson(rootEls)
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
        content: treeToGjsNode(node, { [c.componentCode]: c.name }),
        select: true,
        activate: true,
      })
    }
  }
  return blocks
}
