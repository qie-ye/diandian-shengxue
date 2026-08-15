<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { listPrompts } from '@/api/prompt'
import type { PromptListItem } from '@/api/prompt'

/**
 * agent_config 编排编辑器（可复用组件）：
 * - 列出全部可用 agent（含新建智能体），运营勾选挂配
 * - 每个 agent 配 outputKey / timeoutSeconds / fallback
 * - 输出 JSON（或从 JSON 初始化）
 */

interface AgentRow {
  agentCode: string
  agentName: string
  module: string
  outputKey: string
  timeoutSeconds: number
  fallback: string
}

const props = defineProps<{
  modelValue: string // agent_config JSON 字符串
  templateCode?: string
}>()
const emit = defineEmits<{ (e: 'update:modelValue', v: string): void }>()

const agents = ref<PromptListItem[]>([])
const loadingAgents = ref(false)
const rows = ref<AgentRow[]>([])

const fallbackOptions = [
  { value: 'MARKER', label: 'MARKER（降级标记）' },
  { value: 'EMPTY', label: 'EMPTY（板块隐藏）' },
  { value: 'FAIL', label: 'FAIL（任务失败）' },
]

const groupedAgents = computed(() => {
  const g: Record<string, PromptListItem[]> = {}
  for (const a of agents.value) {
    if (!g[a.module]) g[a.module] = []
    g[a.module].push(a)
  }
  return Object.entries(g)
})

async function loadAgents() {
  loadingAgents.value = true
  try {
    agents.value = await listPrompts()
  } catch {
    // 静默
  } finally {
    loadingAgents.value = false
  }
}

function addAgent(a: PromptListItem) {
  if (rows.value.some((r) => r.agentCode === a.agentCode)) return
  rows.value.push({
    agentCode: a.agentCode,
    agentName: a.agentName || a.agentCode,
    module: a.module,
    outputKey: camelKey(a.agentCode),
    timeoutSeconds: 45,
    fallback: 'MARKER',
  })
  emitJson()
}

function removeRow(i: number) {
  rows.value.splice(i, 1)
  emitJson()
}

function camelKey(code: string): string {
  // sxpg_positioning → positioningText 风格：取最后一个下划线后的词 + 首字母大写
  const parts = code.split('_')
  const last = parts[parts.length - 1] || 'output'
  return last.charAt(0).toUpperCase() + last.slice(1) + 'Text'
}

function emitJson() {
  const json = JSON.stringify(
    { orchestrator: 'generic_parallel', agents: rows.value.map((r) => ({
      agentCode: r.agentCode,
      outputKey: r.outputKey,
      timeoutSeconds: r.timeoutSeconds,
      fallback: r.fallback,
    })) },
    null, 2,
  )
  emit('update:modelValue', json)
}

function parseFromJson(json: string) {
  if (!json) return
  try {
    const obj = JSON.parse(json)
    rows.value = (obj.agents || []).map((a: any) => {
      const info = agents.value.find((x) => x.agentCode === a.agentCode)
      return {
        agentCode: a.agentCode,
        agentName: info?.agentName || a.agentCode,
        module: info?.module || '',
        outputKey: a.outputKey || '',
        timeoutSeconds: a.timeoutSeconds || 45,
        fallback: a.fallback || 'MARKER',
      }
    })
  } catch {
    rows.value = []
  }
}

onMounted(async () => {
  await loadAgents()
  parseFromJson(props.modelValue)
})

// 外部传入 JSON 变化时刷新（模板编辑场景）
import { watch } from 'vue'
watch(() => props.modelValue, (v) => {
  if (v && v !== JSON.stringify(rows.value)) parseFromJson(v)
})
</script>

<template>
  <div class="agent-cfg-editor">
    <div class="ace-header">
      <span class="ace-title">Agent 编排配置</span>
      <span class="ace-hint">勾选智能体（含新建的），配置输出键与降级策略</span>
    </div>

    <el-collapse class="ace-available">
      <el-collapse-item title="可用智能体（点击添加）">
        <div v-for="[mod, items] in groupedAgents" :key="mod" class="ace-group">
          <div class="ace-group-label">{{ mod }}</div>
          <div class="ace-agent-list">
            <el-tag
              v-for="a in items"
              :key="a.agentCode"
              class="ace-agent-tag"
              :class="{ selected: rows.some((r) => r.agentCode === a.agentCode) }"
              @click="addAgent(a)"
            >
              {{ a.agentName || a.agentCode }}
            </el-tag>
          </div>
        </div>
      </el-collapse-item>
    </el-collapse>

    <el-table :data="rows" size="small" class="ace-table">
      <el-table-column label="智能体" min-width="160">
        <template #default="{ row }">
          <div class="name-cell">
            <span class="name-main">{{ row.agentName }}</span>
            <span class="name-sub">{{ row.agentCode }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="outputKey" min-width="140">
        <template #default="{ row }">
          <el-input v-model="row.outputKey" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="超时(s)" width="90">
        <template #default="{ row }">
          <el-input-number v-model="row.timeoutSeconds" :min="1" :max="120" size="small" controls-position="right" />
        </template>
      </el-table-column>
      <el-table-column label="降级策略" width="170">
        <template #default="{ row }">
          <el-select v-model="row.fallback" size="small">
            <el-option v-for="f in fallbackOptions" :key="f.value" :value="f.value" :label="f.label" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column width="60">
        <template #default="{ $index }">
          <el-button size="small" text type="danger" @click="removeRow($index)">移除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<style scoped>
.agent-cfg-editor {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 12px;
}
.ace-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}
.ace-title {
  font-size: 13px;
  font-weight: 600;
}
.ace-hint {
  font-size: 11px;
  color: #94a3b8;
}
.ace-group {
  margin-bottom: 8px;
}
.ace-group-label {
  font-size: 11px;
  color: #94a3b8;
  margin-bottom: 4px;
}
.ace-agent-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.ace-agent-tag {
  cursor: pointer;
}
.ace-agent-tag.selected {
  opacity: 0.5;
  cursor: not-allowed;
}
.name-cell {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
}
.name-main {
  font-size: 12px;
  font-weight: 600;
}
.name-sub {
  font-size: 10px;
  color: #94a3b8;
  font-family: monospace;
}
</style>
