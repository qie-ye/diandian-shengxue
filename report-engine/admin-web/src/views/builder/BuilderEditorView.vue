<script setup lang="ts">
/**
 * 模板编排编辑器（P1A 基座 + P1B 面板/保存）— GrapesJS 画布 + 契约驱动组件栏 + Schema 属性面板 + 409 冲突弹窗。
 *
 * P1A：路由视图 + 画布（GrapesJS Adapter）+ 组件栏（3.1 契约 → GrapesJS block 拖拽）+ 新建向导 + draft 打开。
 * P1B：右侧 RightPanel（propsSchema 属性 + dataSource 三态绑定 + styleSchema 槽位）+ 保存 409 冲突弹窗 + 软错误列表。
 * P1C：预览/发布/回滚。
 */
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import grapesCSS from '@/vendor/grapes.min.css?url'
import grapesJS from '@/vendor/grapes.min.js?url'
import {
  fetchComponents, fetchAgents, fetchThemes, getDraft, getTemplate, saveTemplate, validateTemplate,
  type ComponentGroup, type ComponentContract, type AtbTheme,
} from '@/api/builder'
import { contractToBlocks, treeToGjs, gjsToTree, parseTree, nanoid12, badgeNode } from './lib/adapter'
import RightPanel from './components/RightPanel.vue'
import PreviewDialog from './components/PreviewDialog.vue'
import PublishDialog from './components/PublishDialog.vue'
import VersionDialog from './components/VersionDialog.vue'

declare global {
  interface Window { grapesjs: any }
}

const route = useRoute()
const templateCode = String(route.params.templateCode || '')
const templateName = ref(String(route.query.name || templateCode))

const groups = ref<ComponentGroup[]>([])
const agents = ref<any[]>([])
const themes = ref<AtbTheme[]>([])
const themeId = ref('')
const loading = ref(true)
const errorMsg = ref('')
const saving = ref(false)
const lastSave = ref('')

const canvasEl = ref<HTMLElement>()
let editor: any = null

// ---- P1B：选中组件 + 右侧面板 ----
const selectedId = ref<string | null>(null)
const selectedContract = ref<ComponentContract | null>(null)
const issues = ref<{ level: string; nodeId?: string | null; code: string; message: string }[]>([])

// ---- P1C：预览/发布/版本对话框 ----
const previewOpen = ref(false)
const publishOpen = ref(false)
const versionOpen = ref(false)
const currentVersion = ref('v1.0')

function onPublished() {
  // 发布成功：刷新当前版本显示
  getTemplate(templateCode).then((t) => {
    currentVersion.value = t.version
    lastSave.value = ''
  }).catch(() => {})
}

/** 全量组件契约索引（componentCode → contract） */
const contractIndex = computed<Record<string, ComponentContract>>(() => {
  const idx: Record<string, ComponentContract> = {}
  for (const g of groups.value) for (const c of g.components) idx[c.componentCode] = c
  return idx
})

/** componentCode → 中文名（画布占位标签用，来自契约接口） */
const nameIndex = computed<Record<string, string>>(() => {
  const idx: Record<string, string> = {}
  for (const g of groups.value) for (const c of g.components) idx[c.componentCode] = c.name
  return idx
})

/** 容器组件 code 集合（非容器 droppable=false，画布源头禁止非法嵌套） */
const containerCodes = computed<Set<string>>(() => {
  const s = new Set<string>()
  for (const g of groups.value) for (const c of g.components) if (c.container) s.add(c.componentCode)
  return s
})

function findContract(code: string): ComponentContract | null {
  return contractIndex.value[code] || null
}

/** 画布选中事件 → 右侧面板 */
function onSelect(component: any) {
  if (!component) {
    selectedId.value = null
    selectedContract.value = null
    return
  }
  const attrs = component.get('attributes') || {}
  const code = attrs['data-atb-code']
  selectedId.value = attrs['data-atb-id'] || null
  selectedContract.value = code ? findContract(code) : null
}

