<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getToken, getUsername, apiFetch } from '@/api/http'
import { useListCacheStore } from '@/stores/listCache'
import AgentConfigEditor from '@/components/AgentConfigEditor.vue'

const listCache = useListCacheStore()

/**
 * 模板编辑器页 — iframe 嵌入旧 static/editor/（保留成熟编辑器，去除冗余页面的过渡方案）。
 * URL query 带 templateId → 旧编辑器自动 openTemplate（不再默认欢迎骨架）。
 *
 * Agent 编排：旧编辑器（static/editor）没有编排面板，保存 payload 也不含 agent_config，
 * 因此在这里以 Vue 壳右侧抽屉方式加载/编辑模板的 agent_config（含新建智能体），
 * 走专用接口只更新 agent_config，避免与 iframe 画布内容互相覆盖。
 */

const route = useRoute()
const router = useRouter()
const iframeSrc = ref('')
const ready = ref(false)
const templateName = ref('')
const templateId = ref<number | null>(null)

// ============ Agent 编排侧边栏 ============
const agentDrawer = ref(false)
const agentConfig = ref('')
const savingAgent = ref(false)

// ============ 编排预览 ============
const previewDialog = ref(false)
const previewHtml = ref('')
const previewing = ref(false)

function openAgentDrawer() {
  if (templateId.value == null) {
    ElMessage.warning('模板尚未加载，请稍候再试')
    return
  }
  agentDrawer.value = true
}

async function previewAgentConfig() {
  if (templateId.value == null) return
  previewing.value = true
  try {
    const html = await apiFetch<string>('/api/admin/template/preview', {
      method: 'POST',
      body: { templateId: templateId.value, agentConfig: agentConfig.value },
    })
    previewHtml.value = html || ''
    previewDialog.value = true
  } catch (e: any) {
    ElMessage.error(e?.message || '预览失败')
  } finally {
    previewing.value = false
  }
}

async function saveAgentConfig() {
  if (templateId.value == null) return
  savingAgent.value = true
  try {
    await apiFetch(`/api/admin/template/${templateId.value}/agent-config`, {
      method: 'POST',
      body: { agentConfig: agentConfig.value },
    })
    ElMessage.success('Agent 编排已保存')
    listCache.invalidateTemplate()
    agentDrawer.value = false
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    savingAgent.value = false
  }
}

onMounted(async () => {
  // 进入编辑器可能修改模板 → 失效模板列表缓存，返回时重拉保证状态新鲜
  listCache.invalidateTemplate()
  const token = getToken()
  const username = getUsername()
  const code = route.params.templateCode as string

  // 由 templateCode 查 id + 加载 agent_config（旧编辑器 openTemplate 用 id）
  try {
    const list = await apiFetch<any>('/api/admin/template/list?size=100')
    const t = (list?.content || []).find((x: any) => x.templateCode === code)
    if (t) {
      templateId.value = t.id
      templateName.value = t.templateName || code
    }
  } catch {
    // 静默
  }

  if (templateId.value != null) {
    try {
      const detail = await apiFetch<any>(`/api/admin/template/${templateId.value}`)
      agentConfig.value = detail?.agentConfig || ''
    } catch {
      // 静默
    }
  }

  const params = new URLSearchParams()
  if (token) params.set('token', token)
  if (username) params.set('user', username)
  if (templateId.value != null) params.set('templateId', String(templateId.value))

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
      <div class="eh-spacer" />
      <el-button size="small" type="primary" plain @click="openAgentDrawer">
        <el-icon><SetUp /></el-icon> Agent 编排
      </el-button>
    </div>
    <div v-if="!ready" class="loading">编辑器加载中...</div>
    <iframe v-else :src="iframeSrc" class="editor-iframe" frameborder="0" />

    <el-drawer v-model="agentDrawer" title="Agent 编排配置" size="420px" :append-to-body="true">
      <p class="ad-hint">
        勾选本模板使用的智能体（含新建智能体），配置输出键与降级策略。保存仅更新 agent_config，不影响画布内容。
      </p>
      <AgentConfigEditor v-model="agentConfig" :template-code="String(templateId ?? '')" />
      <template #footer>
        <el-button @click="agentDrawer = false">取消</el-button>
        <el-button :loading="previewing" @click="previewAgentConfig">
          <el-icon><View /></el-icon> 预览编排
        </el-button>
        <el-button type="primary" :loading="savingAgent" @click="saveAgentConfig">保存编排</el-button>
      </template>
    </el-drawer>

    <el-dialog v-model="previewDialog" title="编排预览" width="80%" top="4vh">
      <p class="ad-hint" style="margin-bottom: 8px;">
        预览按当前编排的 outputKey 注入占位内容，展示每个智能体内容在模板中的位置。未保存的编排改动需先「保存编排」后重新预览。
      </p>
      <iframe
        v-if="previewHtml"
        :srcdoc="previewHtml"
        style="width: 100%; height: 72vh; border: 1px solid #e5e7eb; border-radius: 6px; background: #fff;"
      />
      <el-empty v-else description="无预览内容" />
    </el-dialog>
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
.eh-spacer {
  flex: 1;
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
