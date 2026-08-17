/**
 * FreeMarker 保护/还原 — 字符级 tokenizer（TASK-2 阶段①，项目第一风险模块）。
 *
 * 迁移自 `static/editor/editor-main.js`（protectFreeMarker / restoreFreeMarker 及其辅助函数）。
 *
 * ⚠️ 设计红线（禁止回退到正则）：
 * 禁止重新使用"基于正则的完整 `<#...>` 匹配"保护（如 `/<#assign[\s\S]*?>/`）。
 * 历史已验证：正则遇 `lambda ->` 中 `>` 会错误结束匹配 → `&&→&amp;&amp;`、`>→&gt;`，
 * FreeMarker 被当普通 HTML 处理，模板损坏/数据丢失。本模块必须保持字符级 tokenizer + 完整性校验。
 *
 * 职责：
 * - 保护：GrapesJS 解析前，把 FreeMarker 指令（块级/属性内联/style/class/含引号插值）
 *   替换为 GrapesJS 不会破坏的占位，并返回还原映射。
 * - 还原：保存前把占位替换回原始 FreeMarker 语法。
 * - 完整性校验：保护后残留任何块级 FTL（<#/</#/<@/</@）即拒绝加载，宁可阻止也不静默破坏。
 */

/** 保护/还原映射：序号 → 原始 FreeMarker 片段 */
export type FmProtectMap = string[]

// ============ 辅助：范围收集（table 内 tr 之间用注释占位，其余用 span） ============

/** 收集正则匹配的所有 [start, end) 范围 */
export function collectRanges(s: string, re: RegExp): Array<[number, number]> {
  const ranges: Array<[number, number]> = []
  let m: RegExpExecArray | null
  while ((m = re.exec(s)) !== null) ranges.push([m.index, re.lastIndex])
  return ranges
}

/** 位置 pos 是否落在任一范围内 */
export function inRanges(pos: number, ranges: Array<[number, number]>): boolean {
  for (let i = 0; i < ranges.length; i++) {
    if (pos >= ranges[i][0] && pos < ranges[i][1]) return true
  }
  return false
}

// ============ 字符级 tokenizer（替代正则识别，正确处理 lambda -> 和字符串内的 >/}/引号） ============

/** 找到 FTL 指令 `<#...>` / `<@...>` 的结束 `>`：跳过字符串 `"..."`/`'...'` 和 lambda 箭头 `->` */
function findDirectiveEnd(s: string, start: number): number {
  let i = start + 2
  let inStr: string | null = null
  let c: string
  while (i < s.length) {
    c = s[i]
    if (inStr) {
      if (c === inStr) inStr = null
    } else if (c === '"' || c === "'") {
      inStr = c
    } else if (c === '-' && s[i + 1] === '>') {
      i += 2
      continue // lambda 箭头，整体跳过
    } else if (c === '>') {
      return i
    }
    i++
  }
  return s.length - 1
}

/** 找到插值 `${...}` 的结束 `}`：跳过字符串内的 `}` */
function findInterpEnd(s: string, start: number): number {
  let i = start + 2
  let inStr: string | null = null
  let c: string
  while (i < s.length) {
    c = s[i]
    if (inStr) {
      if (c === inStr) inStr = null
    } else if (c === '"' || c === "'") {
      inStr = c
    } else if (c === '}') {
      return i
    }
    i++
  }
  return s.length - 1
}

/**
 * 扫描出所有块级 FTL 指令（注释 `<#-- -->`、闭标签 `</#...>`/`</@...>`、开标签 `<#...>`/`<@...>`）。
 * 返回 `[[startPos, text], ...]`。
 */
function scanBlockFtl(s: string): Array<[number, string]> {
  const blocks: Array<[number, string]> = []
  let i = 0
  let end: number
  while (i < s.length) {
    const c = s[i]
    if (c === '<' && s.slice(i, i + 4) === '<#--') {
      end = s.indexOf('-->', i + 4)
      blocks.push([i, s.slice(i, end + 3)])
      i = end + 3
    } else if (c === '<' && s[i + 1] === '/' && (s[i + 2] === '#' || s[i + 2] === '@')) {
      end = s.indexOf('>', i)
      blocks.push([i, s.slice(i, end + 1)])
      i = end + 1
    } else if (c === '<' && (s[i + 1] === '#' || s[i + 1] === '@')) {
      end = findDirectiveEnd(s, i)
      blocks.push([i, s.slice(i, end + 1)])
      i = end + 1
    } else {
      i++
    }
  }
  return blocks
}

// ============ 保护 ============

/**
 * 保护 HTML 中的 FreeMarker 指令，返回保护后 HTML + 还原映射。
 * 与旧实现（editor-main.js protectFreeMarker）逐行对照迁移。
 *
 * 保护顺序：
 * 0) 含引号 `${...}`（`?then("a","b")` 等）→ `__FMTEXT_N__`
 * 1) style 属性整体保护（含 `${...}`）→ `data-fmstyle-N="..."`
 * 2) class 属性里的 `${...}` → 纯标识符 token `__FMTEXT_N__`
 * 3) 属性内联 FTL（`<tag ... <#if cond> inner </#if> ...>`）→ `fm-cond-N="1"`
 * 4) 块级 FTL → tokenizer 扫描 + 位置判断（table 内 tr 之间用注释，svg/td/普通位置用 span）
 *
 * @throws 残留任何块级 FTL 时抛错（完整性校验失败，宁可拒绝加载）
 */
