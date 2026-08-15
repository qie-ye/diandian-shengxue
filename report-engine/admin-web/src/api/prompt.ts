import { apiFetch } from '@/api/http'

/** Agent 列表项（含引用模板概览） */
export interface PromptListItem {
  agentCode: string
  module: string
  agentName: string
  version: string
  references: TemplateRef[]
}

/** 引用模板 */
export interface TemplateRef {
  templateId: number
  templateCode: string
  templateName: string
  category: string
  status: number
  reportId: number | null
  channel: string | null
  snapshotBuilder: string | null
  online: boolean
}

/** 当前发布版 + 草稿 */
export interface PromptCurrent {
  agentCode: string
  module: string
  agentName: string
  description: string
  version: string
  publishedAt: string | null
  content: string
  draft: PromptDraft | null
}

/** 草稿 */
export interface PromptDraft {
  content: string
  baseVersion: string
  revision: number
  updatedBy: string
  updatedAt: string
}

/** 版本历史 */
export interface PromptVersion {
  id: number
  agentCode: string
  version: string
  content: string
  smokeStatus: 'NOT_RUN' | 'RUNNING' | 'PASS' | 'WARN' | 'FAIL'
  smokeAt: string | null
  smokeRunId: string | null
  publishedAt: string | null
  createdAt: string
}

/** 改动日志 */
export interface PromptChangeLog {
  id: number
  agentCode: string
  operation: 'SAVE' | 'PUBLISH' | 'ROLLBACK'
  fromVersion: string | null
  toVersion: string | null
  createdVersion: string | null
  reason: string | null
  oldValue: string | null
  newValue: string | null
  operatorName: string
  changedAt: string
}

export interface SaveResult {
  success: boolean
  warnings: string[]
  revision: number
}

export interface PublishResult {
  success: boolean
  version: string
  versionId: number
}

export function listPrompts(module?: string): Promise<PromptListItem[]> {
  const q = module ? `?module=${encodeURIComponent(module)}` : ''
  return apiFetch<PromptListItem[]>(`/api/admin/prompt/list${q}`)
}

export function getCurrent(agentCode: string): Promise<PromptCurrent> {
  return apiFetch<PromptCurrent>(`/api/admin/prompt/${agentCode}/current`)
}

export function getVersions(agentCode: string): Promise<PromptVersion[]> {
  return apiFetch<PromptVersion[]>(`/api/admin/prompt/${agentCode}/versions`)
}

export function getChangeLogs(agentCode: string): Promise<PromptChangeLog[]> {
  return apiFetch<PromptChangeLog[]>(`/api/admin/prompt/${agentCode}/change-logs`)
}

export function getDiff(agentCode: string, fromVersion: string, toVersion: string): Promise<{ from: { version: string; content: string }; to: { version: string; content: string } }> {
  return apiFetch(`/api/admin/prompt/diff?agentCode=${agentCode}&fromVersion=${fromVersion}&toVersion=${toVersion}`)
}

export function getReferences(agentCode: string): Promise<TemplateRef[]> {
  return apiFetch<TemplateRef[]>(`/api/admin/prompt/${agentCode}/references`)
}

export interface CreateResult {
  agentCode: string
  promptId: number
  versionId: number
}

/** 新建智能体：中文名自动生成 agentCode（拼音+去重） */
export function createPrompt(module: string, agentName: string, content: string): Promise<CreateResult> {
  return apiFetch<CreateResult>('/api/admin/prompt/create', {
    method: 'POST',
    body: { module, agentName, content },
  })
}

/** 删除智能体 */
export function deletePrompt(agentCode: string): Promise<void> {
  return apiFetch<void>(`/api/admin/prompt/${agentCode}`, { method: 'DELETE' })
}

export function savePrompt(agentCode: string, content: string, revision?: number | null): Promise<SaveResult> {
  return apiFetch<SaveResult>('/api/admin/prompt/save', {
    method: 'POST',
    body: { agentCode, content, revision: revision ?? null },
  })
}

export function publishPrompt(agentCode: string, baseVersion: string, revision: number): Promise<PublishResult> {
  return apiFetch<PublishResult>(`/api/admin/prompt/${agentCode}/publish`, {
    method: 'POST',
    body: { baseVersion, revision },
  })
}

export function rollbackPrompt(agentCode: string, targetVersion: string, reason?: string): Promise<PublishResult> {
  return apiFetch<PublishResult>(`/api/admin/prompt/${agentCode}/rollback`, {
    method: 'POST',
    body: { targetVersion, reason: reason || 'MANUAL' },
  })
}

export interface ContextKey {
  key: string
  desc: string
}

export function getContextKeys(): Promise<ContextKey[]> {
  return apiFetch<ContextKey[]>('/api/admin/prompt/contract/context-keys')
}

export function getGlobalConstraints(): Promise<{ content: string; source: string }> {
  return apiFetch('/api/admin/prompt/config/prompt-global')
}

export function updateGlobalConstraints(content: string): Promise<{ content: string; source: string }> {
  return apiFetch('/api/admin/prompt/config/prompt-global', {
    method: 'POST',
    body: { content },
  })
}

export interface SmokeResult {
  agentCode: string
  version: string
  smokeStatus: 'NOT_RUN' | 'RUNNING' | 'PASS' | 'WARN' | 'FAIL'
  smokeAt: string | null
  smokeRunId: string | null
}

export function getSmokeResult(agentCode: string, version: string): Promise<SmokeResult> {
  return apiFetch<SmokeResult>(`/api/admin/prompt/${agentCode}/smoke-result?version=${version}`)
}

export function resmokePrompt(agentCode: string, version: string): Promise<{ runId: string }> {
  return apiFetch<{ runId: string }>(`/api/admin/prompt/${agentCode}/resmoke?version=${version}`, {
    method: 'POST',
  })
}

export function rollbackToVerified(agentCode: string): Promise<PublishResult> {
  return apiFetch<PublishResult>(`/api/admin/prompt/${agentCode}/rollback-to-verified`, {
    method: 'POST',
  })
}

/** 提示词对比结果（旧发布版 vs 草稿，两栏） */
export interface PromptCompareResult {
  agentCode: string
  templateCode: string | null
  costMs: number
  error?: string
  original: { prompt: string; output: string; costMs?: number; error?: string }
  modified: { prompt: string; output: string; costMs?: number; error?: string }
}

/** 提示词对比生成：旧发布版 vs 草稿分别调大模型 */
export function comparePrompt(agentCode: string, content: string, templateCode?: string): Promise<PromptCompareResult> {
  return apiFetch<PromptCompareResult>('/api/admin/prompt/compare', {
    method: 'POST',
    body: { agentCode, content, templateCode: templateCode || null },
  })
}