// ========== 节点 id 唯一性与占位清理（component:add 兜底） ==========

/** 递归收集树上全部 data-atb-id（排除 exclude 自身） */
function collectIds(comp: any, exclude: any, acc: Set<string>): Set<string> {
  if (!comp) return acc
  if (comp !== exclude) {
    const attrs = comp.get?.('attributes') || {}
    if (attrs['data-atb-id']) acc.add(attrs['data-atb-id'])
  }
  comp.components?.()?.each?.((child: any) => collectIds(child, exclude, acc))
  return acc
}

/**
 * 保证 ATB 节点 data-atb-id 全局唯一（Schema §8.2 硬校验，撞 id 会被服务端 11007 拒存）。
 * block content 静态复用 / 复制粘贴都会携带重复 id，此处在 component:add 时碰撞检测兜底重发；
 * loadDraft 载入的唯一 id 不受影响（无碰撞不重发）。
 */
function ensureUniqueId(component: any) {
  if (!component || !editor) return
  const attrs = component.get('attributes') || {}
  if (!attrs['data-atb-code']) return
  const existing = collectIds(editor.getWrapper(), component, new Set())
  if (!attrs['data-atb-id'] || existing.has(attrs['data-atb-id'])) {
    component.addAttributes({ 'data-atb-id': nanoid12() })
  }
}

/** 容器内出现真实子组件后移除占位子节点（避免占位长期残留画布；占位不进树 JSON） */
function cleanupPlaceholders(component: any) {
  const parent = component?.parent?.()
  if (!parent) return
  const parentAttrs = parent.get('attributes') || {}
  if (!parentAttrs['data-atb-code']) return
  const comps = parent.components()
  const hasReal = comps.filter((c: any) => (c.get('attributes') || {})['data-atb-code']).length > 0
  if (!hasReal) return
  // 先收集再统一删除：each 遍历中直接 remove 会使集合缩短、下一次迭代越界
  const phs: any[] = []
  comps.each((c: any) => {
    if ((c.get('attributes') || {})['data-atb-ph']) phs.push(c)
  })
  phs.forEach((c: any) => c.remove())
}

// ========== T12 / P1B：绑定徽标同步（画布 dataSource 绑定 badge） ==========

/**
 * 节点 data-atb-ds 变化时同步画布徽标（新增/更新/移除）。
 * 徽标 = 独立子节点（data-atb-badge，无 data-atb-code → 不进树 JSON）。
 */
function syncBadge(component: any) {
  if (!component || !editor) return
  const attrs = component.get('attributes') || {}
  if (!attrs['data-atb-code']) return
  let ds: any = null
  const raw = attrs['data-atb-ds']
  if (raw) {
    try {
      ds = JSON.parse(raw)
    } catch {
      ds = null
    }
  }
  const active = ds && ds.type && ds.type !== 'none'
  const existing = component.components().filter((c: any) => (c.get('attributes') || {})['data-atb-badge'])
  if (!active) {
    existing.forEach((c: any) => c.remove())
    return
  }
  const def = badgeNode(ds) as any
  if (!def) return
  if (existing.length > 0) {
    existing[0].set('content', def.content)
    existing[0].setAttributes({ 'data-atb-badge': ds.type })
    existing[0].setStyle(def.style)
  } else {
    component.components().add(def, { at: 0 })
  }
}

// ========== T12 / P1B：编辑中实时校验预跑（#10 validate 防抖） ==========

let validateTimer: ReturnType<typeof setTimeout> | null = null

function scheduleValidate() {
  if (!templateCode || !editor || loading.value) return
  if (validateTimer) clearTimeout(validateTimer)
  validateTimer = setTimeout(() => {
    void runValidate()
  }, 1000)
}

