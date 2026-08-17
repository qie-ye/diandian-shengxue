import { apiFetch, getToken, clearAuth } from '@/api/http'

/** 报告记录（投影，不含 HTML 大字段） */
export interface ReportRecord {
  taskId: string
  templateCode: string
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

export function listReportRecords(status?: string, templateCode?: string, reviewStatus?: string, limit = 100): Promise<ReportRecord[]> {
  const q = new URLSearchParams()
  if (status) q.set('status', status)
  if (templateCode) q.set('templateCode', templateCode)
  if (reviewStatus) q.set('reviewStatus', reviewStatus)
  q.set('limit', String(limit))
  return apiFetch<ReportRecord[]>(`/api/admin/report/records?${q.toString()}`)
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

export function listInterventions(status?: string, limit = 100): Promise<Intervention[]> {
  const q = new URLSearchParams()
  if (status) q.set('status', status)
  q.set('limit', String(limit))
  return apiFetch<Intervention[]>(`/api/admin/report/interventions?${q.toString()}`)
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
