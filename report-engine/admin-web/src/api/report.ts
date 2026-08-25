import { apiFetch, getToken, clearAuth } from '@/api/http'
import type { PageResult } from '@/api/http'

/** 报告记录（投影，不含 HTML 大字段） */
export interface ReportRecord {
  taskId: string
  templateCode: string
  /** 模板中文名（后端按 templateCode 关联 t_report_template 补充） */
  templateName?: string | null
  /** 小程序用户昵称（后端按 userId 关联 member_user 补充；未打通时为空） */
  userName?: string | null
  studentId: number
  userId: number
  level: number
  status: string
  reportTitle: string
  pdfUrl: string | null
  totalCostMs: number | null
  realComputeMs: number | null
  rating: number | null
  visibleTime: number | null
  reviewStatus: string | null
  reviewUntil: number | null
  reviewedBy: string | null
  reviewedAt: string | null
  createdAt: string
  updatedAt: string
}

/** 人工干预站内信 */
export interface Intervention {
  id: number
  taskId: string
  templateCode: string
  /** 模板中文名（后端补充） */
  templateName?: string | null
  /** 小程序用户昵称（后端补充） */
  userName?: string | null
  studentId: number
  userId: number
  degradedSections: string | null
  reason: string | null
  status: 'PENDING' | 'RESOLVED'
  message: string | null
  handledBy: string | null
  handledAt: string | null
  createdAt: string
  updatedAt: string
}

export function listReportRecords(
  status?: string,
  templateCode?: string,
  reviewStatus?: string,
  page = 0,
  size = 50,
  taskId?: string,
  startDate?: string,
  endDate?: string,
  templateKeyword?: string,
): Promise<PageResult<ReportRecord>> {
  const q = new URLSearchParams()
  if (status) q.set('status', status)
  if (templateCode) q.set('templateCode', templateCode)
  if (reviewStatus) q.set('reviewStatus', reviewStatus)
  q.set('page', String(page))
  q.set('size', String(size))
  if (taskId) q.set('taskId', taskId)
  if (startDate) q.set('startDate', startDate)
  if (endDate) q.set('endDate', endDate)
  if (templateKeyword) q.set('templateKeyword', templateKeyword)
  return apiFetch<PageResult<ReportRecord>>(`/api/admin/report/records?${q.toString()}`)
}

/** 运营放行：审核中(PENDING)的报告立即对用户可见 */
export function releaseReport(taskId: string): Promise<void> {
  return apiFetch<void>(`/api/admin/report/records/${taskId}/release`, { method: 'POST' })
}

/** 拉取报告完整 HTML（带鉴权头，供 iframe srcdoc 渲染） */
export async function getReportHtml(taskId: string): Promise<string> {
  const token = getToken()
  const resp = await fetch(`/api/admin/report/records/${taskId}/html`, {
    headers: { Authorization: token ? `Bearer ${token}` : '' },
  })
  if (resp.status === 401) {
    clearAuth()
    window.location.href = '/admin/login'
    throw new Error('登录已过期，请重新登录')
  }
  if (!resp.ok) throw new Error(`加载报告失败(${resp.status})`)
  return await resp.text()
}

export function listInterventions(status?: string, page = 0, size = 50, keyword?: string): Promise<PageResult<Intervention>> {
  const q = new URLSearchParams()
  if (status) q.set('status', status)
  q.set('page', String(page))
  q.set('size', String(size))
  if (keyword) q.set('keyword', keyword)
  return apiFetch<PageResult<Intervention>>(`/api/admin/report/interventions?${q.toString()}`)
}

export function countPendingInterventions(): Promise<{ count: number }> {
  return apiFetch<{ count: number }>('/api/admin/report/interventions/count-pending')
}

/** 待审核报告数（管理端红点/角标） */
export function countPendingReviews(): Promise<{ count: number }> {
  return apiFetch<{ count: number }>('/api/admin/report/records/count-pending-reviews')
}

export function resolveIntervention(id: number): Promise<void> {
  return apiFetch<void>(`/api/admin/report/interventions/${id}/resolve`, { method: 'POST' })
}

/** 运营人工编辑报告 HTML（修复降级内容，同时关联干预站内信置 RESOLVED） */
export function saveReportHtml(taskId: string, html: string): Promise<void> {
  return apiFetch<void>(`/api/admin/report/records/${taskId}/html`, { method: 'PUT', body: { html } })
}

/** 降级板块重新生成结果 */
export interface RegenerateResult {
  success: boolean
  html: string
  regeneratedSections: string[]
  stillDegraded: string[]
  message: string
}

/** 重新生成降级板块（从数据快照恢复上下文，重跑 AI → 整篇重渲染） */
export function regenerateDegraded(taskId: string): Promise<RegenerateResult> {
  return apiFetch<RegenerateResult>(`/api/admin/report/records/${taskId}/regenerate`, { method: 'POST' })
}
