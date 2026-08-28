<script setup lang="ts">
import { ref, defineAsyncComponent } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { apiFetch } from '@/api/http'
import { useListCacheStore } from '@/stores/listCache'
import GrapesjsCanvas from './components/GrapesjsCanvas.vue'
import BlocksPanel from './components/BlocksPanel.vue'
import VariablesPanel from './components/VariablesPanel.vue'
import DatasourcePanel from './components/DatasourcePanel.vue'
import PublishDialog from './components/PublishDialog.vue'
import AgentConfigEditor from '@/components/AgentConfigEditor.vue'
import { useTemplateSave } from './composables/useTemplateSave'
import { useAgentConfig } from './composables/useAgentConfig'

// Monaco 体积大（数 MB），懒加载：首次点「源码」时才加载，避免拖慢编辑器首屏（刷新转圈）
const CodeEditorDialog = defineAsyncComponent(() => import('./components/CodeEditorDialog.vue'))

/**
 * 模板编辑器（Vue 重写版，TASK-2 阶段③）。
 * 独立路由 /editor-v2/:templateCode 开发调试；阶段⑤回归通过后切到正式路由。
 * 布局：顶栏 + 左侧（块/变量）+ 中间画布 + 右侧（数据源/属性/样式）+ 发布 + Agent 编排抽屉
 */

const route = useRoute()
const router = useRouter()
const listCache = useListCacheStore()

const templateId = ref<number | null>(null)
const templateName = ref('')
const templateCode = ref('')
const templateStatus = ref(0)
const canvasRef = ref<InstanceType<typeof GrapesjsCanvas>>()
const variablesRef = ref<InstanceType<typeof VariablesPanel>>()
const datasourceRef = ref<InstanceType<typeof DatasourcePanel>>()
const editor = ref<any>(null)

const { dirty, saving, loadIntoEditor, save, preview, previewPdf, markDirty, exportFullHtml, applySourceHtml } = useTemplateSave()
const { agentConfig, savingAgent, drawerVisible: agentDrawer, load: loadAgent, save: saveAgent } = useAgentConfig()

// ============ 加载 ============
async function loadTemplate() {
  templateCode.value = route.params.templateCode as string
  try {
    const list = await apiFetch<any>('/api/admin/template/list?size=100')
    const t = (list?.content || []).find((x: any) => x.templateCode === templateCode.value)
    if (!t) { ElMessage.error('模板不存在'); return }
    templateId.value = t.id
    templateName.value = t.templateName || templateCode.value
    templateStatus.value = t.status ?? 0

    const detail = await apiFetch<any>(`/api/admin/template/${t.id}`)
    // agentConfig 复用同一次 detail 响应，避免重复请求同一接口
    await loadAgent(t.id, detail?.agentConfig || '')
    loadIntoEditor(editor.value, detail?.htmlContent || '', detail?.cssContent || '')
    // 程序化加载不视为"未保存"（GrapesJS setComponents 会触发 changesCount）
    dirty.value = false
  } catch (e: any) {
    ElMessage.error(e?.message || '加载模板失败')
  }
}

// ============ 保存 / 预览 ============
async function handleSave() {
  if (!editor.value || templateId.value == null) return
  const ok = await save(editor.value, {
    id: templateId.value, templateCode: templateCode.value, templateName: templateName.value,
  }, agentConfig.value)
  if (ok) listCache.invalidateTemplate()
}

const previewDialog = ref(false)
const previewHtml = ref('')
const previewing = ref(false)

async function handlePreview() {
  if (!editor.value) return
  previewing.value = true
  try {
    const r = await preview(editor.value, null, agentConfig.value)
    previewHtml.value = r || ''
    previewDialog.value = true
  } finally {
    previewing.value = false
  }
}

// ============ PDF 预览（TASK-PDF-08） ============
const pdfPreviewDialog = ref(false)
const pdfPreviewUrl = ref('')
const pdfPreviewing = ref(false)

async function handlePdfPreview() {
  if (!editor.value) return
  pdfPreviewing.value = true
  try {
    const blob = await previewPdf(editor.value, null, agentConfig.value)
    if (!blob) return
    if (pdfPreviewUrl.value) URL.revokeObjectURL(pdfPreviewUrl.value)
    pdfPreviewUrl.value = URL.createObjectURL(blob)
    pdfPreviewDialog.value = true
  } finally {
    pdfPreviewing.value = false
  }
}

