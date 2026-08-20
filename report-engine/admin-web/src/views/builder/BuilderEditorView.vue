<script setup lang="ts">
/**
 * 模板编排编辑器（P1A 基座 + P1B 面板/保存）— GrapesJS 画布 + 契约驱动组件栏 + Schema 属性面板 + 409 冲突弹窗。
 *
 * P1A：路由视图 + 画布（GrapesJS Adapter）+ 组件栏（3.1 契约）+ 新建向导 + draft 打开。
 * P1B：右侧 RightPanel（propsSchema 属性 + dataSource 三态绑定 + styleSchema 槽位）+ 保存 409 冲突弹窗 + 软错误列表。
 * P1C：预览/发布/回滚。
 */
import { ref, computed, onMounted, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import grapesCSS from '@/vendor/grapes.min.css?url'
import grapesJS from '@/vendor/grapes.min.js?url'
import blocksBasicJS from '@/vendor/grapesjs-blocks-basic.min.js?url'
import {
  fetchComponents, fetchAgents, getDraft, getTemplate, saveTemplate,
  type ComponentGroup, type ComponentContract,
} from '@/api/builder'
import { contractToBlocks, treeToGjs, gjsToTree, parseTree, nanoid12, type AtbNode } from './lib/adapter'
import RightPanel from './components/RightPanel.vue'
import PreviewDialog from './components/PreviewDialog.vue'
import PublishDialog from './components/PublishDialog.vue'
import VersionDialog from './components/VersionDialog.vue'

declare global {
  interface Window { grapesjs: any; grapesjsBlocksBasic: any }
}

const route = useRoute()
const templateCode = String(route.params.templateCode || '')
const templateName = ref(String(route.query.name || templateCode))

const groups = ref<ComponentGroup[]>([])
const agents = ref<any[]>([])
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
    await loadScript(blocksBasicJS)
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
    blockManager: { appendTo: '#atb-blocks-host', blocks: contractToBlocks(groups.value) },
    styleManager: false,
    panels: { defaults: [] },
    canvas: {
      styles: [grapesCSS],
      scripts: [],
    },
    assetManager: false,
    // 组件模型：ATB 节点用 div + data-atb-* 属性
    domComponents: { defaultType: 'default' },
  })

  // 加载已保存草稿：必须等 GrapesJS 画布 iframe 就绪（load 事件）——过早 setComponents 会被画布重建静默丢弃
  editor.on('load', async () => {
    try {
      await loadDraft()
    } finally {
      loading.value = false
    }
  })
  editor.on('component:update', () => markDirty())
  editor.on('component:add', () => markDirty())
  editor.on('component:remove', () => markDirty())
  editor.on('component:selected', (c: any) => onSelect(c))
  editor.on('component:styleUpdate', () => markDirty())
}

async function loadDraft() {
  if (!templateCode) return
  try {
    const draft = await getDraft(templateCode)
    currentRevision.value = draft.revision
    currentVersion.value = draft.baseVersion
    const root = parseTree(draft.content)
    editor.setComponents(treeToGjs(root))
  } catch {
    // 模板不存在或未保存草稿：留空画布（新建场景）
  }
}

function markDirty() {
  lastSave.value = ''
}

// ========== 组件栏交互：点击加入画布 ==========

function addComponent(contract: any) {
  const node: AtbNode = {
    id: nanoid12(),
    componentCode: contract.componentCode,
    props: contract.defaultProps ? { ...contract.defaultProps } : {},
  }
  // 插入到选中容器（若选中了带 data-atb-code 的容器组件），否则 append 到画布根
  const selected = editor.getSelected()
  const target = selected && selected.get('attributes')?.['data-atb-code'] ? selected : editor.getWrapper()
  target.append({ tagName: 'div', attributes: buildAttrs(node) })
}

