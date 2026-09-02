import { apiFetch } from '@/api/http'

/**
 * 专家知识底座 · 知识库管理 API（配套 ExpertAdminController /api/admin/expert/**）
 */

/** 映射到该角色的智能体（中文名 + 代码名，V124 分配） */
export interface AgentRef {
  agentCode: string
  agentName: string | null
}

export interface ExpertPackageItem {
  role: string
  roleName: string
  version: string
  /** db=管理端已编辑；builtin=内置模板 */
  source: 'db' | 'builtin'
  updatedAt: string | null
  principleCount: number
  caseCount: number
  missingCount: number
  /** 是否已填写（无"请填写"占位符且非空） */
  filled: boolean
  /** 映射的智能体清单（V124 角色分配） */
  agents: AgentRef[]
}

export interface PrincipleMissing {
  index: number
  missing: string[]
}

export interface ExpertPackageReport {
  principleCount: number
  caseCount: number
  missing: PrincipleMissing[]
}

export interface ExpertPackageDetail {
  role: string
  roleName: string
  version: string
  source: 'db' | 'builtin'
  updatedAt: string | null
  content: string
  builtin: string | null
  report: ExpertPackageReport
}

export interface ValidateResult {
  principleCount: number
  caseCount: number
  missing: PrincipleMissing[]
  warnings: string[]
}

export interface SaveResult {
  version: string
  warnings: string[]
}

export function listExpertPackages(): Promise<ExpertPackageItem[]> {
  return apiFetch<ExpertPackageItem[]>('/api/admin/expert/list')
}

export function getExpertPackage(role: string): Promise<ExpertPackageDetail> {
  return apiFetch<ExpertPackageDetail>(`/api/admin/expert/${encodeURIComponent(role)}`)
}

export function saveExpertPackage(role: string, content: string): Promise<SaveResult> {
  return apiFetch<SaveResult>(`/api/admin/expert/${encodeURIComponent(role)}`, {
    method: 'POST',
    body: { content },
  })
}

export function resetExpertPackage(role: string): Promise<{ version: string }> {
  return apiFetch(`/api/admin/expert/${encodeURIComponent(role)}/reset`, { method: 'POST' })
}

export function validateExpertPackage(role: string, content: string): Promise<ValidateResult> {
  return apiFetch<ValidateResult>('/api/admin/expert/validate', {
    method: 'POST',
    body: { role, content },
  })
}

/** 专家包注入开关（A/B 对比：关闭则只走 DB 提示词、不注入专家包前缀） */
export function getInjectEnabled(): Promise<{ enabled: boolean }> {
  return apiFetch<{ enabled: boolean }>('/api/admin/expert/config/inject-enabled')
}

export function setInjectEnabled(enabled: boolean): Promise<{ enabled: boolean }> {
  return apiFetch<{ enabled: boolean }>('/api/admin/expert/config/inject-enabled', {
    method: 'POST',
    body: { enabled },
  })
}
