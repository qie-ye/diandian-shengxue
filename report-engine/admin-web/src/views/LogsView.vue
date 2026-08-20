<script setup lang="ts">
import { ref, onMounted, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  listPrompts,
  getChangeLogs,
} from '@/api/prompt'
import type { PromptChangeLog, PromptListItem } from '@/api/prompt'
import { apiFetch } from '@/api/http'
import { parseRef, refToRoute } from '@/utils/objectRef'

const route = useRoute()
const router = useRouter()

// ============ 对象引用解析（供日志行跳转） ============
function isRef(str: string): boolean {
  return parseRef(str) !== null
}

function jumpTo(object: string) {
  const p = parseRef(object)
  if (!p) return
  const target = refToRoute(p)
  // 用 router 跳转（createWebHistory 路由，hash+reload 不生效）
  router.push({ name: target.name, query: target.query })
}

// ============ 提示词日志 ============
const agents = ref<PromptListItem[]>([])
const selectedAgent = ref('')
const promptLogs = ref<PromptChangeLog[]>([])
const loadingPrompt = ref(false)

async function loadAgents() {
  agents.value = await listPrompts().catch(() => [])
}

async function loadPromptLogs() {
  if (!selectedAgent.value) return
  loadingPrompt.value = true
  try {
    promptLogs.value = await getChangeLogs(selectedAgent.value)
  } catch (e: any) {
    ElMessage.error(e?.message || '加载失败')
  } finally {
    loadingPrompt.value = false
  }
}

// ============ 模板日志 ============
interface TemplateItem {
  id: number
  templateCode: string
  templateName: string
}
const templates = ref<TemplateItem[]>([])
const selectedTemplate = ref<number | null>(null)
const templateLogs = ref<any[]>([])
const loadingTemplate = ref(false)

async function loadTemplates() {
  const res = await apiFetch<any>('/api/admin/template/list?size=100')
  templates.value = (res?.content || []).map((t: any) => ({
    id: t.id,
    templateCode: t.templateCode,
    templateName: t.templateName,
  }))
}

async function loadTemplateLogs() {
  if (!selectedTemplate.value) return
  loadingTemplate.value = true
  try {
    templateLogs.value = await apiFetch<any[]>(`/api/admin/template/${selectedTemplate.value}/change-logs`)
  } catch (e: any) {
    ElMessage.error(e?.message || '加载失败')
  } finally {
    loadingTemplate.value = false
  }
}

// ============ 执行日志（P3） ============
interface ExecRow {
  taskId: string
  templateCode: string
  agentCode: string
  status: string
  latencyMs: number
  tokensIn: number
  tokensOut: number
  createTime: string
}
const executions = ref<ExecRow[]>([])
const loadingExec = ref(false)

async function loadExecutions() {
  loadingExec.value = true
  try {
    executions.value = await apiFetch<ExecRow[]>('/api/admin/stats/executions?hours=24&limit=200')
  } catch (e: any) {
    ElMessage.error(e?.message || '执行日志加载失败')
  } finally {
    loadingExec.value = false
  }
}

// ============ 统一操作日志（P3 操作级流水） ============
interface OpLogRow {
  id: number
  operator_name: string
  perm_code: string
  operation: string
  target: string
  detail: string
  created_at: string
}
const opLogs = ref<OpLogRow[]>([])
const loadingOpLogs = ref(false)
// 操作日志分页 + 筛选状态
const opLogPage = ref(1)
const opLogSize = ref(50)
const opLogTotal = ref(0)
const opLogOperator = ref('')
const opLogDateRange = ref<[string, string] | null>(null)
let opLogReqSeq = 0

async function loadOpLogs() {
  const seq = ++opLogReqSeq
  loadingOpLogs.value = true
  try {
    const q = new URLSearchParams()
    q.set('page', String(opLogPage.value - 1))
    q.set('size', String(opLogSize.value))
    if (opLogOperator.value) q.set('operator', opLogOperator.value)
    if (opLogDateRange.value?.[0]) q.set('startDate', opLogDateRange.value[0])
    if (opLogDateRange.value?.[1]) q.set('endDate', opLogDateRange.value[1])
    const res = await apiFetch<{ content: OpLogRow[]; total: number }>(`/api/admin/system/operation-logs?${q.toString()}`)
    if (seq !== opLogReqSeq) return
    opLogs.value = res.content
    opLogTotal.value = res.total
  } catch (e: any) {
    if (seq !== opLogReqSeq) return
    ElMessage.error(e?.message || '操作日志加载失败')
  } finally {
    if (seq === opLogReqSeq) loadingOpLogs.value = false
  }
}

function searchOpLogs() {
  opLogPage.value = 1 // 筛选/size 变化回第一页
  loadOpLogs()
}

// ============ tab 控制（供跳转定位） ============
const activeTab = ref('op')
const execHighlight = ref('')

// 从路由 query 跳转（execution:xxx）
onMounted(async () => {
  await Promise.all([loadAgents(), loadTemplates(), loadExecutions(), loadOpLogs()])
  const q = route.query as Record<string, string>
  if (q.object && isRef(q.object)) {
    const p = parseRef(q.object)
    if (p?.type === 'agent') {
      selectedAgent.value = p.id
      await loadPromptLogs()
    } else if (p?.type === 'execution') {
      // 切到 Agent 执行日志 tab 并按 taskId 高亮
      activeTab.value = 'exec'
      execHighlight.value = p.id
      await nextTick()
      // 找到对应行并滚动到可视区域
      const row = document.querySelector(`tr.exec-highlight`)
      row?.scrollIntoView({ block: 'center' })
    }
  }
})
</script>