function buildAttrs(node: AtbNode): Record<string, string> {
  const attrs: Record<string, string> = {
    'data-atb-id': node.id,
    'data-atb-code': node.componentCode,
  }
  if (node.props && Object.keys(node.props).length > 0) attrs['data-atb-props'] = JSON.stringify(node.props)
  if (node.dataSource) attrs['data-atb-ds'] = JSON.stringify(node.dataSource)
  if (node.style && Object.keys(node.style).length > 0) attrs['data-atb-style'] = JSON.stringify(node.style)
  return attrs
}

// ========== 保存（P1A 最小闭环：调 #2，revision=0 或当前草稿 revision） ==========

const currentRevision = ref(0)

async function save() {
  if (!templateCode || !editor) return
  saving.value = true
  try {
    const tree = gjsToTree(editor)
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
    const [compRes, agentRes] = await Promise.all([fetchComponents(), fetchAgents()])
    groups.value = compRes.groups
    agents.value = agentRes.agents
    await nextTick()
    await initEditor()
  } catch (e: any) {
    errorMsg.value = e?.message || '初始化失败'
    loading.value = false
  }
})
</script>

<template>
  <div class="atb-editor">
    <!-- 顶部操作栏 -->
    <div class="atb-toolbar">
      <el-breadcrumb separator="/">
        <el-breadcrumb-item :to="{ path: '/builder' }">模板编排</el-breadcrumb-item>
        <el-breadcrumb-item>{{ templateName }}</el-breadcrumb-item>
      </el-breadcrumb>
      <div class="atb-toolbar__right">
        <span v-if="lastSave" class="atb-toolbar__status">{{ lastSave }}</span>
        <el-tag v-if="currentVersion" size="small" type="info">当前 {{ currentVersion }}</el-tag>
        <el-button @click="versionOpen = true">版本</el-button>
        <el-button @click="previewOpen = true">预览</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
        <el-button type="success" @click="publishOpen = true">发布</el-button>
      </div>
    </div>

    <div class="atb-editor__body">
      <!-- 左侧组件栏（3.1 契约驱动，分组渲染） -->
      <aside class="atb-sidebar">
        <template v-for="g in groups" :key="g.category">
          <div class="atb-sidebar__group">{{ g.name }}</div>
          <div
            v-for="c in g.components"
            :key="c.componentCode"
            class="atb-sidebar__block"
            @click="addComponent(c)"
          >
            <div class="atb-sidebar__block-name">{{ c.name }}</div>
            <div class="atb-sidebar__block-desc">{{ c.description }}</div>
          </div>
        </template>
      </aside>

      <!-- 中间画布 -->
      <main class="atb-canvas">
        <div v-if="loading" class="atb-canvas__loading">加载中...</div>
        <div v-else-if="errorMsg" class="atb-canvas__error">{{ errorMsg }}</div>
        <div ref="canvasEl" class="atb-canvas__host" />
        <!-- 软错误列表（标红可存） -->
        <div v-if="issues.length > 0" class="atb-canvas__issues">
          <div v-for="(i, idx) in issues" :key="idx" class="atb-canvas__issue" :class="`is-${i.level.toLowerCase()}`">
            [{{ i.level }}] {{ i.code }} — {{ i.message }}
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
      />
    </div>

    <!-- P1C 对话框 -->
    <PreviewDialog
      :open="previewOpen"
      :editor="editor"
      :template-code="templateCode"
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
  padding: 8px;
  flex-shrink: 0;
}
.atb-sidebar__group {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin: 10px 4px 6px;
}
.atb-sidebar__block {
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  padding: 8px 10px;
  margin-bottom: 6px;
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.atb-sidebar__block:hover {
  border-color: var(--el-color-primary);
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.08);
}
.atb-sidebar__block-name {
  font-size: 13px;
  font-weight: 500;
}
.atb-sidebar__block-desc {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.atb-canvas {
  flex: 1;
  min-width: 0;
  position: relative;
}
.atb-canvas__host {
  height: 100%;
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
</style>
