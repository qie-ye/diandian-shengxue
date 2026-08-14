/**
 * 对象引用 resolver（设计 v1.3 §六：type:id[:version] + 单 resolver）。
 *
 * 引用格式：`type:id[:version]`
 *  - type ∈ { template, agent, route, execution }
 *  - 示例：`agent:sxpg_positioning:v1.2`、`template:5`、`execution:89127`
 *
 * 全站只允许通过本模块解析/构造对象引用；新增对象类型只改本文件（红线）。
 */
export type RefType = 'template' | 'agent' | 'route' | 'execution'

export interface ParsedRef {
  type: RefType
  id: string
  version?: string
  raw: string
}

/** 构造对象引用 */
export function ref(type: RefType, id: string | number, version?: string): string {
  let r = `${type}:${id}`
  if (version) r += `:${version}`
  return r
}

/** 解析对象引用；非法返回 null */
export function parseRef(raw: string): ParsedRef | null {
  if (!raw) return null
  const parts = raw.split(':')
  if (parts.length < 2 || parts.length > 3) return null
  const type = parts[0] as RefType
  if (!['template', 'agent', 'route', 'execution'].includes(type)) return null
  return { type, id: parts[1], version: parts[2], raw }
}

/** 从文本中提取所有对象引用 */
export function extractRefs(text: string): ParsedRef[] {
  if (!text) return []
  const re = /(template|agent|route|execution):([\w.-]+)(?::([\w.-]+))?/g
  const out: ParsedRef[] = []
  let m: RegExpExecArray | null
  while ((m = re.exec(text)) !== null) {
    const p = parseRef(m[0])
    if (p) out.push(p)
  }
  return out
}

/** 对象引用 → 前端路由（供跨页跳转） */
export function refToRoute(p: ParsedRef): { name: string; query?: Record<string, string> } {
  switch (p.type) {
    case 'agent':
      return { name: 'prompt', query: { agentCode: p.id } }
    case 'template':
      return { name: 'template', query: { templateId: p.id } }
    case 'route':
      return { name: 'route' }
    case 'execution':
      return { name: 'logs', query: { object: p.raw } }
  }
}