function closePdfPreview() {
  pdfPreviewDialog.value = false
  if (pdfPreviewUrl.value) {
    URL.revokeObjectURL(pdfPreviewUrl.value)
    pdfPreviewUrl.value = ''
  }
}

// ============ 源码编辑（Monaco） ============
const codeDialog = ref(false)
const codeHtml = ref('')

function openCodeEditor() {
  if (!editor.value) return
  const { fullHtml } = exportFullHtml(editor.value)
  codeHtml.value = fullHtml
  codeDialog.value = true
}

function applyCode(html: string) {
  applySourceHtml(editor.value, html)
  ElMessage.success('源码已应用，请保存')
}

// ============ 发布 ============
const publishDialog = ref(false)

async function onPublished() {
  listCache.invalidateTemplate()
  const list = await apiFetch<any>('/api/admin/template/list?size=100')
  const t = (list?.content || []).find((x: any) => x.templateCode === templateCode.value)
  if (t) templateStatus.value = t.status ?? 0
}

// ============ Agent 编排保存 ============
async function handleSaveAgent() {
  const ok = await saveAgent(templateId.value)
  if (ok) listCache.invalidateTemplate()
}

// ============ 画布事件 ============
function onCanvasReady(e: any) {
  editor.value = e
  // 画布就绪后加载模板内容（GrapesJS 需要容器挂载后再 setComponents），随后再拉变量目录
  loadTemplate().then(() => {
    variablesRef.value?.loadCatalog(templateId.value ?? undefined)
  })
}

function onSelect(c: any) {
  variablesRef.value?.setSectionFilter(c)
  datasourceRef.value?.onSelect(c)
}

function back() { router.push('/template') }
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
      <el-button size="small" @click="openCodeEditor">
        <el-icon><Document /></el-icon> 源码
      </el-button>
      <el-button size="small" @click="handlePreview" :loading="previewing">
        <el-icon><View /></el-icon> 预览
      </el-button>
      <el-button size="small" @click="handlePdfPreview" :loading="pdfPreviewing">
        <el-icon><Document /></el-icon> PDF 预览
      </el-button>
      <el-button size="small" type="primary" plain @click="agentDrawer = true">
        <el-icon><SetUp /></el-icon> Agent 编排
      </el-button>
      <el-button size="small" type="success" plain @click="publishDialog = true">
        <el-icon><Promotion /></el-icon> 发布
      </el-button>
      <el-button size="small" type="primary" :loading="saving" @click="handleSave">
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
          @dirty="markDirty"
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

    <!-- PDF 预览弹窗（TASK-PDF-08：同一渲染链路出 PDF，非第二套模板） -->
    <el-dialog v-model="pdfPreviewDialog" title="PDF 预览" width="80%" top="4vh" @closed="closePdfPreview">
      <iframe
        v-if="pdfPreviewUrl"
        :src="pdfPreviewUrl"
        style="width: 100%; height: 72vh; border: 1px solid #e5e7eb; border-radius: 6px; background: #fff;"
      />
      <el-empty v-else description="PDF 生成中..." />
    </el-dialog>

    <!-- 源码编辑（v-if：首次点「源码」才挂载并加载 Monaco chunk） -->
    <CodeEditorDialog v-if="codeDialog" v-model="codeDialog" :html="codeHtml" @apply="applyCode" />

    <!-- Agent 编排抽屉 -->
    <el-drawer v-model="agentDrawer" title="Agent 编排配置" size="420px" :append-to-body="true">
      <p class="ad-hint">
        勾选本模板使用的智能体（含新建智能体），配置输出键与降级策略。
      </p>
      <AgentConfigEditor v-model="agentConfig" :template-code="String(templateId ?? '')" />
      <template #footer>
        <el-button @click="agentDrawer = false">取消</el-button>
        <el-button type="primary" :loading="savingAgent" @click="handleSaveAgent">保存编排</el-button>
      </template>
    </el-drawer>

    <!-- 发布弹窗 -->
    <PublishDialog
      v-model="publishDialog"
      :template-id="templateId"
      :template-status="templateStatus"
      @published="onPublished"
    />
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
