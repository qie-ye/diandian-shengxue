<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listReportRecords,
  getReportHtml,
  listInterventions,
  countPendingInterventions,
  resolveIntervention,
  releaseReport,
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
const templateFilter = ref('')
const reviewFilter = ref('')

async function loadRecords() {
  loadingRecords.value = true
  try {
    records.value = await listReportRecords(statusFilter.value || undefined, templateFilter.value || undefined, reviewFilter.value || undefined, 200)
  } catch (e: any) {
    ElMessage.error(e?.message || '报告记录加载失败')
  } finally {
    loadingRecords.value = false
  }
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

async function loadPendingReviews() {
  loadingPending.value = true
  try {
    pendingReviews.value = await listReportRecords(undefined, undefined, 'PENDING', 200)
  } catch (e: any) {
    ElMessage.error(e?.message || '待审核列表加载失败')
  } finally {
    loadingPending.value = false
  }
}

// ============ 人工干预站内信 ============
const interventions = ref<Intervention[]>([])
const loadingInterventions = ref(false)
const pendingCount = ref(0)
const interventionFilter = ref('')

async function loadInterventions() {
  loadingInterventions.value = true
  try {
    interventions.value = await listInterventions(interventionFilter.value || undefined, 200)
  } catch (e: any) {
    ElMessage.error(e?.message || '干预站内信加载失败')
  } finally {
    loadingInterventions.value = false
  }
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
      `确认已处理该干预站内信？\n${row.degradedSections ? '缺失板块：' + row.degradedSections : ''}`,
      '标记已处理',
      { confirmButtonText: '已处理', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await resolveIntervention(row.id)
    ElMessage.success('已标记处理')
    await Promise.all([loadInterventions(), loadPendingCount(), reportPending.refresh()])
  } catch (e: any) {
    ElMessage.error(e?.message || '操作失败')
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
        <el-table :data="pendingReviews" v-loading="loadingPending" size="small" max-height="600">
          <el-table-column prop="taskId" label="taskId" min-width="200" />
          <el-table-column prop="templateCode" label="模板" width="150" />
          <el-table-column prop="reportTitle" label="报告名" min-width="180" show-overflow-tooltip />
          <el-table-column prop="studentId" label="学生ID" width="90" />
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
        <el-empty v-if="!pendingReviews.length && !loadingPending" description="暂无待审核报告" />
      </el-tab-pane>

      <!-- 报告记录 -->
      <el-tab-pane label="报告记录">
        <div class="filter-bar">
          <el-select v-model="statusFilter" placeholder="状态" clearable style="width: 150px" @change="loadRecords">
            <el-option label="成功" value="SUCCESS" />
            <el-option label="失败" value="FAILED" />
            <el-option label="生成中" value="GENERATING" />
            <el-option label="待处理" value="PENDING" />
          </el-select>
          <el-select v-model="reviewFilter" placeholder="审核状态" clearable style="width: 150px" @change="loadRecords">
            <el-option label="待审核" value="PENDING" />
            <el-option label="已放行" value="APPROVED" />
            <el-option label="自动放行" value="AUTO_RELEASED" />
          </el-select>
          <el-input v-model="templateFilter" placeholder="模板编码（模糊）" clearable style="width: 220px" @keyup.enter="loadRecords" />
          <el-button type="primary" @click="loadRecords">查询</el-button>
          <el-button @click="loadRecords">刷新</el-button>
        </div>
        <el-table :data="records" v-loading="loadingRecords" size="small" max-height="600">
          <el-table-column prop="taskId" label="taskId" min-width="200">
            <template #default="{ row }">
              <el-link type="primary" @click="openPreview(row)">{{ row.taskId }}</el-link>
            </template>
          </el-table-column>
          <el-table-column prop="templateCode" label="模板" width="150" />
          <el-table-column prop="reportTitle" label="报告名" min-width="180" show-overflow-tooltip />
          <el-table-column prop="studentId" label="学生ID" width="90" />
          <el-table-column prop="userId" label="用户ID" width="90" />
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
          <el-table-column prop="rating" label="评分" width="70">
            <template #default="{ row }">{{ row.rating ?? '-' }}</template>
          </el-table-column>
          <el-table-column prop="realComputeMs" label="耗时(ms)" width="90">
            <template #default="{ row }">{{ row.realComputeMs ?? '-' }}</template>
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
      </el-tab-pane>

      <!-- 人工干预站内信 -->
      <el-tab-pane>
        <template #label>
          <span>人工干预</span>
          <el-badge v-if="reportPending.interventionCount > 0" :value="reportPending.interventionCount" :max="99" class="tab-badge" />
        </template>
        <div class="filter-bar">
          <el-select v-model="interventionFilter" placeholder="状态" clearable style="width: 150px" @change="loadInterventions">
            <el-option label="待处理" value="PENDING" />
            <el-option label="已处理" value="RESOLVED" />
          </el-select>
          <el-button @click="loadInterventions">刷新</el-button>
        </div>
        <el-table :data="interventions" v-loading="loadingInterventions" size="small" max-height="600">
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="taskId" label="taskId" min-width="200" />
          <el-table-column prop="templateCode" label="模板" width="150" />
          <el-table-column prop="studentId" label="学生ID" width="90" />
          <el-table-column prop="degradedSections" label="缺失/降级板块" min-width="220" show-overflow-tooltip />
          <el-table-column prop="reason" label="原因" min-width="180" show-overflow-tooltip />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 'PENDING' ? 'danger' : 'info'">{{ row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="handledBy" label="处理人" width="100">
            <template #default="{ row }">{{ row.handledBy || '-' }}</template>
          </el-table-column>
          <el-table-column prop="createdAt" label="时间" width="170" />
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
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
      </el-tab-pane>
    </el-tabs>

    <!-- 报告预览弹窗（iframe srcdoc 渲染完整报告） -->
    <el-dialog v-model="previewDialog" :title="`报告预览：${previewTitle}`" width="85%" top="4vh">
      <div v-loading="previewLoading" style="height: 76vh; border: 1px solid #e5e7eb; border-radius: 6px; overflow: hidden;">
        <iframe :srcdoc="previewHtml" style="width: 100%; height: 100%; border: none;" sandbox="allow-same-origin" />
      </div>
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
</style>
