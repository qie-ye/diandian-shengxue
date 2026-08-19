/**
 * Leading FreeMarker 指令区拆分（TASK-11）。
 *
 * 真实模板（如 V19 E1）在 body 内容最前面（包装 div 打开后、首个真实 HTML 元素前）
 * 常有一段连续的块级指令（Preamble：<#assign>/<#function>/<#macro> 等）。
 * 这些指令经 protectFreeMarker 变为 `<span data-fm="N">` 占位后，GrapesJS
 * setComponents/getHtml 往返会丢弃「容器开头」的空 span 占位，导致保存后指令
 * 永久丢失（${prov}/${subj}/${tScore}/${rnk} 等变量随之失效）。
 *
 * 本模块在进入 GrapesJS 前把这段指令区拆出单独保存（不进 GrapesJS），导出时
 * 原样拼回，保证 <#assign>/<#function>/<#macro> 等不被触碰。
 * 仅当「body 内容起始到首个指令之间为纯标记（无文本）」时才拆分，避免误拆
 * 文档中部的指令；并要求抽取结果成对平衡，避免抽出未闭合的包裹型指令。
 */

export interface TemplateParts {
  leadingFtl: string
  html: string
}

/** 找到 FTL 指令 `<#...>` / `<@...>` 的结束 `>`（跳过字符串与 lambda 箭头，与 fmProtect 一致） */
function findDirectiveEnd(s: string, start: number): number {
  let i = start + 2
  let inStr: string | null = null
  while (i < s.length) {
    const c = s[i]
    if (inStr) {
      if (c === inStr) inStr = null
    } else if (c === '"' || c === "'") {
      inStr = c
    } else if (c === '-' && s[i + 1] === '>') {
      i += 2
      continue
    } else if (c === '>') {
      return i
    }
    i++
  }
  return s.length - 1
}

/** 扫描全部块级 FTL 指令区域 [start, end)（注释 / 闭标签 / 开标签），与 fmProtect.scanBlockFtl 一致 */
function scanBlockFtlRegions(s: string): Array<[number, number]> {
  const regions: Array<[number, number]> = []
  let i = 0
  while (i < s.length) {
    const c = s[i]
    if (c === '<' && s.slice(i, i + 4) === '<#--') {
      const end = s.indexOf('-->', i + 4)
      if (end < 0) break
      regions.push([i, end + 3])
      i = end + 3
    } else if (c === '<' && s[i + 1] === '/' && (s[i + 2] === '#' || s[i + 2] === '@')) {
      const end = s.indexOf('>', i)
      regions.push([i, end + 1])
      i = end + 1
    } else if (c === '<' && (s[i + 1] === '#' || s[i + 1] === '@')) {
      const end = findDirectiveEnd(s, i)
      regions.push([i, end + 1])
      i = end + 1
    } else {
      i++
    }
  }
  return regions
}

/** pos 是否落在任一指令区域内 */
function inRegions(pos: number, regions: Array<[number, number]>): boolean {
  for (const r of regions) {
    if (pos >= r[0] && pos < r[1]) return true
  }
  return false
}

/** 去掉注释与标签后是否仍有非空白文本（判断某段是否为「纯标记脚手架」） */
function hasTextContent(s: string): boolean {
  const noComments = s.replace(/<#--[\s\S]*?-->/g, '')
  const noTags = noComments.replace(/<[^>]*>/g, '')
  return noTags.replace(/\s+/g, '') !== ''
}

/** 需要成对出现的包裹型指令（缺闭标签会被误抽出破坏结构） */
const WRAPPING_DIRECTIVES = ['#if', '#list', '#macro', '#function', '#switch', '#attempt']

/** 抽取出的 leadingFtl 是否成对平衡 */
function isBalanced(ftl: string): boolean {
  for (const d of WRAPPING_DIRECTIVES) {
    const open = (ftl.match(new RegExp('<\\' + d + '(?![\\w])', 'g')) || []).length
    const close = (ftl.match(new RegExp('<\\/' + d + '(?![\\w])', 'g')) || []).length
    if (open !== close) return false
  }
  return true
}

/**
 * 拆分 Leading FreeMarker 指令区。
 *
 * 规则：
 * 1. 仅当「body 内容起始（<body> 之后；无 <body> 时取 </head> 之后；都没有则从头）
 *    到首个块级指令之间」为纯标记（无文本内容）时才拆分；
 * 2. 抽取「首个指令起到首个真实 HTML 元素止」的连续指令区（跳过指令体与空白）；
 * 3. 抽取结果要求成对平衡，否则回退不拆分。
 */
export function splitLeadingFreeMarker(html: string): TemplateParts {
  if (!html) return { leadingFtl: '', html: '' }

  const regions = scanBlockFtlRegions(html)
  if (regions.length === 0) return { leadingFtl: '', html }

  const firstStart = regions[0][0]

  // body 内容起始：<body> 之后优先；其次 </head> 之后；都没有则从头
  const bodyIdx = html.indexOf('<body')
  const headEndIdx = html.indexOf('</head>')
  let contentStart = 0
  if (bodyIdx >= 0) {
    contentStart = html.indexOf('>', bodyIdx) + 1
  } else if (headEndIdx >= 0) {
    contentStart = headEndIdx + '</head>'.length
  }
  // 首个指令在 body 内容区之前（如 head 内）→ 不是前导，不拆
  if (firstStart < contentStart) return { leadingFtl: '', html: '' }
  // 安全闸：首个指令之前必须无文本内容（纯标记/注释/空白）
  if (hasTextContent(html.slice(contentStart, firstStart))) {
    return { leadingFtl: '', html }
  }

  // 从首个指令起，跳过指令区域与空白，到第一个真实 HTML 元素为止
  let end = html.length
  let i = firstStart
  while (i < html.length) {
    if (/\s/.test(html[i])) {
      i++
      continue
    }
    if (inRegions(i, regions)) {
      let j = i
      while (j < html.length && inRegions(j, regions)) j++
      i = j
      continue
    }
    // 非空白、非指令：真实 HTML 元素，作为指令区结束
    end = i
    break
  }

  const leadingFtl = html.slice(firstStart, end)
  if (!isBalanced(leadingFtl)) return { leadingFtl: '', html }

  const rest = html.slice(0, firstStart) + html.slice(end)
  return { leadingFtl, html: rest }
}
