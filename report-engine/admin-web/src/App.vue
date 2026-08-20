<script setup lang="ts">
import { computed, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import { navRoutes, GROUPS } from '@/router'
import { useAuthStore } from '@/stores/auth'
import { useReportPendingStore } from '@/stores/reportPending'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const reportPending = useReportPendingStore()

onMounted(() => {
  // 仅登录后才轮询待处理角标，否则会在 login 页发无 Token 请求
  if (auth.isAuthed) reportPending.startPolling()
})
onUnmounted(() => reportPending.stopPolling())

const groups = computed(() => {
  const g = new Map<string, RouteRecordRaw[]>()
  for (const r of navRoutes()) {
    const grp = (r.meta as any)?.group || 'prod'
    // 系统管理组仅超管可见
    if (grp === 'system' && !auth.can('super_admin')) continue
    if (!g.has(grp)) g.set(grp, [])
    g.get(grp)!.push(r)
  }
  return [...g.entries()]
})

const roleLabel = computed(() => ({ super_admin: '超管', admin: '管理员', viewer: '查看者' }[auth.role] || auth.role || '未加载'))

function logout() {
  auth.logout()
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<template>
  <div class="app-shell" v-if="route.name !== 'login'">
    <el-aside width="220px" class="app-aside">
      <div class="app-logo">
        <span class="logo-text">点点升学</span>
        <span class="logo-sub">管理端</span>
      </div>
      <el-menu :default-active="String(route.path)" router class="app-menu">
        <template v-for="[grp, items] in groups" :key="grp">
          <div class="menu-group-label">{{ GROUPS[grp]?.label || grp }}</div>
          <el-menu-item v-for="r in items" :key="r.path" :index="r.path">
            <el-icon>
              <component :is="GROUPS[grp]?.icon || 'Document'" />
            </el-icon>
            <span>{{ (r.meta as any)?.title }}</span>
            <span
              v-if="(r.meta as any)?.badge === 'reportPending' && reportPending.hasPending"
              class="menu-dot"
            ></span>
          </el-menu-item>
        </template>
      </el-menu>
    </el-aside>

    <el-container class="app-main">
      <el-header class="app-header">
        <el-breadcrumb separator="/">
          <el-breadcrumb-item>{{ GROUPS[(route.meta as any)?.group]?.label || '' }}</el-breadcrumb-item>
          <el-breadcrumb-item>{{ (route.meta as any)?.title || '' }}</el-breadcrumb-item>
        </el-breadcrumb>
        <div class="header-right">
          <el-tag size="small" :type="auth.role === 'super_admin' ? 'danger' : auth.role === 'admin' ? 'primary' : 'info'" effect="plain" style="margin-right:8px;">
            {{ roleLabel }}
          </el-tag>
          <el-dropdown @command="logout">
            <span class="user-chip">
              <el-icon><User /></el-icon>
              {{ auth.displayName }}
              <el-icon><ArrowDown /></el-icon>
            </span>
          </el-dropdown>
        </div>
      </el-header>
      <el-main class="app-content">
        <router-view />
      </el-main>
    </el-container>
  </div>
  <router-view v-else />
</template>

<style scoped>
.app-shell {
  display: flex;
  height: 100vh;
  overflow: hidden;
}
.app-aside {
  background: #fff;
  border-right: 1px solid #e5e7eb;
  display: flex;
  flex-direction: column;
}
.app-logo {
  padding: 16px 20px;
  border-bottom: 1px solid #f1f5f9;
}
.logo-text {
  font-size: 18px;
  font-weight: 700;
  color: #1a1a2e;
}
.logo-sub {
  margin-left: 8px;
  font-size: 12px;
  color: #94a3b8;
}
.app-menu {
  border-right: none;
  flex: 1;
  overflow: auto;
}
.menu-group-label {
  font-size: 12px;
  color: #94a3b8;
  padding: 12px 20px 4px;
}
.menu-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  background: #f56c6c;
  border-radius: 50%;
  margin-left: 6px;
  vertical-align: super;
}
.app-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #e5e7eb;
  background: #fff;
}
.user-chip {
  display: flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  color: #334155;
  font-size: 14px;
}
.app-content {
  background: #f8fafc;
  padding: 0;
  overflow: auto;
}
</style>
