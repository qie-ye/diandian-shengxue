<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import GrapesjsEditor from '@/components/GrapesjsEditor.vue'
import AgentConfigEditor from '@/components/AgentConfigEditor.vue'
import { apiFetch } from '@/api/http'
import { useListCacheStore } from '@/stores/listCache'

const listCache = useListCacheStore()

/**
 * 模板编辑器页 — Vue 包裹 GrapesJS（阶段 C）。
 * 原生画布编辑 + agent_config 编排面板，与现管理端风格统一。
 */

const route = useRoute()
const router = useRouter()
const templateCode = route.params.templateCode as string
const templateName = ref('模板编辑器')
const agentConfig = ref('{"orchestrator":"generic_parallel","agents":[]}')
const dirty = ref(false)
const editorRef = ref<InstanceType<typeof GrapesjsEditor> | null>(null)
const agentConfigDialog = ref(false)
const saving = ref(false)

onMounted(async () => {
  listCache.invalidateTemplate()
  // 加载模板信息（agent_config）
  try {
    const list = await apiFetch<any>('/api/admin/template/list?size=100')
    const t = (list?.content || []).find((x: any) => x.templateCode === templateCode)
    if (t) {
      templateName.value = t.templateName || templateCode
      const detail = await apiFetch<any>(`/api/admin/template/${t.id}`)
      agentConfig.value = detail?.agentConfig || '{"orchestrator":"generic_parallel","agents":[]}'
    }
  } catch {
    // 静默
  }
})

function onDirty() {
  dirty.value = true
}

async function handleSave() {
  saving.value = true
  try {
    await editorRef.value?.save(agentConfig.value)
    dirty.value = false
    ElMessage.success('已保存')
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function handlePreview() {
  await editorRef.value?.preview()
}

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
      <span class="eh-title">{{ templateName }}</span>
      <el-tag v-if="dirty" size="small" type="warning" effect="plain">未保存</el-tag>
      <div class="eh-actions">
        <el-button size="small" @click="handlePreview">
          <el-icon><View /></el-icon> 预览
        </el-button>
        <el-button size="small" @click="agentConfigDialog = true">
          <el-icon><SetUp /></el-icon> Agent 编排
        </el-button>
        <el-button type="primary" size="small" :loading="saving" @click="handleSave">
          <el-icon><DocumentChecked /></el-icon> 保存
        </el-button>
      </div>
    </div>

    <div class="editor-body">
      <GrapesjsEditor ref="editorRef" :template-code="templateCode" @saved="dirty = false" @dirty="onDirty" />
    </div>

    <!-- Agent 编排面板 -->
    <el-dialog v-model="agentConfigDialog" title="Agent 编排配置" width="720px" top="5vh">
      <AgentConfigEditor v-model="agentConfig" :template-code="templateCode" />
      <template #footer>
        <el-button @click="agentConfigDialog = false">关闭</el-button>
        <el-button type="primary" @click="agentConfigDialog = false">完成</el-button>
      </template>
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
  z-index: 10;
}
.eh-title {
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
}
.eh-actions {
  display: flex;
  gap: 8px;
  margin-left: auto;
}
.editor-body {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
</style>