async function runValidate() {
  if (!templateCode || !editor || loading.value) return
  try {
    const tree = gjsToTree(editor, themeId.value || undefined)
    const report = await validateTemplate({ templateCode, content: tree })
    issues.value = report.issues || []
  } catch {
    // 校验接口暂不可用：保留上次结果，不打扰编辑
  }
}

// ========== T12 / P1B：软错误标红列表 nodeId 定位跳转 ==========

function jumpToNode(nodeId?: string | null) {
  if (!nodeId || !editor) return
  // 画布节点位于 .atb-canvas__host 内 iframe 的 contentDocument 中；
  // editor.getCanvas().getBody() 在部分版本查不到 ATB 节点，直接用 iframe 文档定位（与用户点击同一 DOM）
  let el: HTMLElement | null = null
  try {
    const frame = document.querySelector('.atb-canvas__host iframe') as HTMLIFrameElement | null
    el = (frame?.contentDocument?.querySelector(`[data-atb-id="${nodeId}"]`) as HTMLElement) || null
  } catch {
    /* 画布未就绪 */
  }
  if (!el) return
  try {
    el.scrollIntoView({ behavior: 'smooth', block: 'center' })
  } catch {
    /* 忽略滚动异常 */
  }
  // 用 DOM 鼠标事件模拟真实点击 → 走 GrapesJS 原生选中路径（与用户点击同路径，兼容性最稳）
  try {
    const r = el.getBoundingClientRect()
    const x = r.left + r.width / 2
    const y = r.top + r.height / 2
    const w: any = el.ownerDocument?.defaultView || window
    const opts = { bubbles: true, cancelable: true, composed: true, view: w, clientX: x, clientY: y, button: 0 }
    el.dispatchEvent(new w.MouseEvent('pointerdown', opts))
    el.dispatchEvent(new w.MouseEvent('mousedown', opts))
    el.dispatchEvent(new w.MouseEvent('mouseup', opts))
    el.dispatchEvent(new w.MouseEvent('click', opts))
  } catch {
    /* 事件派发异常忽略 */
  }
}

// ========== T12 / P1B：agent 下拉实时刷新（新建智能体无刷新可见） ==========

async function refreshAgents() {
  try {
    const res = await fetchAgents()
    agents.value = res.agents
  } catch {
    /* 刷新失败忽略，保留下拉现状 */
  }
}

// ========== GrapesJS 加载与初始化 ==========

function loadScript(src: string): Promise<void> {
  return new Promise((resolve, reject) => {
    const s = document.createElement('script')
    s.src = src
    s.onload = () => resolve()
    s.onerror = () => reject(new Error('加载失败: ' + src))
    document.head.appendChild(s)
  })
}

async function initEditor() {
  try {
    await loadScript(grapesJS)
  } catch (e: any) {
    errorMsg.value = e.message || 'GrapesJS 加载失败'
    loading.value = false
    return
  }

  editor = window.grapesjs.init({
    container: canvasEl.value,
    height: '100%',
    storageManager: false,
    avoidInlineStyle: false,
    // 组件栏：GrapesJS 原生 block 面板挂到左侧 #atb-blocks-host（拖拽源；blocks 在 init 后注册）
    blockManager: { appendTo: '#atb-blocks-host', blocks: [] },
    // 图层管理器：树结构视图 + 拖拽调层级（挂到左栏"图层"tab）
    layerManager: { appendTo: '#atb-layers-host' },
    styleManager: false,
    panels: { defaults: [] },
    // 画布宽度对齐移动端报告产物宽度（树根 page.props.width=750），编辑即所见移动端比例
    deviceManager: { devices: [{ name: '手机报告', width: '750px' }] },
    canvas: {
      styles: [grapesCSS],
      scripts: [],
    },
    assetManager: false,
    // 组件模型：ATB 节点用 div + data-atb-* 属性
    domComponents: { defaultType: 'default' },
  })

  // 注册组件 blocks：init 后 BlockManager.add（与旧编辑器同款已验证模式；分组顺序=契约返回顺序 layout→basic→business→agent）
  const bm = editor.BlockManager
  for (const b of contractToBlocks(groups.value) as any[]) {
    bm.add(b.id, { label: b.label, category: b.category, media: b.media, content: b.content, select: true, activate: true })
  }

  // 加载已保存草稿：必须等 GrapesJS 画布 iframe 就绪（load 事件）——过早 setComponents 会被画布重建静默丢弃
  editor.on('load', async () => {
    try {
      await loadDraft()
    } finally {
      loading.value = false
      scheduleValidate()
      // 画布 setComponents 后仍有 badge 同步/占位清理等延迟变更，首次校验可能跑到未稳定树
      // （拿到 0 issue 且无后续变更触发再校验）——延迟再校验一次，确保初始 issue 反映稳定后的树
      if (validateTimer) clearTimeout(validateTimer)
      validateTimer = setTimeout(() => {
        void runValidate()
      }, 2500)
    }
  })
  editor.on('component:update', (c: any) => { syncBadge(c); markDirty() })
  editor.on('component:add', (c: any) => { ensureUniqueId(c); cleanupPlaceholders(c); markDirty() })
  editor.on('component:remove', () => markDirty())
  editor.on('component:selected', (c: any) => onSelect(c))
  editor.on('component:deselected', () => onSelect(null))
  editor.on('component:styleUpdate', () => markDirty())
}

