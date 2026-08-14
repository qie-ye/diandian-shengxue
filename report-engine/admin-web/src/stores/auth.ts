import { defineStore } from 'pinia'
import { apiFetch, getDisplayName, setAuth, clearAuth } from '@/api/http'

/** 登录接口响应 */
export interface LoginResult {
  token: string
  expiresIn: number
  username: string
  displayName?: string
}

const ROLE_LEVEL: Record<string, number> = { viewer: 1, admin: 2, super_admin: 3 }

export const useAuthStore = defineStore('auth', {
  state: () => ({
    username: localStorage.getItem('admin_username') || '',
    displayName: getDisplayName(),
    token: localStorage.getItem('admin_token') || '',
    role: '',
    roleLevel: 0,
  }),
  getters: {
    isAuthed: (s) => !!s.token,
  },
  actions: {
    async login(username: string, password: string) {
      const res = await apiFetch<LoginResult>('/api/admin/auth/login', {
        method: 'POST',
        body: { username, password },
      })
      setAuth(res.token, res.username, res.displayName)
      this.token = res.token
      this.username = res.username
      this.displayName = res.displayName || res.username
      await this.loadPermissions()
    },
    async loadPermissions() {
      try {
        const res = await apiFetch<{ username: string; role: string; roleLevel: number }>(
          '/api/admin/system/my-permissions',
        )
        this.role = res.role
        this.roleLevel = res.roleLevel
      } catch {
        this.role = 'viewer'
        this.roleLevel = 1
      }
    },
    logout() {
      clearAuth()
      this.token = ''
      this.username = ''
      this.displayName = ''
      this.role = ''
      this.roleLevel = 0
    },
    /** 判断当前用户是否具备某角色等级（按钮级权限） */
    can(requiredRole: 'super_admin' | 'admin' | 'viewer'): boolean {
      return this.roleLevel >= (ROLE_LEVEL[requiredRole] || 2)
    },
  },
})
