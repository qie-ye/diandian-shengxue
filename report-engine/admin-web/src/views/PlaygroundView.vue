<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import MonacoEditor from '@/components/MonacoEditor.vue'
import { apiFetch } from '@/api/http'

const route = useRoute()

// ============ 模板选择 ============
interface TemplateItem {
  id: number
  templateCode: string
  templateName: string
  category: string
}
const templates = ref<TemplateItem[]>([])
const selectedTemplate = ref('')
const agentConfigSummary = ref('')

async function loadTemplates() {
  const res = await apiFetch<any>('/api/admin/template/list?size=100').catch(() => null)
  templates.value = (res?.content || []).map((t: any) => ({
    id: t.id,
    templateCode: t.templateCode,
    templateName: t.templateName,
    category: t.category,
  }))
}

// ============ mock 上下文 ============
const mockData = ref('')
const rawMode = ref(false)
const rendering = ref(false)
const renderResult = ref('')
const renderError = ref('')

async function selectTemplate(code: string) {
  selectedTemplate.value = code
  await loadMockContext(code)
  await loadAgentSummary(code)
}

async function loadMockContext(code: string) {
  try {
    const data = await apiFetch<Record<string, unknown>>(`/api/admin/prompt/contract/mock-context?templateCode=${code}`)
    mockData.value = JSON.stringify(data, null, 2)
  } catch (e: any) {
    ElMessage.error(e?.message || '加载 mock 上下文失败')
  }
}

async function loadAgentSummary(code: string) {
  try {
    const t = await apiFetch<any>(`/api/admin/template/${templates.value.find((x) => x.templateCode === code)?.id}`)
    const cfg = t?.agentConfig ? JSON.parse(t.agentConfig) : null
    if (cfg?.agents?.length) {
      agentConfigSummary.value = `Agent 编排：${cfg.agents.length} 个（${cfg.agents.map((a: any) => a.agentCode).join(', ')}）`
    } else {
      agentConfigSummary.value = '无 agent_config（数据型模板）'
    }
  } catch {
    agentConfigSummary.value = ''
  }
}

// ============ 试渲染 ============
async function doRender() {
  if (!selectedTemplate.value) {
    ElMessage.warning('请先选择模板')
    return
  }
  let previewData: Record<string, unknown> = {}
  try {
    previewData = JSON.parse(mockData.value || '{}')
  } catch {
    ElMessage.error('mock 上下文 JSON 格式错误')
    return
  }
  rendering.value = true
  renderError.value = ''
  renderResult.value = ''
  try {
    const html = await apiFetch<string>('/api/admin/prompt/render-preview', {
      method: 'POST',
      body: { templateCode: selectedTemplate.value, previewData },
    })
    renderResult.value = html
    if (html.startsWith('RENDER_ERROR:')) {
      renderError.value = html
    }
  } catch (e: any) {
    renderError.value = e?.message || '渲染失败'
  } finally {
    rendering.value = false
  }
}

// 降级开关：屏蔽指定 ai.* 键 / 清 scores
const degradeAi = ref(false)
const clearScores = ref(false)

function applyDegrade() {
  try {
    const data = JSON.parse(mockData.value || '{}')
    if (degradeAi.value && data.ai) {
      const ai = data.ai as Record<string, unknown>
      // 屏蔽全部 ai 输出 → 模拟全部 Agent 降级
      for (const k of Object.keys(ai)) delete ai[k]
      data.ai = { ...ai }
    }
    if (clearScores.value) data.scores = []
    mockData.value = JSON.stringify(data, null, 2)
  } catch {
    // ignore
  }
}

// 预览 iframe
function previewSrc(): string {
  return ''
}

onMounted(async () => {
  await loadTemplates()
  const q = route.query as Record<string, string>
  if (q.templateCode) {
    await selectTemplate(q.templateCode)
  }
})
</script>

<template>
  <div class="playground">
    <div class="pg-top">
      <el-select v-model="selectedTemplate" placeholder="选择模板" filterable style="width: 320px" @change="selectTemplate">
        <el-option
          v-for="t in templates"
          :key="t.templateCode"
          :label="`${t.templateCode}（${t.templateName}）`"
          :value="t.templateCode"
        />
      </el-select>
      <span v-if="agentConfigSummary" class="pg-summary">{{ agentConfigSummary }}</span>
      <div class="pg-actions">
        <el-button type="primary" :loading="rendering" @click="doRender">试渲染</el-button>
      </div>
    </div>

    <div class="pg-body">
      <!-- 左：mock 上下文 -->
      <div class="pg-left">
        <div class="pg-panel-title">
          mock 上下文
          <span class="pg-hint">可手动编辑 JSON，支持 ${ 契约补全</span>
        </div>
        <div class="pg-tools">
          <el-button size="small" @click="loadMockContext(selectedTemplate)">载入样例</el-button>
          <el-checkbox v-model="degradeAi" @change="applyDegrade">屏蔽 ai.*</el-checkbox>
          <el-checkbox v-model="clearScores" @change="applyDegrade">清空 scores</el-checkbox>
        </div>
        <MonacoEditor v-model="mockData" height="100%" />
      </div>

      <!-- 右：渲染结果 -->
      <div class="pg-right">
        <div class="pg-panel-title">
          渲染结果
          <span class="pg-hint">（不落库、不写执行日志）</span>
        </div>
        <div v-if="renderError" class="render-error">{{ renderError }}</div>
        <iframe v-else-if="renderResult" :srcdoc="renderResult" class="render-frame" />
        <el-empty v-else description="选择模板并点击试渲染" style="height: 100%" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.playground {
  padding: 16px 20px;
  display: flex;
  flex-direction: column;
  height: 100%;
  background: #fff;
  border-radius: 8px;
}
.pg-top {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}
.pg-summary {
  font-size: 12px;
  color: #64748b;
  flex: 1;
}
.pg-body {
  display: flex;
  gap: 12px;
  flex: 1;
  min-height: 0;
}
.pg-left,
.pg-right {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.pg-left :deep(.monaco-container),
.pg-left :deep(div[style*="height"]) {
  flex: 1;
}
.pg-panel-title {
  font-size: 13px;
  font-weight: 600;
  color: #334155;
  margin-bottom: 8px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.pg-hint {
  font-size: 11px;
  color: #94a3b8;
  font-weight: 400;
}
.pg-tools {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}
.render-frame {
  flex: 1;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  width: 100%;
  min-height: 400px;
}
.render-error {
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #dc2626;
  padding: 12px;
  border-radius: 6px;
  font-family: monospace;
  font-size: 12px;
  white-space: pre-wrap;
  overflow: auto;
  flex: 1;
}
</style>