async function loadDraft() {
  if (!templateCode) return
  try {
    const draft = await getDraft(templateCode)
    currentRevision.value = draft.revision
    currentVersion.value = draft.baseVersion
    const root = parseTree(draft.content)
    themeId.value = root?.props?.themeId ? String(root.props.themeId) : ''
    editor.setComponents(treeToGjs(root, nameIndex.value, containerCodes.value))
  } catch {
    // 模板不存在或未保存草稿：留空画布（新建场景）
  }
}

function markDirty() {
  lastSave.value = ''
  scheduleValidate()
}

// ========== 保存（P1A 最小闭环：调 #2，revision=0 或当前草稿 revision） ==========

const currentRevision = ref(0)

async function save() {
  if (!templateCode || !editor) return
  saving.value = true
  try {
    const tree = gjsToTree(editor, themeId.value || undefined)
    const result = await saveTemplate({ templateCode, content: tree, revision: currentRevision.value })
    currentRevision.value = result.revision
    lastSave.value = `已保存 ${result.baseVersion} 草稿（rev ${result.revision}）`
    const hard = result.validation.issues?.filter((i) => i.level === 'HARD')
    const soft = result.validation.issues?.filter((i) => i.level === 'SOFT')
    issues.value = result.validation.issues || []
    if (hard && hard.length > 0) {
      ElMessage.warning(`保存成功但存在硬错误：${hard[0].message}`)
    } else if (soft && soft.length > 0) {
      ElMessage.warning(`已保存（标红可存）：${soft.length} 个软错误待修正`)
    } else {
      ElMessage.success('保存成功')
    }
  } catch (e: any) {
    if (e?.detail?.currentRevision !== undefined) {
      // 409 冲突弹窗（P1B）：展示冲突详情，确认后以最新 revision 为基重存（无强制覆盖）
      const detail = e.detail as { currentRevision?: number; updatedBy?: string; updatedAt?: number }
      try {
        await ElMessageBox.confirm(
          `草稿已被他人更新（rev ${detail.currentRevision}，更新人 ${detail.updatedBy || '-'}）。基于最新版本重新保存？`,
          '版本冲突',
          { confirmButtonText: '重新保存', cancelButtonText: '取消', type: 'warning' },
        )
      } catch {
        return // 用户取消：保留本地草稿，不覆盖
      }
      currentRevision.value = Number(detail.currentRevision)
      await save()
    } else {
      ElMessage.error(e?.message || '保存失败')
    }
  } finally {
    saving.value = false
  }
}

// ========== 生命周期 ==========

