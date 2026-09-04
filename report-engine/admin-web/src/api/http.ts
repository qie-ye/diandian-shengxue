/**
 * 统一 API 层（设计 v1.3 红线：fetch + JWT 注入一处）。
 *
 * - 所有请求自动带 Authorization: Bearer <token>
 * - 401 → 清 token 跳登录
 * - 业务错误（code != 0）→ 抛 ApiError（含 code/message/data）
 * - HTTP 409 → 抛 ConflictError（提示词版本冲突，携带 detail）
 */

const TOKEN_KEY = 'admin_token'
const USERNAME_KEY = 'admin_username'
const DISPLAY_NAME_KEY = 'admin_displayName'

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}
export function getUsername(): string | null {
  return localStorage.getItem(USERNAME_KEY)
}
export function getDisplayName(): string {
  return localStorage.getItem(DISPLAY_NAME_KEY) || getUsername() || 'Admin'
}
export function setAuth(token: string, username: string, displayName?: string) {
  localStorage.setItem(TOKEN_KEY, token)
  localStorage.setItem(USERNAME_KEY, username)
  if (displayName) localStorage.setItem(DISPLAY_NAME_KEY, displayName)
}
export function clearAuth() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USERNAME_KEY)
  localStorage.removeItem(DISPLAY_NAME_KEY)
}

export class ApiError extends Error {
  code: number
  data?: unknown
  constructor(code: number, message: string, data?: unknown) {
    super(message)
    this.code = code
    this.data = data
  }
}

/** 统一分页响应结构（任务卡片 V1.0 §3.2） */
export interface PageResult<T> {
  content: T[]
  total: number
}

/** 409 冲突错误（提示词版本/草稿冲突，携带 detail） */
export class ConflictError extends Error {
  detail: Record<string, unknown>
  constructor(message: string, detail: Record<string, unknown>) {
    super(message)
    this.detail = detail
  }
}

interface RequestOptions {
  method?: string
  body?: unknown
  headers?: Record<string, string>
  /** 请求超时毫秒数（默认 60s，防后端 hang 时前端永远转圈） */
  timeoutMs?: number
}

export async function apiFetch<T>(path: string, opts: RequestOptions = {}): Promise<T> {
  const token = getToken()
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(opts.headers || {}),
  }
  if (token) headers['Authorization'] = `Bearer ${token}`

  let resp: Response
  try {
    resp = await fetch(path, {
      method: opts.method || 'GET',
      headers,
      body: opts.body !== undefined ? JSON.stringify(opts.body) : undefined,
      signal: AbortSignal.timeout(opts.timeoutMs ?? 60_000),
    })
  } catch (e: any) {
    if (e?.name === 'TimeoutError' || e?.name === 'AbortError') {
      throw new ApiError(-1, '请求超时，请稍后重试')
    }
    throw new ApiError(-1, '网络错误，请检查连接')
  }

  if (resp.status === 401) {
    clearAuth()
    window.location.href = '/admin/login'
    throw new ApiError(401, '登录已过期，请重新登录')
  }

  if (resp.status === 409) {
    const body = await resp.json().catch(() => ({}))
    throw new ConflictError(body?.message || '版本冲突', body?.data || {})
  }

  if (resp.status >= 400) {
    const body = await resp.json().catch(() => ({}))
    throw new ApiError(body?.code || resp.status, body?.message || `请求失败(${resp.status})`, body?.data)
  }

  const json = await resp.json().catch(() => null)
  if (!json) return json as T
  if (json.code !== 0) {
    throw new ApiError(json.code, json.message || '业务错误', json.data)
  }
  return json.data as T
}

/**
 * 返回原始 Blob 的请求（PDF 预览等非 JSON 响应）。
 * 鉴权/401/错误处理与 apiFetch 一致；成功返回 resp.blob()。
 */
export async function apiFetchBlob(path: string, opts: RequestOptions = {}): Promise<Blob> {
  const token = getToken()
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(opts.headers || {}),
  }
  if (token) headers['Authorization'] = `Bearer ${token}`

  let resp: Response
  try {
    resp = await fetch(path, {
      method: opts.method || 'GET',
      headers,
      body: opts.body !== undefined ? JSON.stringify(opts.body) : undefined,
      signal: AbortSignal.timeout(opts.timeoutMs ?? 60_000),
    })
  } catch (e: any) {
    if (e?.name === 'TimeoutError' || e?.name === 'AbortError') {
      throw new ApiError(-1, '请求超时，请稍后重试')
    }
    throw new ApiError(-1, '网络错误，请检查连接')
  }

  if (resp.status === 401) {
    clearAuth()
    window.location.href = '/admin/login'
    throw new ApiError(401, '登录已过期，请重新登录')
  }

  if (resp.status >= 400) {
    const body = await resp.json().catch(() => ({}))
    throw new ApiError(body?.code || resp.status, body?.message || `请求失败(${resp.status})`, body?.data)
  }

  return await resp.blob()
}

/**
 * 上传请求（multipart/form-data，如知识文件上传）。
 * 鉴权/401/错误处理与 apiFetch 一致；不手动设置 Content-Type（由浏览器带 boundary）。
 */
export async function apiUpload<T>(path: string, formData: FormData): Promise<T> {
  const token = getToken()
  const headers: Record<string, string> = {}
  if (token) headers['Authorization'] = `Bearer ${token}`

  let resp: Response
  try {
    resp = await fetch(path, {
      method: 'POST',
      headers,
      body: formData,
      signal: AbortSignal.timeout(60_000),
    })
  } catch (e: any) {
    if (e?.name === 'TimeoutError' || e?.name === 'AbortError') {
      throw new ApiError(-1, '请求超时，请稍后重试')
    }
    throw new ApiError(-1, '网络错误，请检查连接')
  }

  if (resp.status === 401) {
    clearAuth()
    window.location.href = '/admin/login'
    throw new ApiError(401, '登录已过期，请重新登录')
  }

  if (resp.status >= 400) {
    const body = await resp.json().catch(() => ({}))
    throw new ApiError(body?.code || resp.status, body?.message || `请求失败(${resp.status})`, body?.data)
  }

  const json = await resp.json().catch(() => null)
  if (!json) return json as T
  if (json.code !== 0) {
    throw new ApiError(json.code, json.message || '业务错误', json.data)
  }
  return json.data as T
}
