<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { apiFetch } from '@/api/http'
import { useListCacheStore } from '@/stores/listCache'
import GrapesjsCanvas from './components/GrapesjsCanvas.vue'
import BlocksPanel from './components/BlocksPanel.vue'
import VariablesPanel from './components/VariablesPanel.vue'
import DatasourcePanel from './components/DatasourcePanel.vue'
import AgentConfigEditor from '@/components/AgentConfigEditor.vue'
import { protectFreeMarker, restoreFreeMarker } from './lib/fmProtect'
import { E1_TEMPLATE_CSS } from './lib/e1Css'

/**
 * 模板编辑器（Vue 重写版，TASK-2）。
 * 独立路由 /editor-v2/:templateCode 开发调试；阶段⑤回归通过后切到正式路由。
 * 布局：顶栏 + 左侧（块/变量）+ 中间画布 + 右侧（数据源/属性/样式）+ Agent 编排抽屉
 */

const route = useRoute()
const router = useRouter()
const listCache = useListCacheStore()

const templateId = ref<number | null>(null)
const templateName = ref('')
const templateCode = ref('')
const canvasRef = ref<InstanceType<typeof GrapesjsCanvas>>()
const variablesRef = ref<InstanceType<typeof VariablesPanel>>()
const datasourceRef = ref<InstanceType<typeof DatasourcePanel>>()
const editor = ref<any>(null)

// FreeMarker 保护映射
const fmMap = ref<string[]>([])
const dirty = ref(false)

// ============ Agent 编排 ============
const agentDrawer = ref(false)
const agentConfig = ref('')
const savingAgent = ref(false)

// ============ 加载 ============
async function loadTemplate() {
  templateCode.value = route.params.templateCode as string
  try {
    const list = await apiFetch<any>('/api/admin/template/list?size=100')
    const t = (list?.content || []).find((x: any) => x.templateCode === templateCode.value)
    if (!t) { ElMessage.error('模板不存在'); return }
    templateId.value = t.id
    templateName.value = t.templateName || templateCode.value

    const detail = await apiFetch<any>(`/api/admin/template/${t.id}`)
    agentConfig.value = detail?.agentConfig || ''

    // FreeMarker 保护 → 供画布解析
    const raw = detail?.htmlContent || ''
    const protectedHtml = protectFreeMarker(raw)
    fmMap.value = protectedHtml.map
    canvasRef.value?.setContent(protectedHtml.html, detail?.cssContent || '')
  } catch (e: any) {
    ElMessage.error(e?.message || '加载模板失败')
  }
}

// ============ 保存 ============
function onDirty() { dirty.value = true }

async function save() {
  if (!canvasRef.value || templateId.value == null) return
  const { html, css } = canvasRef.value.getFullHtml()
  const restored = restoreFreeMarker(html, fmMap.value)
  const fullHtml = `<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><style>${E1_TEMPLATE_CSS}
${css}</style></head>${restored}</html>`
  try {
    const body = {
      id: templateId.value,
      templateCode: templateCode.value,
      templateName: templateName.value,
      htmlContent: fullHtml,
      cssContent: css,
      agentConfig: agentConfig.value || null,
    }
    await apiFetch('/api/admin/template/save', { method: 'POST', body })
    ElMessage.success('模板已保存')
    dirty.value = false
    listCache.invalidateTemplate()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  }
}

// ============ 预览 ============
const previewDialog = ref(false)
const previewHtml = ref('')
const previewing = ref(false)

async function preview() {
  if (!canvasRef.value) return
  const { html, css } = canvasRef.value.getFullHtml()
  const restored = restoreFreeMarker(html, fmMap.value)
  const fullHtml = `<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><style>${E1_TEMPLATE_CSS}
${css}</style></head>${restored}</html>`
  previewing.value = true
  try {
    const r = await apiFetch<string>('/api/admin/template/preview', {
      method: 'POST',
      body: { htmlContent: fullHtml, agentConfig: agentConfig.value || null },
    })
    previewHtml.value = r || ''
    previewDialog.value = true
  } catch (e: any) {
    ElMessage.error(e?.message || '预览失败')
  } finally {
    previewing.value = false
  }
}

// ============ Agent 编排保存 ============
async function saveAgentConfig() {
  if (templateId.value == null) return
  savingAgent.value = true
  try {
    await apiFetch(`/api/admin/template/${templateId.value}/agent-config`, {
      method: 'POST',
      body: { agentConfig: agentConfig.value },
    })
    ElMessage.success('Agent 编排已保存')
    agentDrawer.value = false
    listCache.invalidateTemplate()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    savingAgent.value = false
  }
}

function onCanvasReady(e: any) {
  editor.value = e
  variablesRef.value?.loadCatalog(templateId.value ?? undefined)
}