onMounted(async () => {
  try {
    const [compRes, agentRes, themeRes] = await Promise.all([fetchComponents(), fetchAgents(), fetchThemes()])
    groups.value = compRes.groups
    agents.value = agentRes.agents
    themes.value = themeRes
    await nextTick()
    await initEditor()
  } catch (e: any) {
    errorMsg.value = e?.message || '初始化失败'
    loading.value = false
  }
})

onBeforeUnmount(() => {
  // 销毁编辑器实例（含画布 iframe），避免路由切换后实例/监听残留
  if (validateTimer) clearTimeout(validateTimer)
  editor?.destroy?.()
  editor = null
})
</script>

<template>
  <div class="atb-editor">
    <!-- GrapesJS 编辑器 UI 样式必须加载到主文档（canvas.styles 只注入画布 iframe），否则画布/面板塌陷 -->
    <link rel="stylesheet" :href="grapesCSS" />

    <!-- 顶部操作栏 -->
    <div class="atb-toolbar">
      <el-breadcrumb separator="/">
        <el-breadcrumb-item :to="{ path: '/builder' }">模板编排</el-breadcrumb-item>
        <el-breadcrumb-item>{{ templateName }}</el-breadcrumb-item>
      </el-breadcrumb>
      <div class="atb-toolbar__right">
        <span v-if="lastSave" class="atb-toolbar__status">{{ lastSave }}</span>
        <el-tag v-if="currentVersion" size="small" type="info">当前 {{ currentVersion }}</el-tag>
        <el-select v-model="themeId" placeholder="页面主题" clearable size="small" style="width: 128px">
          <el-option v-for="t in themes" :key="t.id" :label="t.name" :value="String(t.id)" />
        </el-select>
        <el-button @click="versionOpen = true">版本</el-button>
        <el-button @click="previewOpen = true">预览</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
        <el-button type="success" @click="publishOpen = true">发布</el-button>
      </div>
    </div>

    <div class="atb-editor__body">
      <!-- 左侧栏：组件（GrapesJS 原生 block 拖拽源）+ 图层（树结构/层级拖拽） -->
      <aside class="atb-sidebar">
        <el-tabs class="atb-sidebar__tabs">
          <el-tab-pane label="组件">
            <div id="atb-blocks-host" />
          </el-tab-pane>
          <el-tab-pane label="图层">
            <div id="atb-layers-host" />
          </el-tab-pane>
        </el-tabs>
      </aside>

      <!-- 中间画布 -->
      <main class="atb-canvas">
        <div v-if="loading" class="atb-canvas__loading">加载中...</div>
        <div v-else-if="errorMsg" class="atb-canvas__error">{{ errorMsg }}</div>
        <div ref="canvasEl" class="atb-canvas__host" />
        <!-- 软错误列表（标红可存；nodeId 定位跳转） -->
        <div v-if="issues.length > 0" class="atb-canvas__issues">
          <div
            v-for="(i, idx) in issues"
            :key="idx"
            class="atb-canvas__issue"
            :class="[`is-${i.level.toLowerCase()}`, { 'is-jumpable': !!i.nodeId }]"
            @click="jumpToNode(i.nodeId)"
          >
            [{{ i.level }}] {{ i.code }} — {{ i.message }}<span v-if="i.nodeId" class="atb-canvas__issue-jump">↪ 定位</span>
          </div>
        </div>
      </main>

      <!-- 右侧面板（P1B：属性 + 数据绑定 + 样式） -->
      <RightPanel
        :editor="editor"
        :selected-id="selectedId"
        :contract="selectedContract"
        :agents="agents"
        @changed="markDirty"
        @refresh-agents="refreshAgents"
      />
    </div>

    <!-- P1C 对话框 -->
    <PreviewDialog
      :open="previewOpen"
      :editor="editor"
      :template-code="templateCode"
      :theme-id="themeId"
      @close="previewOpen = false"
    />
    <PublishDialog
      :open="publishOpen"
      :template-code="templateCode"
      :base-version="currentVersion"
      :revision="currentRevision"
      @close="publishOpen = false"
      @published="onPublished"
    />
    <VersionDialog
      :open="versionOpen"
      :template-code="templateCode"
      :current-version="currentVersion"
      @close="versionOpen = false"
      @changed="onPublished"
    />
  </div>
