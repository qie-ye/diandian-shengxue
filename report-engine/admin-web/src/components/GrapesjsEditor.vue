<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { apiFetch } from '@/api/http'
import grapesCSS from '@/vendor/grapes.min.css?url'
import grapesJS from '@/vendor/grapes.min.js?url'
import blocksBasicJS from '@/vendor/grapesjs-blocks-basic.min.js?url'

/**
 * GrapesJS 模板编辑器组件（阶段 C：Vue 包裹，按旧逻辑）。
 * - 加载 vendor 的 GrapesJS 到全局，初始化画布
 * - FreeMarker 指令 protect/restore（防 GrapesJS DOM 解析破坏）
 * - 保存/加载模板（html_content + css_content + agent_config）
 */

const props = defineProps<{
  templateCode: string
}>()
const emit = defineEmits<{
  (e: 'saved'): void
}>()

const containerRef = ref<HTMLElement>()
const loading = ref(true)
const templateInfo = ref<{ id: number; templateName: string; version: string; status: number; agentConfig: string } | null>(null)

// 全局 GrapesJS（vendor 加载后）
declare global {
  interface Window { grapesjs: any; grapesjsBlocksBasic: any }
}

// FreeMarker 保护
const FM_PREFIX = '%%fmdir'
let fmProtectMap: string[] = []

function protectFreeMarker(html: string): { html: string; map: string[] } {
  const map: string[] = []
  let idx = 0
  let out = html
  out = out.replace(/<#--[\s\S]*?-->/g, (m: string) => {
    const token = FM_PREFIX + idx + '%%'; idx++; map.push(m); return token
  })
  out = out.replace(/<[#@]([a-zA-Z][\w]*)(?:"[^"]*"|'[^']*'|[^>])*>/g, (m: string) => {
    const token = FM_PREFIX + idx + '%%'; idx++; map.push(m); return token
  })
  out = out.replace(/<\/([#@])([a-zA-Z][\w]*)>/g, (m: string) => {
    const token = FM_PREFIX + idx + '%%'; idx++; map.push(m); return token
  })
  return { html: out, map }
}

function restoreFreeMarker(protectedHtml: string, map: string[]): string {
  let out = protectedHtml || ''
  if (map) {
    map.forEach((orig: string, i: number) => {
      const re = new RegExp('%%fmdir' + i + '%%(?:=""|="[^"]*")?', 'gi')
      out = out.replace(re, orig)
    })
  }
  return out
}

let editor: any = null

async function loadScript(src: string): Promise<void> {
  return new Promise((resolve, reject) => {
    const s = document.createElement('script')
    s.src = src
    s.onload = () => resolve()
    s.onerror = () => reject(new Error('加载失败: ' + src))
    document.head.appendChild(s)
  })
}

async function loadTemplate() {
  try {
    const list = await apiFetch<any>('/api/admin/template/list?size=100')
    const t = (list?.content || []).find((x: any) => x.templateCode === props.templateCode)
    if (!t) throw new Error('模板不存在')
    const detail = await apiFetch<any>(`/api/admin/template/${t.id}`)
    templateInfo.value = {
      id: t.id,
      templateName: detail.templateName || t.templateName,
      version: detail.version,
      status: detail.status,
      agentConfig: detail.agentConfig || '',
    }
    return detail
  } catch (e: any) {
    ElMessage.error(e?.message || '加载模板失败')
    return null
  }
}

async function init() {
  loading.value = true
  try {
    // 加载 vendor
    await loadScript(grapesJS)
    await loadScript(blocksBasicJS)
    const detail = await loadTemplate()
    await nextTick()

    if (!containerRef.value || !window.grapesjs) {
      throw new Error('GrapesJS 初始化失败')
    }

    // FreeMarker 保护：html_content → 保护 html 供画布解析
    const rawHtml = detail?.htmlContent || ''
    const protectedHtml = protectFreeMarker(rawHtml)
    fmProtectMap = protectedHtml.map

    editor = window.grapesjs.init({
      container: containerRef.value,
      height: '100%',
      width: 'auto',
      storageManager: false,
      fromElement: false,
      components: protectedHtml.html,
      style: detail?.cssContent || '',
      deviceManager: {
        devices: [
          { name: 'A4纸张', width: '794px', height: '6000px' },
          { name: '手机', width: '375px' },
          { name: '平板', width: '768px' },
        ],
      },
      selectorManager: { componentFirst: true },
      canvas: { styles: [] },
    })

    // 加载基础区块插件
    if (window.grapesjsBlocksBasic) {
      window.grapesjsBlocksBasic(editor)
    }

    editor.on('component:update', () => emit('dirty'))
    editor.on('component:add', () => emit('dirty'))
    editor.on('component:remove', () => emit('dirty'))
  } catch (e: any) {
    ElMessage.error(e?.message || '编辑器初始化失败')
  } finally {
    loading.value = false
  }
}

/** 获取当前编辑的完整 HTML（还原 FreeMarker） */
function getFullHtml(): { html: string; css: string } {
  if (!editor) return { html: '', css: '' }
  const html = restoreFreeMarker(editor.getHtml(), fmProtectMap)
  const css = editor.getCss()
  return { html, css }
}

async function save(agentConfigOverride?: string) {
  if (!editor || !templateInfo.value) return
  const { html, css } = getFullHtml()
  const body = {
    id: templateInfo.value.id,
    templateCode: props.templateCode,
    templateName: templateInfo.value.templateName,
    htmlContent: html,
    cssContent: css,
    agentConfig: agentConfigOverride || templateInfo.value.agentConfig,
    status: templateInfo.value.status,
    version: templateInfo.value.version,
  }
  try {
    await apiFetch('/api/admin/template/save', { method: 'POST', body })
    ElMessage.success('模板已保存')
    emit('saved')
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  }
}

async function preview() {
  if (!editor) return
  const { html, css } = getFullHtml()
  try {
    const full = `<!DOCTYPE html><html><head><style>${css}</style></head><body>${html}</body></html>`
    const r = await apiFetch<string>('/api/admin/template/preview', {
      method: 'POST',
      body: { htmlContent: full },
    })
    previewHtml.value = r
    previewDialog.value = true
  } catch (e: any) {
    ElMessage.error(e?.message || '预览失败')
  }
}

const previewDialog = ref(false)
const previewHtml = ref('')

onMounted(init)
onBeforeUnmount(() => {
  editor?.destroy()
})

defineExpose({ save, preview, getFullHtml })
</script>

<template>
  <div class="gjs-editor-wrap">
    <link rel="stylesheet" :href="grapesCSS" />
    <div v-if="loading" class="editor-loading">编辑器加载中...</div>
    <div v-show="!loading" ref="containerRef" class="gjs-container" />
    <el-dialog v-model="previewDialog" title="模板预览" width="80%" top="4vh">
      <iframe :srcdoc="previewHtml" style="width: 100%; height: 75vh; border: 1px solid #e5e7eb; border-radius: 6px;" />
    </el-dialog>
  </div>
</template>

<style scoped>
.gjs-editor-wrap {
  height: 100%;
  display: flex;
  flex-direction: column;
}
.editor-loading {
  display: flex;
  height: 100%;
  align-items: center;
  justify-content: center;
  color: #94a3b8;
}
.gjs-container {
  flex: 1;
  min-height: 0;
}
</style>
