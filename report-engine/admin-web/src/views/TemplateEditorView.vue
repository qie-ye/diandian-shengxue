<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getToken, getUsername, apiFetch } from '@/api/http'
import { useListCacheStore } from '@/stores/listCache'

const listCache = useListCacheStore()

/**
 * 模板编辑器页 — iframe 嵌入旧 static/editor/（保留成熟编辑器，去除冗余页面的过渡方案）。
 * URL query 带 templateId → 旧编辑器自动 openTemplate（不再默认欢迎骨架）。
 */

const route = useRoute()
const router = useRouter()
const iframeSrc = ref('')
const ready = ref(false)
const templateName = ref('')

onMounted(async () => {
  // 进入编辑器可能修改模板 → 失效模板列表缓存，返回时重拉保证状态新鲜
  listCache.invalidateTemplate()
  const token = getToken()
  const username = getUsername()
  const code = route.params.templateCode as string

  // 由 templateCode 查 id（旧编辑器 openTemplate 用 id）
  let templateId = ''
  try {
    const list = await apiFetch<any>('/api/admin/template/list?size=100')
    const t = (list?.content || []).find((x: any) => x.templateCode === code)
    if (t) {
      templateId = String(t.id)
      templateName.value = t.templateName || code
    }
  } catch {
    // 静默
  }

  const params = new URLSearchParams()
  if (token) params.set('token', token)
  if (username) params.set('user', username)
  if (templateId) params.set('templateId', templateId)

  iframeSrc.value = `/editor/index.html${params.toString() ? '?' + params.toString() : ''}`
  ready.value = true

  window.addEventListener('message', (e) => {
    if (e.data?.type === 'ADMIN_LOGOUT') {
      localStorage.removeItem('admin_token')
      localStorage.removeItem('admin_username')
      window.location.href = '/admin/login'
    }
  })
})

function back() {
  router.push('/template')
}
</script>

<template>
  <div class="editor-page">
    <div class="editor-header">
      <el-button size="small" text @click="back">
        <el-icon><ArrowLeft /></el-icon> 返回模板管理
      </el-button>
      <span class="eh-title">{{ templateName || '模板编辑器' }}</span>
    </div>
    <div v-if="!ready" class="loading">编辑器加载中...</div>
    <iframe v-else :src="iframeSrc" class="editor-iframe" frameborder="0" />
  </div>
</template>

<style scoped>
.editor-page {
  height: 100%;
  display: flex;
  flex-direction: column;
  background: #fff;
}
.editor-header {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 16px;
  border-bottom: 1px solid #e5e7eb;
  background: #fff;
}
.eh-title {
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
}
.editor-iframe {
  flex: 1;
  width: 100%;
  border: none;
}
.loading {
  display: flex;
  height: 100%;
  align-items: center;
  justify-content: center;
  color: #94a3b8;
}
</style>
