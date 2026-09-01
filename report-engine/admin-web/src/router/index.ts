import type { RouteRecordRaw } from 'vue-router'
import { createRouter, createWebHistory } from 'vue-router'
import { getToken } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { useReportPendingStore } from '@/stores/reportPending'

/**
 * 路由表 = 导航唯一数据源（设计 v1.3 §三.3 红线 2）。
 *
 * sidebar / 面包屑 / 页标题一律从 meta 派生，禁止第二份菜单配置。
 * meta.group: 左侧分组；meta.title: 显示名；meta.nav: 是否进导航。
 * 新视图 = 路由表一项 + 一个目录（红线 1），禁 if-else。
 */

export const GROUPS: Record<string, { label: string; icon?: string }> = {
  prod: { label: '生产对象', icon: 'Box' },
  ops: { label: '运营配置', icon: 'Setting' },
  observe: { label: '观测', icon: 'DataLine' },
  tools: { label: '工具', icon: 'Tools' },
  system: { label: '系统管理', icon: 'Lock' },
}

export const routes: RouteRecordRaw[] = [
  {
    path: '/',
    redirect: '/template',
  },
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { title: '登录' },
  },
  {
    path: '/template',
    name: 'template',
    component: () => import('@/views/TemplateListView.vue'),
    meta: { title: '模板管理', group: 'prod', nav: true },
  },
  {
    path: '/template/:templateCode/edit',
    name: 'template-edit',
    component: () => import('@/views/TemplateEditorView.vue'),
    meta: { title: '模板编辑', group: 'prod', nav: false },
  },
  {
    path: '/editor-v2/:templateCode',
    name: 'editor-v2',
    component: () => import('@/views/editor/TemplateEditorView.vue'),
    meta: { title: '模板编辑器(V2)', group: 'prod', nav: false },
  },
  {
    path: '/prompt',
    name: 'prompt',
    component: () => import('@/views/PromptListView.vue'),
    meta: { title: '提示词管理', group: 'prod', nav: true },
  },
  {
    path: '/expert',
    name: 'expert',
    component: () => import('@/views/ExpertPackageView.vue'),
    meta: { title: '知识库管理', group: 'prod', nav: true },
  },
  {
    path: '/builder',
    name: 'builder',
    component: () => import('@/views/builder/BuilderListView.vue'),
    meta: { title: '模板编排', group: 'prod', nav: true },
  },
  {
    path: '/builder/:templateCode',
    name: 'builder-editor',
    component: () => import('@/views/builder/BuilderEditorView.vue'),
    meta: { title: '模板编排编辑', group: 'prod', nav: false },
  },
  {
    path: '/prompt/:agentCode/edit',
    name: 'prompt-edit',
    component: () => import('@/views/PromptManageView.vue'),
    meta: { title: '提示词编辑', group: 'prod', nav: false },
  },
  {
    path: '/route',
    name: 'route',
    component: () => import('@/views/RouteConfigView.vue'),
    meta: { title: '切流配置', group: 'ops', nav: true },
  },
  {
    path: '/config',
    name: 'config',
    component: () => import('@/views/ConfigView.vue'),
    meta: { title: '运营配置', group: 'ops', nav: true },
  },
  {
    path: '/dashboard',
    name: 'dashboard',
    component: () => import('@/views/DashboardView.vue'),
    meta: { title: '运营看板', group: 'observe', nav: true },
  },
  {
    path: '/logs',
    name: 'logs',
    component: () => import('@/views/LogsView.vue'),
    meta: { title: '操作日志', group: 'observe', nav: true },
  },
  {
    path: '/reports',
    name: 'reports',
    component: () => import('@/views/ReportRecordsView.vue'),
    meta: { title: '报告中心', group: 'observe', nav: true, badge: 'reportPending' },
  },
  {
    path: '/playground',
    name: 'playground',
    component: () => import('@/views/PlaygroundView.vue'),
    meta: { title: '试渲染', group: 'tools', nav: true },
  },
  {
    path: '/users',
    name: 'users',
    component: () => import('@/views/UsersView.vue'),
    meta: { title: '用户管理', group: 'system', nav: true },
  },
  {
    path: '/permission',
    name: 'permission',
    component: () => import('@/views/PermissionView.vue'),
    meta: { title: '权限配置', group: 'system', nav: true },
  },
]

/** 导航项 = 有 nav:true 的路由 */
export function navRoutes(): RouteRecordRaw[] {
  return routes.filter((r) => r.meta?.nav)
}

const router = createRouter({
  history: createWebHistory('/admin/'),
  routes,
})

// 全局守卫：除 /login 外均需登录；登录后加载角色权限（按钮级权限用）
router.beforeEach(async (to) => {
  if (to.name !== 'login' && !getToken()) {
    return { name: 'login' }
  }
  if (to.name !== 'login' && getToken()) {
    const auth = useAuthStore()
    if (!auth.role) {
      await auth.loadPermissions()
    }
    // 登录后首次进入非 login 页时启动待处理角标轮询
    useReportPendingStore().startPolling()
  }
  return true
})

export default router
