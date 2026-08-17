/**
 * fmProtect 破坏性回归（TASK-2 阶段①验收，详细设计 §5.6.2）
 *
 * 对同一输入，分别用旧实现（static/editor/editor-main.js 的 protect/restore）
 * 与 新实现（fmProtect.ts 转译后）做保护→还原往返，验证 FreeMarker 语义一致。
 *
 * 运行：node scripts/fmProtectRegression.mjs
 */
import ts from 'typescript'
import fs from 'fs'
import vm from 'vm'
import path from 'path'
import { fileURLToPath } from 'url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const root = path.resolve(__dirname, '..')
const tsFile = path.join(root, 'src/views/editor/lib/fmProtect.ts')
const oldJsFile = path.join(root, '../src/main/resources/static/editor/editor-main.js')

// ---------- 加载新实现（fmProtect.ts → CJS） ----------
const tsSrc = fs.readFileSync(tsFile, 'utf8')
const transpiled = ts.transpileModule(tsSrc, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
}).outputText
const newMod = {}
new Function('exports', 'module', transpiled)(newMod, { exports: newMod })
const { protectFreeMarker: protectNew, restoreFreeMarker: restoreNew } = newMod

// ---------- 加载旧实现（从 editor-main.js 提取函数） ----------
const oldSrc = fs.readFileSync(oldJsFile, 'utf8')
// 提取 collectRanges..restoreFreeMarker 之间的函数定义（含辅助函数）
const startIdx = oldSrc.indexOf('function collectRanges')
const endIdx = oldSrc.indexOf('// ============ 保存状态更新')
const funcBlock = oldSrc.slice(startIdx, endIdx)
const oldSandbox = {}
vm.createContext(oldSandbox)
vm.runInContext(funcBlock, oldSandbox)
const protectOld = oldSandbox.protectFreeMarker
const restoreOld = oldSandbox.restoreFreeMarker

if (typeof protectOld !== 'function' || typeof protectNew !== 'function') {
  console.error('加载失败：protect 函数缺失')
  process.exit(1)
}

// ---------- 破坏性用例（详细设计 §5.6.2） ----------
const cases = [
  ['if 块 + 引号内逗号', `<div><#if ai??><p>${'${ai.overallEvaluation!"A, B"}'}</p></#if></div>`],
  ['list 块', `<ul><#list recommendMajors.majors as m><li>${'${m.majorName!"-"}'}</li></#list></ul>`],
  ['方括号 list', `<ul>[#list ai.majorInsights as mi]<li>${'${mi.majorName!""}'}</li>[/#list]</ul>`],
  ['assign + lambda ->', `<#assign fn = x -> x * 2><p>${'${fn(3)}'}</p>`],
  ['plain interp', `<p>${'${student.score!"-"}'}</p>`],
  ['default value', `<p>${'${student.score!""}'}</p><p>${'${student.rank!"0"}'}</p>`],
  ['&& 不得转义', `<#if a?? && b??>both</#if>`],
  ['|| 不得转义', `<#if a?? || b??>either</#if>`],
  ['比较 > < 不得转义', `<#if (m.avgSalary!0)?number gt 0>high</#if><#if x lt 5>low</#if>`],
  ['style 内插值', `<div style="color:${'${c.color!""}'};"></div>`],
  ['class 内插值', `<div class="a ${'${c.cls!""}'} b"></div>`],
  ['属性内联 if', `<tr <#if x??>data-on</#if>>row</tr>`],
  ['table 内 FTL（注释占位）', `<table><tr><td>h</td></tr><#list rows as r><tr><td>${'${r.name!""}'}</td></tr></#list></table>`],
  ['svg/td 位置 span 占位', `<svg><#list sc.lines as l><circle r="${'${l.r!""}'}"/></#list></svg>`],
  ['注释保留', `<div><!-- 说明 --><#if x??>y</#if></div>`],
  ['嵌套指令 if 内 list', `<#if topMajors??><#list topMajors as m><p>${'${m.majorName!"-"}'}</p></#list></#if>`],
  ['?then 含引号', `<p>${'${a?then("存在风险","结构合理")}'}</p>`],
  ['!"" 默认 + 链式属性', `<p>${'${ai.batchInfo.suggestion!""}'}</p>`],
  ['UTF8 中文内容', `<div class="sec-title">成绩分析</div><#if ai.scoreText??><div>${'${ai.scoreText!""}'}</div></#if>`],
]

let pass = 0
let fail = 0
const failures = []

for (const [name, input] of cases) {
  let oldRoundTrip = null
  let newRoundTrip = null
  let oldErr = null
  let newErr = null
  try {
    const p = protectOld(input)
    oldRoundTrip = restoreOld(p.html, p.map)
  } catch (e) { oldErr = e.message }
  try {
    const p = protectNew(input)
    newRoundTrip = restoreNew(p.html, p.map)
  } catch (e) { newErr = e.message }

  // 判据：两边要么都报错（同语义拒绝），要么往返结果一致
  if (oldErr && newErr) { pass++; continue }
  if (oldErr || newErr) {
    fail++
    failures.push(`${name}: 一侧报错 oldErr=${oldErr} newErr=${newErr}`)
    continue
  }
  if (oldRoundTrip === newRoundTrip) {
    pass++
  } else {
    fail++
    failures.push(`${name}:\n  old: ${oldRoundTrip}\n  new: ${newRoundTrip}`)
  }
}

// ---------- 残留完整性校验（保护后不应残留块级 FTL） ----------
let residualPass = 0
let residualFail = 0
for (const [name, input] of cases) {
  try {
    const p = protectNew(input)
    const residual = p.html.match(/<#|<\/#|<@|<\/@/g)
    if (residual && residual.length > 0) {
      residualFail++
      failures.push(`残留校验 ${name}: 保护后残留 ${residual.length} 处块级 FTL`)
    } else {
      residualPass++
    }
  } catch {
    residualPass++ // 拒绝加载也算正确（宁可阻止）
  }
}

console.log(`\n=== fmProtect 破坏性回归结果 ===`)
console.log(`往返语义一致: ${pass}/${cases.length}`)
console.log(`残留完整性校验: ${residualPass}/${cases.length}`)
console.log(`失败: ${fail}`)
if (failures.length) {
  console.log('\n--- 失败详情 ---')
  failures.forEach(f => console.log('• ' + f))
}
console.log(`\n结果: ${fail === 0 && residualFail === 0 ? 'PASS' : 'FAIL'}`)
process.exit(fail === 0 && residualFail === 0 ? 0 : 1)
