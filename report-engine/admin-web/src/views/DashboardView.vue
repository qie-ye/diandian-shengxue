<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { apiFetch } from '@/api/http'

// ============ 名称映射（code → 中文名，模板/Agent 展示用） ============
const templateNameMap = ref<Record<string, string>>({})
const agentNameMap = ref<Record<string, string>>({})

function tplName(code: string): string {
  return templateNameMap.value[code] || code
}
function agentName(code: string): string {
  return agentNameMap.value[code] || code
}

async function loadNameMaps() {
  try {
    const [tplRes, promptRes] = await Promise.all([
      apiFetch<any>('/api/admin/template/list?size=100'),
      apiFetch<any>('/api/admin/prompt/list'),
    ])
    const tm: Record<string, string> = {}
    for (const t of tplRes?.content || []) {
      tm[t.templateCode] = t.templateName || t.templateCode
    }
    templateNameMap.value = tm
    const am: Record<string, string> = {}
    for (const p of promptRes?.data || promptRes || []) {
      am[p.agentCode] = p.agentName || p.agentCode
    }
    agentNameMap.value = am
  } catch {
    // 静默降级：名称映射失败用 code 原样
  }
}

// ============ 日期范围（复用现有 funnel/daily/top） ============
const start = ref('2026-07-01')
const end = ref(new Date().toISOString().slice(0, 10))

interface Funnel { generates: number; successes: number; purchases: number; ratings: number }
const funnel = ref<Funnel | null>(null)
const daily = ref<any[]>([])
const topTemplates = ref<any[]>([])

// ============ Agent 执行统计（P3） ============
interface AgentStat {
  agentCode: string
  total: number
  okRate: number
  degradeRate: number
  failRate: number
  avgLatencyMs: number
  maxLatencyMs: number
  tokens: number
  outputLength: number
}
const agentStats = ref<AgentStat[]>([])
const hours = ref(24)
const loadingStats = ref(false)

// ============ 执行日志（P3 异常行跳转） ============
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

async function loadAll() {
  await loadNameMaps()
  await Promise.all([loadBiz(), loadAgentStats(), loadExecutions()])
}

async function loadBiz() {
  try {
    const [f, d, t] = await Promise.all([
      apiFetch<Funnel>(`/api/admin/template/funnel?startDate=${start.value}&endDate=${end.value}`),
      apiFetch<any[]>(`/api/admin/template/daily-stats?startDate=${start.value}&endDate=${end.value}`),
      apiFetch<any[]>(`/api/admin/template/top-templates?startDate=${start.value}&endDate=${end.value}&limit=10`),
    ])
    funnel.value = f
    daily.value = d
    topTemplates.value = t
  } catch (e: any) {
    ElMessage.error(e?.message || '看板数据加载失败')
  }
}

async function loadAgentStats() {
  loadingStats.value = true
  try {
    agentStats.value = await apiFetch<AgentStat[]>(`/api/admin/stats/agent?hours=${hours.value}`)
  } catch (e: any) {
    ElMessage.error(e?.message || 'Agent 统计加载失败')
  } finally {
    loadingStats.value = false
  }
}

async function loadExecutions() {
  loadingExec.value = true
  try {
    executions.value = await apiFetch<ExecRow[]>(`/api/admin/stats/executions?hours=${hours.value}&limit=100`)
  } catch (e: any) {
    ElMessage.error(e?.message || '执行日志加载失败')
  } finally {
    loadingExec.value = false
  }
}

function pct(v: number): string {
  return `${Math.round(v * 100)}%`
}

function jumpToExecution(taskId: string) {
  history.pushState(null, '', `#/logs?object=execution:${taskId}`)
  location.reload()
}

onMounted(loadAll)
</script>