export function protectFreeMarker(html: string): { html: string; map: FmProtectMap } {
  const map: FmProtectMap = []
  let idx = 0
  let out = html

  // 0) 含引号 ${...}（?then("a","b") 等）→ __FMTEXT__（tokenizer 识别，正确处理字符串里的引号）
  out = (() => {
    let r = ''
    let i = 0
    while (i < out.length) {
      if (out[i] === '$' && out[i + 1] === '{') {
        const end = findInterpEnd(out, i)
        const seg = out.slice(i, end + 1)
        if (seg.indexOf('"') >= 0) {
          const t = '__FMTEXT_' + idx + '__'
          map.push(seg)
          idx++
          r += t
          i = end + 1
          continue
        }
      }
      r += out[i]
      i++
    }
    return r
  })()

  // 1) style 属性整体保护（含 ${...} 的）：style="..." → data-fmstyle-N="..."（属性值边界用 " 界定，可靠）
  out = out.replace(/style="([^"]*\$\{[^}]*\}[^"]*)"/g, function (_m, val: string) {
    const token = 'data-fmstyle-' + idx
    map.push(val)
    idx++
    return token + '="' + val + '"'
  })

  // 2) class 属性里的 ${...} → 纯标识符 token __FMTEXT_N__
  out = out.replace(/class="([^"]*)"/g, function (m, val: string) {
    if (val.indexOf('${') >= 0) {
      const nv = val.replace(/\$\{[^}]*\}/g, function (expr) {
        const token = '__FMTEXT_' + idx + '__'
        map.push(expr)
        idx++
        return token
      })
      return 'class="' + nv + '"'
    }
    return m
  })

  // 3) 属性内联 FTL：<tag ... <#if cond> inner </#if> ...> → 自定义属性占位 fm-cond-N="1"
  out = out.replace(/<([a-zA-Z][\w-]*)([^<>]*?)<#if\s([^>]*?)>([^<]*?)<\/#if>([^>]*)>/g, function (_m, tag: string, pre: string, cond: string, inner: string, post: string) {
    const token = 'fm-cond-' + idx
    map.push('<#if ' + cond + '>' + inner + '</#if>')
    idx++
    return '<' + tag + pre.replace(/\s+$/, '') + ' ' + token + '="1"' + post + '>'
  })

  // 4) 块级 FTL → tokenizer 扫描 + 位置判断（table 内 tr 之间用注释，svg/td/普通位置用 span）
  const tableRanges = collectRanges(out, /<table\b[\s\S]*?<\/table>/g)
  const tdRanges = collectRanges(out, /<t[dh]\b[^>]*>[\s\S]*?<\/t[dh]>/g)
  const blocks = scanBlockFtl(out)
  for (let k = blocks.length - 1; k >= 0; k--) {
    // 从后往前替换，避免位置偏移
    const pos = blocks[k][0]
    const seg = blocks[k][1]
    const n = idx
    idx++
    map.push(seg)
    let token: string
    if (inRanges(pos, tableRanges) && !inRanges(pos, tdRanges)) {
      token = '<!--FMDIR-' + n + '-->' // table 内 tr 之间 → 注释（span 会被踢出）
    } else {
      token = '<span data-fm="' + n + '"></span>' // svg/td/普通位置 → span
    }
    out = out.slice(0, pos) + token + out.slice(pos + seg.length)
  }

  // 兜底完整性校验：保护后不应残留任何「块级 FTL」（<#/</#/<@/</@）。
  // 残留说明保护存在遗漏，会被 GrapesJS 破坏且 map 中无备份，保存后即造成不可逆内容丢失，宁可阻止加载也不静默破坏。
  // 注：${...} 插值允许残留（文本节点 / id / data-* / SVG 属性里的插值 GrapesJS 实测原样保留，无需保护）。
  const residual = out.match(/<#|<\/#|<@|<\/@/g)
  if (residual && residual.length > 0) {
    const msg = '[protectFreeMarker] 存在 ' + residual.length + ' 处未保护的 FreeMarker 块级指令，已阻止加载以免内容丢失'
    console.error(msg, residual)
    throw new Error(msg)
  }
  return { html: out, map }
}

// ============ 还原 ============

/**
 * 把保护后 HTML 中的占位替换回原始 FreeMarker 语法。
 * 每个序号 i 只会命中一种占位形式（span / 注释 / fm-cond / __FMTEXT__ / data-fmstyle），互不冲突，可安全多重替换。
 */
export function restoreFreeMarker(protectedHtml: string, map: FmProtectMap): string {
  let out = protectedHtml || ''
  if (map) {
    map.forEach(function (orig, i) {
      // span 组件占位
      out = out.split('<span data-fm="' + i + '"></span>').join(orig)
      // table 内注释占位（兼容 GrapesJS 可能插入空白）
      out = out.replace(new RegExp('<!--\\s*FMDIR\\s*-\\s*' + i + '\\s*-->', 'g'), orig)
      // 属性内联占位（值固定 "1"）
      out = out.split('fm-cond-' + i + '="1"').join(orig)
      // class 内插值占位 / 含引号插值占位
      out = out.split('__FMTEXT_' + i + '__').join(orig)
    })
    // style 属性还原：data-fmstyle-N="..." → style="..."
    out = out.replace(/data-fmstyle-(\d+)="[^"]*"/g, function (_m, iStr: string) {
      const orig = map[parseInt(iStr, 10)]
      return 'style="' + (orig !== undefined ? orig : '') + '"'
    })
  }
  return out
}