<template>
  <div class="logs-page">
    <el-tabs v-model="activeTab">
      <!-- 统一操作日志（操作级流水，所有管理操作） -->
      <el-tab-pane label="统一操作日志" name="op">
        <div class="filter-bar">
          <el-input v-model="opLogOperator" placeholder="操作人（模糊）" clearable style="width: 180px" @keyup.enter="searchOpLogs" />
          <el-date-picker
            v-model="opLogDateRange"
            type="daterange"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            value-format="YYYY-MM-DD"
            style="width: 240px"
            @change="searchOpLogs"
          />
          <el-button type="primary" @click="searchOpLogs">查询</el-button>
          <el-button @click="loadOpLogs">刷新</el-button>
        </div>
        <el-table :data="opLogs" v-loading="loadingOpLogs" size="small" max-height="560">
          <el-table-column prop="created_at" label="时间" width="170" />
          <el-table-column prop="operator_name" label="操作人" width="100" />
          <el-table-column prop="operation" label="操作" width="200">
            <template #default="{ row }">
              <span class="op-code">{{ row.operation }}</span>
            </template>
          </el-table-column>
          <el-table-column label="对象" min-width="180">
            <template #default="{ row }">
              <el-link v-if="isRef(row.target)" type="primary" @click="jumpTo(row.target)">{{ row.target }}</el-link>
              <span v-else>{{ row.target || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="detail" label="说明" min-width="180" show-overflow-tooltip />
        </el-table>
        <div class="pager-bar">
          <el-pagination
            v-model:current-page="opLogPage"
            v-model:page-size="opLogSize"
            :total="opLogTotal"
            :page-sizes="[20, 50, 100]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadOpLogs"
            @size-change="searchOpLogs"
          />
        </div>
      </el-tab-pane>

      <!-- 提示词改动日志 -->
      <el-tab-pane label="提示词改动日志" name="prompt">
        <div class="filter-bar">
          <el-select v-model="selectedAgent" placeholder="选择 Agent" filterable style="width: 300px" @change="loadPromptLogs">
            <el-option
              v-for="a in agents"
              :key="a.agentCode"
              :label="`${a.agentName || a.agentCode}（${a.agentCode}）`"
              :value="a.agentCode"
            />
          </el-select>
        </div>
        <el-table :data="promptLogs" v-loading="loadingPrompt" size="small" max-height="560">
          <el-table-column prop="changedAt" label="时间" width="165" />
          <el-table-column prop="operation" label="操作" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.operation === 'PUBLISH' ? 'success' : row.operation === 'ROLLBACK' ? 'danger' : 'info'">
                {{ row.operation }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="版本" width="170">
            <template #default="{ row }">
              <span v-if="row.fromVersion">{{ row.fromVersion }} → {{ row.createdVersion || row.toVersion }}</span>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column prop="reason" label="原因" width="100" />
          <el-table-column prop="operatorName" label="操作人" width="90" />
          <el-table-column label="对象" min-width="180">
            <template #default="{ row }">
              <el-link type="primary" @click="jumpTo(`agent:${row.agentCode}`)">{{ row.agentCode }}</el-link>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- 模板改动日志 -->
      <el-tab-pane label="模板改动日志" name="template">
        <div class="filter-bar">
          <el-select v-model="selectedTemplate" placeholder="选择模板" filterable style="width: 320px" @change="loadTemplateLogs">
            <el-option
              v-for="t in templates"
              :key="t.id"
              :label="`${t.templateCode}（${t.templateName}）`"
              :value="t.id"
            />
          </el-select>
        </div>
        <el-table :data="templateLogs" v-loading="loadingTemplate" size="small" max-height="560">
          <el-table-column prop="changedAt" label="时间" width="165" />
          <el-table-column prop="operation" label="操作" width="90">
            <template #default="{ row }">
              <el-tag size="small">{{ row.operation }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="fieldName" label="字段" width="120" />
          <el-table-column prop="operatorName" label="操作人" width="90" />
          <el-table-column label="对象" min-width="180">
            <template #default="{ row }">
              <el-link type="primary" @click="jumpTo(`template:${row.templateId}`)">{{ row.templateCode }}</el-link>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Agent 执行日志（P3） -->
      <el-tab-pane label="Agent 执行日志" name="exec">
        <el-table
          :data="executions"
          v-loading="loadingExec"
          size="small"
          max-height="560"
          :row-class-name="({ row }) => (execHighlight && row.taskId === execHighlight ? 'exec-highlight' : '')"
        >
          <el-table-column prop="createTime" label="时间" width="165" />
          <el-table-column prop="templateCode" label="模板" width="140" />
          <el-table-column prop="agentCode" label="Agent" min-width="180" />
          <el-table-column label="状态" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 'OK' ? 'success' : row.status === 'DEGRADED' || row.status === 'TIMEOUT' ? 'warning' : 'danger'">
                {{ row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="latencyMs" label="耗时(ms)" width="90" />
          <el-table-column prop="taskId" label="taskId" min-width="200">
            <template #default="{ row }">
              <el-link type="primary" @click="jumpTo(`execution:${row.taskId}`)">{{ row.taskId }}</el-link>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<style scoped>
.logs-page {
  padding: 16px 20px;
  background: #fff;
  border-radius: 8px;
  height: 100%;
}
.filter-bar {
  margin-bottom: 12px;
  display: flex;
  gap: 8px;
}
.pager-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
.op-code {
  font-family: monospace;
  font-size: 12px;
  color: #2563eb;
}
.exec-highlight {
  background: #fff7e6 !important;
}
.exec-highlight td {
  background: #fff7e6 !important;
}
</style>
