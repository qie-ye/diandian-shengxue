/**
 * 编辑器版本开关（TASK-2 阶段⑤，详细设计 §5.5）。
 *
 * 切换点单一来源：所有「进入模板编辑器」的跳转统一走 {@link editorRoute}。
 *
 * 规则：
 * 1. URL query `?editor=v2` / `?editor=v1` 运行时临时覆盖（无需发版即可验证/回退）；
 * 2. 否则使用常量 {@link USE_V2_EDITOR}（默认值）；
 * 3. 常量回退：上线后某类模板异常 → 把常量拨回 `false`，全部走旧 iframe 编辑器。
 */

/** 默认编辑器版本（true = Vue V2 编辑器；false = 旧 iframe 编辑器） */
export const USE_V2_EDITOR = true

/** 当前生效的编辑器版本（query 覆盖优先） */
export function currentEditorMode(): 'v1' | 'v2' {
  const q = new URLSearchParams(window.location.search).get('editor')
  if (q === 'v2') return 'v2'
  if (q === 'v1') return 'v1'
  return USE_V2_EDITOR ? 'v2' : 'v1'
}

/** 计算模板编辑器的路由路径（单一跳转来源） */
export function editorRoute(templateCode: string): string {
  return currentEditorMode() === 'v2'
    ? `/editor-v2/${templateCode}`
    : `/template/${templateCode}/edit`
}
