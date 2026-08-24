import { apiFetch } from '@/api/http'

/**
 * 模板编排平台（ATB）builder 域 API 封装（API 设计 §二 21 接口）。
 * 组件栏/Agent 发现/模板生命周期全走 /api/admin/builder/**。
 */

// ========== 页面级主题（Schema §七：树根 page.themeId 关联 t_report_theme） ==========

export interface AtbTheme {
  id: number
  code: string
  name: string
}

export async function fetchThemes(): Promise<AtbTheme[]> {
  return apiFetch<AtbTheme[]>('/api/admin/builder/themes')
}

// ========== 组件栏契约（#1） ==========

/** 组件栏分组 */
export interface ComponentGroup {
  category: string
  name: string
  components: ComponentContract[]
}

/** 组件契约（编辑器 DTO：已剔 template 片段，含 version） */
export interface ComponentContract {
  componentCode: string
  name: string
  category: string
  description?: string
  icon?: string
  container: boolean
  allowedChildren: string[]
  defaultProps: Record<string, unknown>
  propsSchema: Record<string, unknown>
  dataSchema: Record<string, unknown>
  styleSchema: Record<string, unknown>
  sampleData?: unknown
  version: string
}

export async function fetchComponents(category?: string): Promise<{ groups: ComponentGroup[] }> {
  const q = category ? `?category=${encodeURIComponent(category)}` : ''
  return apiFetch(`/api/admin/builder/components${q}`)
}

// ========== Agent 发现（#4 + references） ==========

export interface AgentInfo {
  agentCode: string
  agentName: string
  module: string
  description?: string
  promptVersion: string
  outputSchema: Record<string, unknown> | string | null
  outputKeys: string[]
  referencedByTemplates: number
}

export async function fetchAgents(module?: string): Promise<{ agents: AgentInfo[] }> {
  const q = module ? `?module=${encodeURIComponent(module)}` : ''
  return apiFetch(`/api/admin/builder/agents${q}`)
}

// ========== 模板（#6/#7/#8/#9） ==========

export interface AtbTemplate {
  id: number
  templateCode: string
  templateName: string
  category: string
  description?: string
  status: number
  version: string
  content: string
  agentConfig?: string | null
  publishedAt?: string | null
  createdAt: string
  updatedAt: string
}

export interface DraftOpenResult {
  content: string
  revision: number
  baseVersion: string
  hasDraft: boolean
}

export function createTemplate(payload: { templateCode: string; templateName: string; category: string }) {
  return apiFetch<AtbTemplate>('/api/admin/builder/templates', { method: 'POST', body: payload })
}

export function copyTemplate(templateCode: string, payload: { newCode: string; newName?: string }) {
  return apiFetch<AtbTemplate>(`/api/admin/builder/templates/${encodeURIComponent(templateCode)}/copy`, {
    method: 'POST',
    body: payload,
  })
}

export function deleteTemplate(templateCode: string) {
  return apiFetch<void>(`/api/admin/builder/templates/${encodeURIComponent(templateCode)}`, { method: 'DELETE' })
}

export function listTemplates(params: { page?: number; size?: number; category?: string; status?: number }) {
  const q = new URLSearchParams()
  q.set('page', String(params.page ?? 0))
  q.set('size', String(params.size ?? 20))
  if (params.category) q.set('category', params.category)
  if (params.status !== undefined) q.set('status', String(params.status))
  return apiFetch<{ content: AtbTemplate[]; total: number }>(`/api/admin/builder/templates/list?${q}`)
}

export function getTemplate(templateCode: string) {
  return apiFetch<AtbTemplate>(`/api/admin/builder/templates/${encodeURIComponent(templateCode)}`)
}

export function getDraft(templateCode: string) {
  return apiFetch<DraftOpenResult>(`/api/admin/builder/templates/${encodeURIComponent(templateCode)}/draft`)
}

// ========== 保存 / 校验（#2/#10） ==========