<template>
  <div class="dashboard">
    <!-- 日期/窗口筛选 -->
    <div class="dash-filter">
      <span class="fl-label">日期范围</span>
      <el-date-picker v-model="start" type="date" value-format="YYYY-MM-DD" />
      <span>至</span>
      <el-date-picker v-model="end" type="date" value-format="YYYY-MM-DD" />
      <el-select v-model="hours" style="width: 130px" @change="loadAgentStats">
        <el-option :value="24" label="近 24h" />
        <el-option :value="72" label="近 72h" />
        <el-option :value="168" label="近 7 天" />
      </el-select>
      <el-button type="primary" @click="loadAll">查询</el-button>
    </div>

    <!-- 转化漏斗 -->
    <el-row :gutter="16">
      <el-col :span="8">
        <el-card shadow="never" class="dash-card">
          <template #header>转化漏斗</template>
          <div v-if="funnel" class="funnel">
            <div class="funnel-row"><span>生成</span><b>{{ funnel.generates }}</b></div>
            <div class="funnel-row"><span>成功</span><b>{{ funnel.successes }}</b></div>
            <div class="funnel-row"><span>付费</span><b>{{ funnel.purchases }}</b></div>
            <div class="funnel-row"><span>评分</span><b>{{ funnel.ratings }}</b></div>
          </div>
          <el-empty v-else description="暂无数据" :image-size="60" />
        </el-card>
      </el-col>

      <!-- 日生成量 -->
      <el-col :span="8">
        <el-card shadow="never" class="dash-card">
          <template #header>日生成量（近 7 天）</template>
          <div class="daily-sum">
            <div>总生成 <b>{{ daily.slice(-7).reduce((s, d) => s + (d.total || 0), 0) }}</b></div>
            <div>成功 <b style="color:#67c23a">{{ daily.slice(-7).reduce((s, d) => s + (d.successes || 0), 0) }}</b></div>
          </div>
          <el-table :data="daily.slice(-7)" size="small" max-height="220">
            <el-table-column prop="day" label="日期" />
            <el-table-column prop="total" label="生成" />
            <el-table-column prop="successes" label="成功" />
          </el-table>
        </el-card>
      </el-col>

      <!-- 热门模板 -->
      <el-col :span="8">
        <el-card shadow="never" class="dash-card">
          <template #header>热门模板 TOP10</template>
          <el-table :data="topTemplates" size="small" max-height="280">
            <el-table-column type="index" label="#" width="36" />
            <el-table-column label="模板">
              <template #default="{ row }">
                <div class="name-cell">
                  <span class="name-main">{{ tplName(row.templateCode) }}</span>
                  <span class="name-sub">{{ row.templateCode }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column prop="total" label="次数" width="70" />
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <!-- Agent 执行统计（P3） -->
    <el-card shadow="never" class="dash-card" style="margin-top: 16px">
      <template #header>Agent 执行质量</template>
      <el-table :data="agentStats" v-loading="loadingStats" size="small">
        <el-table-column label="Agent" min-width="200">
          <template #default="{ row }">
            <div class="name-cell">
              <span class="name-main">{{ agentName(row.agentCode) }}</span>
              <span class="name-sub">{{ row.agentCode }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="total" label="执行量" width="90" />
        <el-table-column label="OK 率" width="100">
          <template #default="{ row }"><span style="color:#67c23a">{{ pct(row.okRate) }}</span></template>
        </el-table-column>
        <el-table-column label="降级率" width="100">
          <template #default="{ row }"><span style="color:#e6a23c">{{ pct(row.degradeRate) }}</span></template>
        </el-table-column>
        <el-table-column label="失败率" width="100">
          <template #default="{ row }"><span style="color:#f56c6c">{{ pct(row.failRate) }}</span></template>
        </el-table-column>
        <el-table-column prop="avgLatencyMs" label="平均耗时(ms)" width="110" />
        <el-table-column prop="maxLatencyMs" label="最大耗时(ms)" width="110" />
        <el-table-column prop="tokens" label="Token 用量" width="110" />
      </el-table>
    </el-card>

    <!-- 执行日志（P3 异常行跳转） -->
    <el-card shadow="never" class="dash-card" style="margin-top: 16px">
      <template #header>最近执行明细</template>
      <el-table :data="executions" v-loading="loadingExec" size="small" max-height="300">
        <el-table-column label="执行对象" min-width="280">
          <template #default="{ row }">
            <el-link type="primary" @click="jumpToExecution(row.taskId)">
              <div class="name-cell">
                <span class="name-main">{{ tplName(row.templateCode) }} · {{ agentName(row.agentCode) }}</span>
                <span class="name-sub">{{ row.taskId.slice(0, 12) }} · {{ row.templateCode }} · {{ row.agentCode }}</span>
              </div>
            </el-link>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'OK' ? 'success' : row.status === 'DEGRADED' || row.status === 'TIMEOUT' ? 'warning' : 'danger'">
              {{ row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="latencyMs" label="耗时(ms)" width="90" />
        <el-table-column prop="createTime" label="时间" width="165" />
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.dashboard {
  padding: 16px 20px;
  overflow: auto;
  height: 100%;
}
.name-cell {
  display: flex;
  flex-direction: column;
  line-height: 1.4;
}
.name-main {
  font-size: 13px;
  font-weight: 600;
  color: #1f2937;
}
.name-sub {
  font-size: 11px;
  color: #94a3b8;
  font-family: monospace;
}
.dash-filter {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
  background: #fff;
  padding: 12px 16px;
  border-radius: 8px;
}
.fl-label {
  font-size: 13px;
  color: #64748b;
}
.dash-card {
  border-radius: 8px;
}
.funnel-row {
  display: flex;
  justify-content: space-between;
  padding: 6px 0;
  font-size: 13px;
}
.daily-sum {
  display: flex;
  gap: 20px;
  font-size: 13px;
  margin-bottom: 8px;
}
</style>
