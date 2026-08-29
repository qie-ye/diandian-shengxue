<script setup lang="ts">
import { ref, onMounted, onUnmounted, computed, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listReportRecords,
  getReportHtml,
  listInterventions,
  countPendingInterventions,
  resolveIntervention,
  releaseReport,
  saveReportHtml,
  regenerateDegraded,
} from '@/api/report'
import type { ReportRecord, Intervention } from '@/api/report'
import { useAuthStore } from '@/stores/auth'
import { useReportPendingStore } from '@/stores/reportPending'

const auth = useAuthStore()
const canEdit = auth.can('admin')
const reportPending = useReportPendingStore()

// ============ 报告记录 ============
const records = ref<ReportRecord[]>([])
const loadingRecords = ref(false)
const statusFilter = ref('')
const templateKeyword = ref('')
const reviewFilter = ref('')
const taskIdFilter = ref('')
const dateRange = ref<[string, string] | null>(null)
/** taskId 列显隐（可勾选开关，默认显示；选择持久化到本地） */
const showTaskIdCol = ref(localStorage.getItem('reportRecords.showTaskId') !== '0')
watch(showTaskIdCol, (v) => localStorage.setItem('reportRecords.showTaskId', v ? '1' : '0'))
// 报告记录分页状态（独立）
const recordsPage = ref(1)
const recordsSize = ref(50)
const recordsTotal = ref(0)
let recordsReqSeq = 0

async function loadRecords() {
  const seq = ++recordsReqSeq
  loadingRecords.value = true
  try {
    // API page 0 基：UI currentPage - 1
    const res = await listReportRecords(
      statusFilter.value || undefined,
      undefined,
      reviewFilter.value || undefined,
      recordsPage.value - 1,
      recordsSize.value,
      taskIdFilter.value || undefined,
      dateRange.value?.[0],
      dateRange.value?.[1],
      templateKeyword.value || undefined,
    )
    if (seq !== recordsReqSeq) return // 请求乱序：旧请求不覆盖新结果
    records.value = res.content
    recordsTotal.value = res.total
  } catch (e: any) {
    if (seq !== recordsReqSeq) return
    ElMessage.error(e?.message || '报告记录加载失败')
  } finally {
    if (seq === recordsReqSeq) loadingRecords.value = false
  }
}

function searchRecords() {
  recordsPage.value = 1 // 筛选变化回第一页
  loadRecords()
}
function resetRecords() {
  statusFilter.value = ''
  templateKeyword.value = ''
  reviewFilter.value = ''
  taskIdFilter.value = ''
  dateRange.value = null
  recordsPage.value = 1
  loadRecords()
}

// ============ 报告 HTML 预览（iframe srcdoc） ============
const previewDialog = ref(false)
const previewHtml = ref('')
const previewTitle = ref('')
const previewLoading = ref(false)

async function openPreview(row: ReportRecord) {
  previewDialog.value = true
  previewTitle.value = row.reportTitle || row.taskId
  previewHtml.value = ''
  previewLoading.value = true
  try {
    previewHtml.value = await getReportHtml(row.taskId)
  } catch (e: any) {
    ElMessage.error(e?.message || '预览加载失败')
  } finally {
    previewLoading.value = false
  }
}

// ============ 待审核工作台（运营审核） ============
const pendingReviews = ref<ReportRecord[]>([])
const loadingPending = ref(false)
// 待审核分页状态（独立）
const pendingPage = ref(1)
const pendingSize = ref(50)
const pendingTotal = ref(0)
let pendingReqSeq = 0

async function loadPendingReviews(silent = false) {
  const seq = ++pendingReqSeq
  if (!silent) loadingPending.value = true
  try {
    const res = await listReportRecords(undefined, undefined, 'PENDING', pendingPage.value - 1, pendingSize.value)
    if (seq !== pendingReqSeq) return
    pendingReviews.value = res.content
    pendingTotal.value = res.total
  } catch (e: any) {
    if (seq !== pendingReqSeq) return
    if (!silent) ElMessage.error(e?.message || '待审核列表加载失败')
  } finally {
    if (!silent && seq === pendingReqSeq) loadingPending.value = false
  }
}

// 待审核列表轮询：与角标同频 30s，静默刷新（报告生成完成进入待审核后无需手动刷新页面）
const PENDING_POLL_MS = 30_000
let pendingPollTimer: number | null = null
onUnmounted(() => {
  if (pendingPollTimer !== null) {
    window.clearInterval(pendingPollTimer)
    pendingPollTimer = null
  }
})

