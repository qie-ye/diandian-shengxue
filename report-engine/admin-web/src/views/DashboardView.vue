<script setup lang="ts">
import { ref, onMounted, onUnmounted, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { apiFetch } from '@/api/http'
import { listReportRecords } from '@/api/report'
import { useListCacheStore } from '@/stores/listCache'

const router = useRouter()
const listCache = useListCacheStore()

// ============ 名称映射（code → 中文名，模板/Agent 展示用） ============
const templateNameMap = ref<Record<string, string>>({})
const agentNameMap = ref<Record<string, string>>({})

function tplName(code: string): string {
  return templateNameMap.value[code] || code
}
function agentName(code: string): string {
  return agentNameMap.value[code] || code
}

/** 名称映射走 listCache 缓存，避免每次刷新重复拉取模板/提示词列表 */
async function loadNameMaps() {
  try {
    let tplList: any[] = []
    let promptList: any[] = []
    if (listCache.templateValid) {
      tplList = listCache.templateList!.data || []
    } else {
      const res = await apiFetch<any>('/api/admin/template/list?size=100')
      tplList = res?.content || []
      listCache.setTemplateList(tplList)
    }
    if (listCache.promptValid) {
      promptList = listCache.promptList!.data || []
    } else {
      const res = await apiFetch<any>('/api/admin/prompt/list')
      promptList = res?.data || res || []
      listCache.setPromptList(promptList)
    }
    const tm: Record<string, string> = {}
    for (const t of tplList) {
      tm[t.templateCode] = t.templateName || t.templateCode
    }
    templateNameMap.value = tm
    const am: Record<string, string> = {}
    for (const p of promptList) {
      am[p.agentCode] = p.agentName || p.agentCode
    }
    agentNameMap.value = am
  } catch {
    // 静默降级：名称映射失败用 code 原样
  }
}

// ============ 日期范围（默认近 30 天） ============
function defaultRange(): [string, string] {
  const end = new Date()
  const start = new Date()
  start.setDate(start.getDate() - 30)
  const fmt = (d: Date) => d.toISOString().slice(0, 10)
  return [fmt(start), fmt(end)]
}
const dateRange = ref<[string, string]>(defaultRange())

interface Funnel { generates: number; successes: number; purchases: number; ratings: number }
const funnel = ref<Funnel | null>(null)
const daily = ref<any[]>([])
const topTemplates = ref<any[]>([])
const loadingBiz = ref(false)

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
// 执行日志分页状态（独立）
const execPage = ref(1)
const execSize = ref(50)
const execTotal = ref(0)
let execReqSeq = 0

// ============ 报告级摘要（复用分页接口 total，不做后端聚合） ============
const reportTotal = ref(0)
const reportSuccess = ref(0)
const reportFail = ref(0)
const reportPendingCount = ref(0)
const reportAvgMs = ref(0)
const loadingSummary = ref(false)

async function loadReportSummary() {
  loadingSummary.value = true
  try {
    const [all, ok, fail, pending] = await Promise.all([
      listReportRecords(undefined, undefined, undefined, 0, 1),
      listReportRecords('SUCCESS', undefined, undefined, 0, 1),
      listReportRecords('FAILED', undefined, undefined, 0, 1),
      listReportRecords('PENDING', undefined, undefined, 0, 1),
    ])
    reportTotal.value = all.total
    reportSuccess.value = ok.total
    reportFail.value = fail.total
    reportPendingCount.value = pending.total
    // 平均耗时：拉一页真实耗时做近似（避免全量拉取）
    const page = await listReportRecords('SUCCESS', undefined, undefined, 0, 50)
    const ms = page.content
      .map((r) => r.realComputeMs ?? 0)
      .filter((v) => v > 0)
    reportAvgMs.value = ms.length ? Math.round(ms.reduce((s, v) => s + v, 0) / ms.length) : 0
  } catch (e) {
    // 摘要加载失败不阻断看板主体；打印日志便于排查
    console.warn('[Dashboard] 报告摘要加载失败:', e?.message || e)
  } finally {
    loadingSummary.value = false
  }
}

async function loadAll() {
  await loadNameMaps()
  await Promise.all([loadBiz(), loadAgentStats(), loadExecutions(), loadReportSummary()])
}

async function loadBiz() {
  loadingBiz.value = true
  try {
    const [start, end] = dateRange.value
    const [f, d, t] = await Promise.all([
      apiFetch<Funnel>(`/api/admin/template/funnel?startDate=${start}&endDate=${end}`),
      apiFetch<any[]>(`/api/admin/template/daily-stats?startDate=${start}&endDate=${end}`),
      apiFetch<any[]>(`/api/admin/template/top-templates?startDate=${start}&endDate=${end}&limit=10`),
    ])
    funnel.value = f
    daily.value = d || []
    topTemplates.value = t || []
  } catch (e: any) {
    ElMessage.error(e?.message || '看板数据加载失败')
  } finally {
    loadingBiz.value = false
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
  const seq = ++execReqSeq
  loadingExec.value = true
  try {
    const res = await apiFetch<{ content: ExecRow[]; total: number }>(
      `/api/admin/stats/executions?hours=${hours.value}&page=${execPage.value - 1}&size=${execSize.value}`,
    )
    if (seq !== execReqSeq) return
    executions.value = res.content
    execTotal.value = res.total
  } catch (e: any) {
    if (seq !== execReqSeq) return
    ElMessage.error(e?.message || '执行日志加载失败')
  } finally {
    if (seq === execReqSeq) loadingExec.value = false
  }
}

function searchExecutions() {
  execPage.value = 1 // size 变化回第一页
  loadExecutions()
}

/** 小时窗口变化 → 两个模块一起刷新（窗口一致，执行日志回第一页） */
function onHoursChange() {
  execPage.value = 1
  loadAgentStats()
  loadExecutions()
}

/** 日期范围变化 → 业务卡片刷新 */
function onRangeChange() {
  loadBiz()
}

/** 百分比格式化（防御 null/NaN） */
function pct(v: number | null | undefined): string {
  if (v == null || Number.isNaN(v)) return '-'
  return `${Math.round(v * 100)}%`
}

function jumpToExecution(taskId: string) {
  router.push({ name: 'logs', query: { object: `execution:${taskId}` } })
}

// ============ 计算属性 ============
/** 漏斗转化率 */
const funnelRate = computed(() => {
  const f = funnel.value
  if (!f || !f.generates) return { success: 0, purchase: 0 }
  const success = f.successes / f.generates
  const purchase = f.successes ? f.purchases / f.successes : 0
  return { success, purchase }
})

/** 日生成汇总（近 7 天） */
const daily7 = computed(() => daily.value.slice(-7))
const daily7Total = computed(() => daily7.value.reduce((s, d) => s + (d.total || 0), 0))
const daily7Success = computed(() => daily7.value.reduce((s, d) => s + (d.successes || 0), 0))
const daily7Rate = computed(() => (daily7Total.value ? daily7Success.value / daily7Total.value : 0))

/** 热门模板占比（按总量最大归一化） */
const topMax = computed(() => Math.max(1, ...topTemplates.value.map((t) => t.total || 0)))
function topPct(total: number): number {
  return Math.min(100, Math.round(((total || 0) / topMax.value) * 100))
}

/** Agent 汇总行（加权） */
const agentSummary = computed(() => {
  const list = agentStats.value
  if (!list.length) return null
  const total = list.reduce((s, a) => s + a.total, 0)
  const ok = list.reduce((s, a) => s + a.total * a.okRate, 0)
  const degrade = list.reduce((s, a) => s + a.total * a.degradeRate, 0)
  const fail = list.reduce((s, a) => s + a.total * a.failRate, 0)
  return {
    total,
    okRate: total ? ok / total : 0,
    degradeRate: total ? degrade / total : 0,
    failRate: total ? fail / total : 0,
  }
})

// ============ 自动刷新（30s 轮询） ============
const lastRefresh = ref('')
const timer = ref<number | null>(null)
const AUTO_REFRESH_MS = 30_000

function refreshAll() {
  lastRefresh.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  loadAll()
}
function startAutoRefresh() {
  if (timer.value) return
  lastRefresh.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  loadAll()
  timer.value = window.setInterval(() => {
    lastRefresh.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
    loadAll()
  }, AUTO_REFRESH_MS)
}
function stopAutoRefresh() {
  if (timer.value) {
    window.clearInterval(timer.value)
    timer.value = null
  }
}

onMounted(startAutoRefresh)
onUnmounted(stopAutoRefresh)
</script>

<template>
  <div class="dashboard">
    <!-- 日期/窗口筛选 -->
    <div class="dash-filter">
      <span class="fl-label">日期范围</span>
      <el-date-picker
        v-model="dateRange"
        type="daterange"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        value-format="YYYY-MM-DD"
        style="width: 260px"
        @change="onRangeChange"
      />
      <el-select v-model="hours" style="width: 130px" @change="onHoursChange">
        <el-option :value="24" label="近 24h" />
        <el-option :value="72" label="近 72h" />
        <el-option :value="168" label="近 7 天" />
      </el-select>
      <el-button type="primary" @click="loadBiz">查询</el-button>
      <span v-if="lastRefresh" class="last-refresh">上次刷新 {{ lastRefresh }}（30s 自动刷新）</span>
    </div>

    <!-- 报告级 KPI 摘要 -->
    <el-row :gutter="16" class="kpi-row" v-loading="loadingSummary">
      <el-col :span="6">
        <el-card shadow="never" class="dash-card kpi-card">
          <div class="kpi-label">报告总量</div>
          <div class="kpi-value">{{ reportTotal }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never" class="dash-card kpi-card">
          <div class="kpi-label">生成成功</div>
          <div class="kpi-value" style="color: #67c23a">{{ reportSuccess }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never" class="dash-card kpi-card">
          <div class="kpi-label">生成失败 / 待处理</div>
          <div class="kpi-value">
            <span style="color: #f56c6c">{{ reportFail }}</span>
            <span class="kpi-sep">/</span>
            <span style="color: #e6a23c">{{ reportPendingCount }}</span>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never" class="dash-card kpi-card">
          <div class="kpi-label">平均耗时(ms)</div>
          <div class="kpi-value">{{ reportAvgMs || '-' }}</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 转化漏斗 / 日生成量 / 热门模板 -->
    <el-row :gutter="16" class="kpi-row">
      <el-col :span="8">
        <el-card shadow="never" class="dash-card" v-loading="loadingBiz">
          <template #header>转化漏斗</template>
          <div v-if="funnel" class="funnel">
            <div class="funnel-step">
              <div class="funnel-row"><span>生成</span><b>{{ funnel.generates }}</b></div>
              <el-progress :percentage="100" :show-text="false" :stroke-width="14" color="#409eff" />
            </div>
            <div class="funnel-step">
              <div class="funnel-row"><span>成功（{{ pct(funnelRate.success) }}）</span><b>{{ funnel.successes }}</b></div>
              <el-progress :percentage="Math.round(funnelRate.success * 100)" :show-text="false" :stroke-width="14" color="#67c23a" />
            </div>
            <div class="funnel-step">
              <div class="funnel-row"><span>付费（{{ pct(funnelRate.purchase) }}）</span><b>{{ funnel.purchases }}</b></div>
              <el-progress :percentage="Math.round(funnelRate.purchase * 100)" :show-text="false" :stroke-width="14" color="#e6a23c" />
            </div>
            <div class="funnel-row"><span>评分</span><b>{{ funnel.ratings }}</b></div>
          </div>
          <el-empty v-else description="暂无数据" :image-size="60" />
        </el-card>
      </el-col>

      <!-- 日生成量 -->
      <el-col :span="8">
        <el-card shadow="never" class="dash-card" v-loading="loadingBiz">
          <template #header>日生成量（近 7 天）</template>
          <div class="daily-sum">
            <div>总生成 <b>{{ daily7Total }}</b></div>
            <div>成功 <b style="color:#67c23a">{{ daily7Success }}</b></div>
            <div>成功率 <b style="color:#409eff">{{ pct(daily7Rate) }}</b></div>
          </div>
          <el-table :data="daily7" size="small" max-height="220">
            <el-table-column prop="day" label="日期" width="100" />
            <el-table-column prop="total" label="生成" />
            <el-table-column prop="successes" label="成功" />
            <el-table-column prop="purchases" label="付费" width="70" />
            <el-table-column label="成功率" width="80">
              <template #default="{ row }">
                <span :style="{ color: row.successRate && row.successRate < 0.9 ? '#e6a23c' : '#67c23a' }">
                  {{ pct(row.successRate ?? (row.total ? row.successes / row.total : 0)) }}
                </span>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>

      <!-- 热门模板 -->
      <el-col :span="8">
        <el-card shadow="never" class="dash-card" v-loading="loadingBiz">
          <template #header>热门模板 TOP10</template>
          <el-table :data="topTemplates" size="small" max-height="280">
            <el-table-column type="index" label="#" width="36" />
            <el-table-column label="模板" min-width="130">
              <template #default="{ row }">
                <div class="name-cell">
                  <span class="name-main">{{ tplName(row.templateCode) }}</span>
                  <span class="name-sub">{{ row.templateCode }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="占比" min-width="90">
              <template #default="{ row }">
                <el-progress :percentage="topPct(row.total)" :show-text="false" :stroke-width="8" color="#409eff" />
              </template>
            </el-table-column>
            <el-table-column prop="total" label="次数" width="60" />
            <el-table-column label="成功" width="60">
              <template #default="{ row }"><span style="color:#67c23a">{{ row.successes }}</span></template>
            </el-table-column>
            <el-table-column label="成功率" width="70">
              <template #default="{ row }">
                <span :style="{ color: row.total && row.successes / row.total < 0.9 ? '#e6a23c' : '#67c23a' }">
                  {{ pct(row.total ? row.successes / row.total : 0) }}
                </span>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <!-- Agent 执行统计（P3） -->
    <el-card shadow="never" class="dash-card" style="margin-top: 16px">
      <template #header>Agent 执行质量</template>
      <div v-if="agentSummary" class="agent-summary">
        <span>执行量 <b>{{ agentSummary.total }}</b></span>
        <span>OK 率 <b style="color:#67c23a">{{ pct(agentSummary.okRate) }}</b></span>
        <span>降级率 <b style="color:#e6a23c">{{ pct(agentSummary.degradeRate) }}</b></span>
        <span>失败率 <b style="color:#f56c6c">{{ pct(agentSummary.failRate) }}</b></span>
      </div>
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
        <el-table-column prop="outputLength" label="输出长度" width="100" />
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
      <div class="pager-bar">
        <el-pagination
          v-model:current-page="execPage"
          v-model:page-size="execSize"
          :total="execTotal"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadExecutions"
          @size-change="searchExecutions"
        />
      </div>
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
.last-refresh {
  font-size: 12px;
  color: #94a3b8;
  margin-left: auto;
}
.kpi-row {
  margin-bottom: 16px;
}
.kpi-card {
  text-align: center;
}
.kpi-label {
  font-size: 12px;
  color: #64748b;
  margin-bottom: 6px;
}
.kpi-value {
  font-size: 26px;
  font-weight: 700;
  color: #1f2937;
}
.kpi-sep {
  margin: 0 4px;
  color: #cbd5e1;
  font-weight: 400;
}
.dash-card {
  border-radius: 8px;
  display: flex;
  flex-direction: column;
}
.funnel-step {
  margin-bottom: 10px;
}
.funnel-row {
  display: flex;
  justify-content: space-between;
  padding: 4px 0;
  font-size: 13px;
}
.daily-sum {
  display: flex;
  gap: 16px;
  font-size: 13px;
  margin-bottom: 8px;
}
.agent-summary {
  display: flex;
  gap: 24px;
  font-size: 13px;
  margin-bottom: 12px;
  padding: 10px 14px;
  background: #f8fafc;
  border-radius: 6px;
}
.pager-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
