import { apiFetch, apiFetchBlob, apiUpload } from '@/api/http'

/**
 * 本地文件知识库 · 管理端 API（配套 ExpertAdminController /api/admin/expert/**）。
 *
 * V2 起知识以 {report.expert.base-dir}/AG-01~AG-05/*.md 本地文件维护，本模块提供：
 * 状态查看 / 热加载 / 上传(.md) / 在线编辑(.md) / 导出 / 指引注入开关。
 */

/** 单个角色的知识库状态 */
export interface ExpertRoleStatus {
  role: string
  roleName: string
  /** file=文件系统知识库；builtin=classpath 内置模板兜底；none=均缺失 */
  source: 'file' | 'builtin' | 'none'
  fileCount: number
  /** 角色目录下的知识文件名 */
  files: string[]
  chars: number
  /** 知识内容有效（非空且无"请填写"占位）→ 该角色 agent 会注入知识库指引 */
  injectable: boolean
}

/**
 * 知识库整体状态：角色键（AG-01~05）→ ExpertRoleStatus，外加 baseDir / injectEnabled。
 * 后端返回 Map：{ "AG-01": {...}, ..., "baseDir": "...", "injectEnabled": true }
 */
export interface ExpertStatus {
  baseDir: string
  injectEnabled: boolean
  [role: string]: ExpertRoleStatus | string | boolean
}

export interface ExpertSaveResult {
  saved: string
  status: ExpertStatus
}

export function getExpertStatus(): Promise<ExpertStatus> {
  return apiFetch<ExpertStatus>('/api/admin/expert/status')
}

/** 热加载：重读全部角色知识文件（无需重启），返回最新状态 */
export function reloadKnowledgeBase(): Promise<ExpertStatus> {
  return apiFetch<ExpertStatus>('/api/admin/expert/reload', { method: 'POST' })
}

/** 上传 .md 知识文件到指定角色目录并热加载（multipart：role + file） */
export function uploadKnowledgeFile(role: string, file: File): Promise<ExpertSaveResult> {
  const fd = new FormData()
  fd.append('role', role)
  fd.append('file', file)
  return apiUpload<ExpertSaveResult>('/api/admin/expert/upload', fd)
}

/** 在线编辑/新建 .md 知识文件（覆盖写入）并热加载 */
export function saveKnowledgeFile(role: string, fileName: string, content: string): Promise<ExpertSaveResult> {
  return apiFetch<ExpertSaveResult>('/api/admin/expert/file', {
    method: 'POST',
    body: { role, fileName, content },
  })
}

/** 读取指定角色的 .md 文件内容（在线编辑预填） */
export function getKnowledgeFile(role: string, fileName: string): Promise<{ content: string }> {
  return apiFetch<{ content: string }>(
    `/api/admin/expert/file?role=${encodeURIComponent(role)}&fileName=${encodeURIComponent(fileName)}`,
  )
}

/** 导出角色知识（合并版 .md，Blob 供前端下载） */
export function exportKnowledgeFile(role: string): Promise<Blob> {
  return apiFetchBlob(`/api/admin/expert/export/${encodeURIComponent(role)}`)
}

export function getInjectEnabled(): Promise<{ enabled: boolean }> {
  return apiFetch<{ enabled: boolean }>('/api/admin/expert/config/inject-enabled')
}

export function setInjectEnabled(enabled: boolean): Promise<{ enabled: boolean }> {
  return apiFetch<{ enabled: boolean }>('/api/admin/expert/config/inject-enabled', {
    method: 'POST',
    body: { enabled },
  })
}