function searchPendingReviews() {
  pendingPage.value = 1 // size 变化回第一页
  loadPendingReviews()
}

// ============ 人工干预站内信 ============
const interventions = ref<Intervention[]>([])
const loadingInterventions = ref(false)
const pendingCount = ref(0)
const interventionFilter = ref('')
const interventionKeyword = ref('')
// 人工干预分页状态（独立）
const interventionsPage = ref(1)
const interventionsSize = ref(50)
const interventionsTotal = ref(0)
let interventionsReqSeq = 0

async function loadInterventions() {
  const seq = ++interventionsReqSeq
  loadingInterventions.value = true
  try {
    const res = await listInterventions(
      interventionFilter.value || undefined,
      interventionsPage.value - 1,
      interventionsSize.value,
      interventionKeyword.value || undefined,
    )
    if (seq !== interventionsReqSeq) return
    interventions.value = res.content
    interventionsTotal.value = res.total
  } catch (e: any) {
    if (seq !== interventionsReqSeq) return
    ElMessage.error(e?.message || '干预站内信加载失败')
  } finally {
    if (seq === interventionsReqSeq) loadingInterventions.value = false
  }
}

function searchInterventions() {
  interventionsPage.value = 1 // 筛选变化回第一页
  loadInterventions()
}

async function loadPendingCount() {
  try {
    const r = await countPendingInterventions()
    pendingCount.value = r.count
  } catch {
    pendingCount.value = 0
  }
}

