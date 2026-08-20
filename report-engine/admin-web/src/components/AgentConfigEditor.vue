<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { listPrompts, createPrompt } from '@/api/prompt'
import type { PromptListItem } from '@/api/prompt'

/**
 * agent_config 编排编辑器（可复用组件）：
 * - 列出全部可用 agent（含新建智能体），运营勾选挂配
 * - 每个 agent 配 outputKey / timeoutSeconds / fallback
 * - 支持就地新建智能体（中文名自动生成 agentCode），创建后立即可见并自动选中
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

/** 可用智能体折叠面板默认展开（修复打开抽屉"空白无反应"体感） */
const activeCollapse = ref<string[]>(['agents'])

const fallbackOptions = [
  { value: 'MARKER', label: 'MARKER（降级标记）' },
  { value: 'EMPTY', label: 'EMPTY（板块隐藏）' },
  { value: 'FAIL', label: 'FAIL（任务失败）' },
]

/** 模块选项（与后端 AgentCodeGenerator.MODULE_PREFIX 一致） */
const MODULE_OPTIONS = ['升学评估', '多元升学', '选科沙盘', '学情诊断', '志愿分析']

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

// ============ 新建智能体（就地创建，创建后立即可见并自动选中） ============
const createVisible = ref(false)
const creating = ref(false)
const createForm = ref({ module: '升学评估', agentName: '', content: '' })

function openCreate() {
  createForm.value = { module: '升学评估', agentName: '', content: '' }
  createVisible.value = true
}

async function submitCreate() {
  const name = createForm.value.agentName.trim()
  if (!name) { ElMessage.warning('请填写智能体中文名'); return }
  if (!createForm.value.content.trim()) { ElMessage.warning('请填写提示词内容'); return }
  creating.value = true
  try {
    const res = await createPrompt(createForm.value.module, name, createForm.value.content.trim())
    ElMessage.success(`智能体已创建：${res.agentCode}（已自动添加到编排）`)
    createVisible.value = false
    // 刷新可用列表 → 新智能体立即被识别
    await loadAgents()
    // 自动选中新智能体进编排
    const created = agents.value.find((a) => a.agentCode === res.agentCode)
    if (created) addAgent(created)
  } catch (e: any) {
    ElMessage.error(e?.message || '创建失败')
  } finally {
    creating.value = false
  }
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
      <span class="ace-hint">点击下方智能体添加，或</span>
      <el-button size="small" type="primary" plain @click="openCreate">
        <el-icon><Plus /></el-icon> 新建智能体
      </el-button>
    </div>

    <el-collapse v-model="activeCollapse" class="ace-available">
      <el-collapse-item name="agents" title="可用智能体（点击添加）">
        <div v-loading="loadingAgents" class="ace-available-body">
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
          <el-empty v-if="!loadingAgents && groupedAgents.length === 0" description="暂无可用智能体" :image-size="40" />
        </div>
      </el-collapse-item>
    </el-collapse>

    <el-table :data="rows" size="small" class="ace-table">
      <template #empty>
        <div class="ace-empty-tip">尚未编排智能体：点击上方智能体标签添加，或「新建智能体」后自动加入</div>
      </template>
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

    <!-- 新建智能体对话框 -->
    <el-dialog v-model="createVisible" title="新建智能体" width="560px" :append-to-body="true">
      <el-form label-width="90px">
        <el-form-item label="模块" required>
          <el-select v-model="createForm.module" style="width: 100%">
            <el-option v-for="m in MODULE_OPTIONS" :key="m" :value="m" :label="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="中文名" required>
          <el-input v-model="createForm.agentName" placeholder="如：专业深度解读（自动生成英文 agentCode）" />
        </el-form-item>
        <el-form-item label="提示词" required>
          <el-input
            v-model="createForm.content"
            type="textarea"
            :rows="8"
            placeholder="系统提示词正文（全局约束运行时自动拼接），可使用 ${student} ${sxpg} 等白名单变量"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">创建并加入编排</el-button>
      </template>
    </el-dialog>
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
.ace-available-body {
  min-height: 60px;
}
.ace-empty-tip {
  font-size: 12px;
  color: #94a3b8;
  padding: 8px 0;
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