function onSelect(c: any) {
  variablesRef.value?.setSectionFilter(c)
  datasourceRef.value?.onSelect(c)
}

function onDeselect() {
  datasourceRef.value?.onDeselect()
}

function back() { router.push('/template') }

onMounted(loadTemplate)
</script>

<template>
  <div class="editor-page">
    <!-- 顶栏 -->
    <div class="editor-header">
      <el-button size="small" text @click="back">
        <el-icon><ArrowLeft /></el-icon> 返回
      </el-button>
      <span class="eh-title">{{ templateName || '模板编辑器' }}</span>
      <span class="eh-status" :class="{ unsaved: dirty }">{{ dirty ? '未保存' : '已保存' }}</span>
      <div class="eh-spacer" />
      <el-button size="small" @click="preview" :loading="previewing">
        <el-icon><View /></el-icon> 预览
      </el-button>
      <el-button size="small" type="primary" plain @click="agentDrawer = true">
        <el-icon><SetUp /></el-icon> Agent 编排
      </el-button>
      <el-button size="small" type="primary" @click="save">
        <el-icon><Check /></el-icon> 保存
      </el-button>
    </div>

    <!-- 三栏布局 -->
    <div class="editor-body">
      <!-- 左侧：块 / 变量 -->
      <div class="sidebar-left">
        <el-tabs class="side-tabs">
          <el-tab-pane label="区块">
            <BlocksPanel />
          </el-tab-pane>
          <el-tab-pane label="变量">
            <VariablesPanel ref="variablesRef" />
          </el-tab-pane>
        </el-tabs>
      </div>

      <!-- 中间：画布 -->
      <div class="canvas-wrap">
        <GrapesjsCanvas
          ref="canvasRef"
          @dirty="onDirty"
          @ready="onCanvasReady"
          @select="onSelect"
        />
      </div>

      <!-- 右侧：数据源 / 属性 / 样式 -->
      <div class="sidebar-right">
        <el-tabs class="side-tabs">
          <el-tab-pane label="数据源">
            <DatasourcePanel ref="datasourceRef" :editor="editor" />
          </el-tab-pane>
          <el-tab-pane label="属性">
            <div id="gjs-traits-panel" class="panel-slot" />
          </el-tab-pane>
          <el-tab-pane label="样式">
            <div id="gjs-styles-panel" class="panel-slot" />
          </el-tab-pane>
        </el-tabs>
      </div>
    </div>

    <!-- 预览弹窗 -->
    <el-dialog v-model="previewDialog" title="模板预览" width="80%" top="4vh">
      <iframe
        v-if="previewHtml"
        :srcdoc="previewHtml"
        style="width: 100%; height: 72vh; border: 1px solid #e5e7eb; border-radius: 6px; background: #fff;"
      />
      <el-empty v-else description="无预览内容" />
    </el-dialog>

    <!-- Agent 编排抽屉 -->
    <el-drawer v-model="agentDrawer" title="Agent 编排配置" size="420px" :append-to-body="true">
      <p class="ad-hint">
        勾选本模板使用的智能体（含新建智能体），配置输出键与降级策略。
      </p>
      <AgentConfigEditor v-model="agentConfig" :template-code="String(templateId ?? '')" />
      <template #footer>
        <el-button @click="agentDrawer = false">取消</el-button>
        <el-button type="primary" :loading="savingAgent" @click="saveAgentConfig">保存编排</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.editor-page { height: 100%; display: flex; flex-direction: column; background: #f1f5f9; }
.editor-header {
  display: flex; align-items: center; gap: 12px; padding: 8px 16px;
  background: #fff; border-bottom: 1px solid #e5e7eb; z-index: 5;
}
.eh-title { font-size: 14px; font-weight: 600; color: #1f2937; }
.eh-status { font-size: 12px; color: #22c55e; }
.eh-status.unsaved { color: #f59e0b; }
.eh-spacer { flex: 1; }
.editor-body { flex: 1; display: flex; min-height: 0; }
.sidebar-left, .sidebar-right { width: 260px; background: #fff; border-right: 1px solid #e5e7eb; display: flex; flex-direction: column; min-height: 0; }
.sidebar-right { border-right: none; border-left: 1px solid #e5e7eb; }
.side-tabs { height: 100%; display: flex; flex-direction: column; }
.side-tabs :deep(.el-tabs__header) { margin-bottom: 0; }
.side-tabs :deep(.el-tabs__content) { flex: 1; overflow: hidden; }
.side-tabs :deep(.el-tab-pane) { height: 100%; }
.canvas-wrap { flex: 1; min-width: 0; background: #eef1f6; }
.panel-slot { height: 100%; overflow: auto; }
.ad-hint { font-size: 12px; color: #94a3b8; margin-bottom: 12px; }
</style>