async function handleResolve(row: Intervention) {
  try {
    await ElMessageBox.confirm(
      '确认已处理该干预站内信？',
      '标记已处理',
      { confirmButtonText: '已处理', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await resolveIntervention(row.id)
    ElMessage.success('已标记处理')
    // 删除后页码回退：若当前页只剩这一条且不在第一页，回退一页避免永久空页
    if (interventions.value.length === 1 && interventionsPage.value > 1) {
      interventionsPage.value--
    }
    await Promise.all([loadInterventions(), loadPendingCount(), reportPending.refresh()])
  } catch (e: any) {
    ElMessage.error(e?.message || '操作失败')
  }
}

// ============ 人工编辑报告 HTML（修复降级内容） ============
const editDialog = ref(false)
const editTaskId = ref('')
const editHtml = ref('')
const editLoading = ref(false)
const editSaving = ref(false)
const regenerating = ref(false)

/** 高亮降级板块的注入 CSS（注入 iframe 预览中） */
const HIGHLIGHT_CSS = `
<style id="degraded-highlight">
.degraded, .fallback-text, .fallback-card {
  outline: 3px solid #f56c6c !important;
  outline-offset: 2px !important;
  background: #fef0f0 !important;
  position: relative;
}
.degraded::before, .fallback-text::before, .fallback-card::before {
  content: '⚠ 降级内容 — 需人工修改';
  display: block;
  color: #f56c6c;
  font-weight: bold;
  font-size: 12px;
  margin-bottom: 6px;
  padding: 4px 8px;
  background: #fde2e2;
  border-radius: 4px;
}
</style>
`

/** computed: 为预览 HTML 注入降级高亮样式 */
const editPreviewHtml = computed(() => {
  const html = editHtml.value
  if (!html) return ''
  if (/<\/head>/i.test(html)) {
    return html.replace(/<\/head>/i, HIGHLIGHT_CSS + '</head>')
  }
  return HIGHLIGHT_CSS + html
})

async function openEdit(row: Intervention) {
  editDialog.value = true
  editTaskId.value = row.taskId
  editHtml.value = ''
  editLoading.value = true
  try {
    editHtml.value = await getReportHtml(row.taskId)
  } catch (e: any) {
    ElMessage.error(e?.message || '报告内容加载失败')
  } finally {
    editLoading.value = false
  }
}

async function handleSaveHtml() {
  if (!editHtml.value.trim()) {
    ElMessage.warning('HTML 内容不能为空')
    return
  }
  editSaving.value = true
  try {
    await saveReportHtml(editTaskId.value, editHtml.value)
    ElMessage.success('报告内容已保存，关联干预已标记处理')
    editDialog.value = false
    await Promise.all([loadInterventions(), loadPendingCount(), reportPending.refresh()])
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    editSaving.value = false
  }
}

async function handleRegenerate() {
  regenerating.value = true
  try {
    const result = await regenerateDegraded(editTaskId.value)
    editHtml.value = result.html
    let msg = result.message
    if (result.stillDegraded.length > 0) {
      ElMessage.warning(msg)
    } else {
      ElMessage.success(msg)
    }
  } catch (e: any) {
    ElMessage.error(e?.message || '重新生成失败')
  } finally {
    regenerating.value = false
  }
}

// ============ 运营审核：放行 ============
async function handleRelease(row: ReportRecord) {
  try {
    await ElMessageBox.confirm(
      `确认放行该报告？放行后用户立即可见。\n${row.reportTitle || row.taskId}`,
      '运营放行',
      { confirmButtonText: '放行', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await releaseReport(row.taskId)
    ElMessage.success('已放行')
    await Promise.all([loadPendingReviews(), loadRecords(), reportPending.refresh()])
  } catch (e: any) {
    ElMessage.error(e?.message || '放行失败')
  }
}

onMounted(async () => {
  await Promise.all([loadRecords(), loadPendingReviews(), loadInterventions(), loadPendingCount(), reportPending.refresh()])
  pendingPollTimer = window.setInterval(() => {
    if (!document.hidden) loadPendingReviews(true)
  }, PENDING_POLL_MS)
})

function statusType(status: string): 'success' | 'danger' | 'warning' | 'info' {
  switch (status) {
    case 'SUCCESS': return 'success'
    case 'FAILED': return 'danger'
    case 'PENDING':
    case 'GENERATING': return 'warning'
    default: return 'info'
  }
}

function reviewLabel(s: string): string {
  switch (s) {
    case 'PENDING': return '待审核'
    case 'APPROVED': return '已放行'
    case 'AUTO_RELEASED': return '自动放行'
    default: return s
  }
}

function reviewUntilText(row: ReportRecord): string {
  if (!row.reviewUntil) return '-'
  return new Date(row.reviewUntil).toLocaleString('zh-CN', { hour12: false })
}

/** 模板列显示：优先中文名，缺省回退编码（悬停可看编码） */
function templateLabel(row: { templateCode: string; templateName?: string | null }): string {
  return row.templateName || row.templateCode
}

/** 归属用户列显示：直接映射小程序用户昵称，缺省回退 userId */
function userLabel(row: { userId: number; userName?: string | null }): string {
  return row.userName || String(row.userId) || '-'
}
</script>

<template>
  <div class="report-page">
    <el-tabs>
      <!-- 待审核工作台（运营审核放行） -->
      <el-tab-pane>
        <template #label>
          <span>待审核</span>
          <el-badge v-if="reportPending.reviewCount > 0" :value="reportPending.reviewCount" :max="99" class="tab-badge" />
        </template>
        <div class="filter-bar">
          <span class="review-tip">生成完成后进入待审核，运营预览后放行即对用户可见；超时未放行自动放行（时长在运营配置·时间调节器调整）。</span>
          <el-button @click="loadPendingReviews" style="margin-left:auto;">刷新</el-button>
        </div>
        <el-table :data="pendingReviews" v-loading="loadingPending" size="small" max-height="560">
          <el-table-column prop="taskId" label="taskId" min-width="200" />
          <el-table-column label="模板" width="180" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tooltip :content="row.templateCode" placement="top" :disabled="!row.templateName">
                <span>{{ templateLabel(row) }}</span>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column label="归属用户" width="140" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tooltip :content="`userId: ${row.userId}`" placement="top" :disabled="!row.userName">
                <span>{{ userLabel(row) }}</span>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column prop="reportTitle" label="报告名" min-width="180" show-overflow-tooltip />
          <el-table-column prop="level" label="等级" width="70" />
          <el-table-column label="审核截止" width="170">
            <template #default="{ row }">{{ reviewUntilText(row) }}</template>
          </el-table-column>
          <el-table-column prop="createdAt" label="生成时间" width="170" />
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="primary" link @click="openPreview(row)">预览</el-button>
              <el-button size="small" type="success" link :disabled="!canEdit" @click="handleRelease(row)">放行</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="pager-bar">
          <el-pagination
            v-model:current-page="pendingPage"
            v-model:page-size="pendingSize"
            :total="pendingTotal"
            :page-sizes="[20, 50, 100]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadPendingReviews"
            @size-change="searchPendingReviews"
          />
        </div>
        <el-empty v-if="!pendingReviews.length && !loadingPending" description="暂无待审核报告" />
      </el-tab-pane>

      <!-- 报告记录 -->
      <el-tab-pane label="报告记录">
        <div class="filter-bar">
          <el-select v-model="statusFilter" placeholder="状态" clearable style="width: 130px" @change="searchRecords">
            <el-option label="成功" value="SUCCESS" />
            <el-option label="失败" value="FAILED" />
            <el-option label="生成中" value="GENERATING" />
            <el-option label="待处理" value="PENDING" />
          </el-select>
          <el-select v-model="reviewFilter" placeholder="审核状态" clearable style="width: 130px" @change="searchRecords">
            <el-option label="待审核" value="PENDING" />
            <el-option label="已放行" value="APPROVED" />
            <el-option label="自动放行" value="AUTO_RELEASED" />
          </el-select>
          <el-input v-model="templateKeyword" placeholder="模板编码/名称（模糊）" clearable style="width: 190px" @keyup.enter="searchRecords" @clear="searchRecords" />
          <el-input v-model="taskIdFilter" placeholder="taskId（精确）" clearable style="width: 240px" @keyup.enter="searchRecords" />
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            value-format="YYYY-MM-DD"
            style="width: 240px"
            @change="searchRecords"
          />
          <el-button type="primary" @click="searchRecords">查询</el-button>
          <el-button @click="resetRecords">重置</el-button>
          <el-checkbox v-model="showTaskIdCol" style="margin-left: 8px;">显示 taskId</el-checkbox>
        </div>
        <el-table :data="records" v-loading="loadingRecords" size="small" max-height="560">
          <el-table-column v-if="showTaskIdCol" prop="taskId" label="taskId" min-width="200">
            <template #default="{ row }">
              <el-link type="primary" @click="openPreview(row)">{{ row.taskId }}</el-link>
            </template>
          </el-table-column>
          <el-table-column label="模板" width="180" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tooltip :content="row.templateCode" placement="top" :disabled="!row.templateName">
                <span>{{ templateLabel(row) }}</span>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column label="归属用户" width="140" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tooltip :content="`userId: ${row.userId}`" placement="top" :disabled="!row.userName">
                <span>{{ userLabel(row) }}</span>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column prop="reportTitle" label="报告名" min-width="180" show-overflow-tooltip />
          <el-table-column label="状态" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="statusType(row.status)">{{ row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="审核" width="110">
            <template #default="{ row }">
              <el-tag
                v-if="row.reviewStatus"
                size="small"
                :type="row.reviewStatus === 'PENDING' ? 'warning' : row.reviewStatus === 'APPROVED' ? 'success' : 'info'"
              >{{ reviewLabel(row.reviewStatus) }}</el-tag>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column prop="createdAt" label="生成时间" width="170" />
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="primary" link @click="openPreview(row)">预览</el-button>
              <el-button
                v-if="row.reviewStatus === 'PENDING' && canEdit"
                size="small"
                type="success"
                link
                @click="handleRelease(row)"
              >放行</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!records.length && !loadingRecords" description="暂无报告记录">
          <el-button v-if="statusFilter || templateKeyword || reviewFilter || taskIdFilter || dateRange" size="small" type="primary" @click="resetRecords">
            重置筛选
          </el-button>
        </el-empty>
        <div class="pager-bar">
          <el-pagination
            v-model:current-page="recordsPage"
            v-model:page-size="recordsSize"
            :total="recordsTotal"
            :page-sizes="[20, 50, 100]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadRecords"
            @size-change="searchRecords"
          />
        </div>
      </el-tab-pane>
      <el-tab-pane>
        <template #label>
          <span>人工干预</span>
          <el-badge v-if="reportPending.interventionCount > 0" :value="reportPending.interventionCount" :max="99" class="tab-badge" />
        </template>
        <div class="filter-bar">
          <el-select v-model="interventionFilter" placeholder="状态" clearable style="width: 150px" @change="searchInterventions">
            <el-option label="待处理" value="PENDING" />
            <el-option label="已处理" value="RESOLVED" />
          </el-select>
          <el-input v-model="interventionKeyword" placeholder="taskId/模板编码/模板名称（模糊）" clearable style="width: 260px" @keyup.enter="searchInterventions" @clear="searchInterventions" />
          <el-button @click="loadInterventions">刷新</el-button>
        </div>
        <el-table :data="interventions" v-loading="loadingInterventions" size="small" max-height="560">
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="taskId" label="taskId" min-width="200" />
          <el-table-column label="模板" width="180" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tooltip :content="row.templateCode" placement="top" :disabled="!row.templateName">
                <span>{{ templateLabel(row) }}</span>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column label="归属用户" width="140" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tooltip :content="`userId: ${row.userId}`" placement="top" :disabled="!row.userName">
                <span>{{ userLabel(row) }}</span>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column label="缺失/降级板块" min-width="240">
            <template #default="{ row }">
              <template v-if="row.degradedSections">
                <el-tag
                  v-for="sec in row.degradedSections.split(',')"
                  :key="sec"
                  size="small"
                  type="danger"
                  effect="plain"
                  style="margin: 2px 4px 2px 0;"
                >{{ sec.trim() }}</el-tag>
              </template>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column label="原因" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">{{ row.reason || '-' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 'PENDING' ? 'danger' : 'info'">{{ row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="handledBy" label="处理人" width="100">
            <template #default="{ row }">{{ row.handledBy || '-' }}</template>
          </el-table-column>
          <el-table-column prop="createdAt" label="时间" width="170" />
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="row.status === 'PENDING' && canEdit"
                size="small"
                type="primary"
                link
                @click="openEdit(row)"
              >编辑内容</el-button>
              <el-button
                v-if="row.status === 'PENDING' && canEdit"
                size="small"
                type="success"
                link
                @click="handleResolve(row)"
              >标记已处理</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!interventions.length && !loadingInterventions" description="暂无干预站内信" />
        <div class="pager-bar">
          <el-pagination
            v-model:current-page="interventionsPage"
            v-model:page-size="interventionsSize"
            :total="interventionsTotal"
            :page-sizes="[20, 50, 100]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadInterventions"
            @size-change="searchInterventions"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 报告预览弹窗（iframe srcdoc 渲染完整报告） -->
    <el-dialog v-model="previewDialog" :title="`报告预览：${previewTitle}`" width="85%" top="4vh">
      <div v-loading="previewLoading" style="height: 76vh; border: 1px solid #e5e7eb; border-radius: 6px; overflow: hidden;">
        <iframe :srcdoc="previewHtml" style="width: 100%; height: 100%; border: none;" sandbox="allow-same-origin" />
      </div>
    </el-dialog>

    <!-- 报告 HTML 编辑弹窗（人工修复降级内容，左预览右编辑高亮） -->
    <el-dialog v-model="editDialog" :title="`编辑报告内容：${editTaskId}`" width="92%" top="3vh" class="edit-dialog">
      <div v-loading="editLoading" class="edit-split">
        <!-- 左：实时预览（内部滚动） -->
        <div class="preview-pane">
          <div class="pane-label">实时预览（降级板块已标红）</div>
          <iframe :srcdoc="editPreviewHtml" class="edit-iframe" sandbox="allow-same-origin" />
        </div>
        <!-- 右：HTML 编辑（内部滚动） -->
        <div class="edit-pane">
          <div class="pane-label">HTML 编辑（红色高亮区域为降级内容，需修改）</div>
          <el-input
            v-model="editHtml"
            type="textarea"
            placeholder="报告 HTML 内容"
            class="edit-textarea"
          />
        </div>
      </div>
      <template #footer>
        <el-button type="warning" :loading="regenerating" :disabled="editSaving || editLoading" @click="handleRegenerate">
          重新生成降级板块
        </el-button>
        <el-button @click="editDialog = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" :disabled="regenerating" @click="handleSaveHtml">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.report-page {
  padding: 16px 20px;
  background: #fff;
  border-radius: 8px;
  height: 100%;
}
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}
.review-tip {
  font-size: 12px;
  color: #94a3b8;
  line-height: 32px;
}
.tab-badge {
  margin-left: 6px;
}
.pager-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}

/* ============ 人工编辑弹窗：左右分栏 ============ */
.edit-split {
  display: flex;
  gap: 12px;
  height: 78vh;
}
.edit-pane,
.preview-pane {
  flex: 1 1 50%;
  min-width: 0;
  display: flex;
  flex-direction: column;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  overflow: hidden;
}
.pane-label {
  flex: 0 0 auto;
  padding: 8px 12px;
  font-size: 12px;
  color: #64748b;
  background: #f8fafc;
  border-bottom: 1px solid #e5e7eb;
}
/* 编辑 textarea 撑满右侧，内部滚动 */
.edit-textarea {
  flex: 1 1 auto;
  min-height: 0;
}
.edit-textarea :deep(.el-textarea__inner) {
  height: 100%;
  resize: none;
  border: none;
  border-radius: 0;
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', Menlo, monospace;
  font-size: 13px;
  line-height: 1.6;
}
/* 预览 iframe 撑满左侧 */
.edit-iframe {
  flex: 1 1 auto;
  width: 100%;
  min-height: 0;
  border: none;
  background: #fff;
}
</style>