export interface SaveTemplateResult {
  templateCode: string
  baseVersion: string
  revision: number
  derivedAgentConfig: string | null
  validation: ValidationReport
}

export interface ValidationReport {
  issues: ValidationIssue[]
}

export interface ValidationIssue {
  level: 'HARD' | 'SOFT' | 'WARN'
  nodeId?: string | null
  componentCode?: string | null
  field?: string | null
  code: string
  message: string
}

export function saveTemplate(payload: { templateCode: string; name?: string; content: string; revision: number }) {
  return apiFetch<SaveTemplateResult>('/api/admin/builder/templates/save', { method: 'POST', body: payload })
}

export function validateTemplate(payload: { templateCode: string; content: string }) {
  return apiFetch<ValidationReport>('/api/admin/builder/templates/validate', { method: 'POST', body: payload })
}

// ========== 预览（#3） ==========

export interface RenderResult {
  html: string
  components: { nodeId?: string | null; componentCode?: string | null; status: string; error?: string | null }[]
  elapsedMs: number
}

export function previewTemplate(payload: {
  content?: string
  templateCode?: string
  source?: 'draft' | 'published'
  previewData?: Record<string, unknown>
  mockAgent?: boolean
}) {
  return apiFetch<RenderResult>('/api/admin/builder/render/preview', { method: 'POST', body: payload })
}

// ========== 发布 / 门禁 / 回滚 / 下线 / 冒烟（#5/#11/#12/#14/resmoke） ==========

export interface GateItem {
  type: string
  result: 'PASS' | 'FAIL'
  message: string
}

export interface GateResult {
  passed: boolean
  items: GateItem[]
}

export interface PublishResult {
  templateCode: string
  version: string
  smokeRunId: string
  publishedAt: string
  gate: GateResult
}

export function publishTemplate(payload: { templateCode: string; baseVersion: string; revision: number }) {
  return apiFetch<PublishResult>(`/api/admin/builder/templates/${encodeURIComponent(payload.templateCode)}/publish`, {
    method: 'POST',
    body: { baseVersion: payload.baseVersion, revision: payload.revision },
  })
}

export function publishGate(templateCode: string) {
  return apiFetch<GateResult>(`/api/admin/builder/templates/${encodeURIComponent(templateCode)}/publish-gate`, {
    method: 'POST',
  })
}

export function rollbackTemplate(payload: { templateCode: string; targetVersion?: string; reason?: string }) {
  return apiFetch<PublishResult>(`/api/admin/builder/templates/${encodeURIComponent(payload.templateCode)}/rollback`, {
    method: 'POST',
    body: { targetVersion: payload.targetVersion, reason: payload.reason },
  })
}

export function offlineTemplate(templateCode: string) {
  return apiFetch<void>(`/api/admin/builder/templates/${encodeURIComponent(templateCode)}/offline`, { method: 'POST' })
}

export function resmokeTemplate(templateCode: string, version: string) {
  return apiFetch<string>(`/api/admin/builder/templates/${encodeURIComponent(templateCode)}/resmoke`, {
    method: 'POST',
    body: { version },
  })
}

// ========== 版本时间线 / 引用（#13/#15） ==========

export interface AtbTemplateVersion {
  id: number
  templateId: number
  templateCode: string
  version: string
  content: string
  componentRefs?: string | null
  agentConfig?: string | null
  smokeStatus: 'NOT_RUN' | 'RUNNING' | 'PASS' | 'WARN' | 'FAIL'
  smokeAt?: string | null
  smokeRunId?: string | null
  publishedAt?: string | null
  createdAt: string
}

export function listTemplateVersions(templateCode: string) {
  return apiFetch<AtbTemplateVersion[]>(`/api/admin/builder/templates/${encodeURIComponent(templateCode)}/versions`)
}

export function getTemplateReferences(templateCode: string) {
  return apiFetch<{ templateId: number; templateCode: string; status: number; version: string; components: string[]; agents: string[] }>(
    `/api/admin/builder/templates/${encodeURIComponent(templateCode)}/references`,
  )
}