</template>

<style scoped>
.atb-editor {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 60px);
}
.atb-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 16px;
  border-bottom: 1px solid var(--el-border-color-light);
}
.atb-toolbar__right {
  display: flex;
  align-items: center;
  gap: 12px;
}
.atb-toolbar__status {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.atb-editor__body {
  display: flex;
  flex: 1;
  min-height: 0;
}
.atb-sidebar {
  width: 240px;
  overflow-y: auto;
  border-right: 1px solid var(--el-border-color-light);
  flex-shrink: 0;
}
.atb-sidebar__tabs :deep(.el-tabs__header) {
  margin-bottom: 0;
}
.atb-sidebar__tabs :deep(.el-tabs__nav-wrap::after) {
  height: 1px;
}
.atb-sidebar__tabs :deep(.el-tab-pane) {
  padding: 0;
}
/* 图层管理器：行高/字号适配 + 层级缩进（GrapesJS 自带缩进，这里只调密度） */
.atb-sidebar :deep(.gjs-layer-title) {
  padding: 4px 6px;
  font-size: 13px;
}
.atb-sidebar :deep(.gjs-layer-count) {
  display: none;
}
/* 组件栏（GrapesJS 动态插入，需 :deep 覆盖）：分类标题 + block 卡片化（缩略图 + 名称横排） */
.atb-sidebar :deep(.gjs-blocks-cs) {
  padding: 8px;
}
.atb-sidebar :deep(.gjs-block-category-title) {
  font-weight: 600;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  letter-spacing: 0.5px;
  padding: 10px 4px 6px;
  background: transparent;
  border: none;
}
.atb-sidebar :deep(.gjs-block) {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  margin-bottom: 6px;
  padding: 8px 10px;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  background: var(--el-bg-color);
  box-shadow: none;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.atb-sidebar :deep(.gjs-block:hover) {
  border-color: var(--el-color-primary);
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.08);
}
.atb-sidebar :deep(.gjs-block__media) {
  color: var(--el-text-color-secondary);
  flex-shrink: 0;
  min-width: 44px;
  padding: 0;
  border: none;
  background: transparent;
  display: flex;
  align-items: center;
}
.atb-sidebar :deep(.gjs-block:hover .gjs-block__media) {
  color: var(--el-color-primary);
}
.atb-sidebar :deep(.gjs-block-label) {
  font-size: 13px;
  line-height: 1.4;
  color: var(--el-text-color-regular);
  padding: 0;
}
.atb-canvas {
  flex: 1;
  min-width: 0;
  position: relative;
  display: flex;
  flex-direction: column;
}
.atb-canvas__host {
  flex: 1;
  min-height: 0;
}
.atb-canvas__loading,
.atb-canvas__error {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  color: var(--el-text-color-secondary);
}
.atb-canvas__issues {
  position: absolute;
  left: 12px;
  bottom: 12px;
  max-width: 60%;
  background: var(--el-bg-color-overlay);
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  padding: 8px 10px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
  font-size: 12px;
  z-index: 10;
}
.atb-canvas__issue {
  margin-bottom: 2px;
  color: var(--el-text-color-regular);
}
.atb-canvas__issue.is-soft {
  color: var(--el-color-warning);
}
.atb-canvas__issue.is-hard {
  color: var(--el-color-danger);
}
.atb-canvas__issue.is-jumpable {
  cursor: pointer;
}
.atb-canvas__issue.is-jumpable:hover {
  text-decoration: underline;
}
.atb-canvas__issue-jump {
  margin-left: 4px;
  color: var(--el-color-primary);
  font-size: 11px;
}
</style>
