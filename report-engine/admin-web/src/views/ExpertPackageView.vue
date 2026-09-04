<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getExpertStatus,
  reloadKnowledgeBase,
  setInjectEnabled,
  uploadKnowledgeFile,
  saveKnowledgeFile,
  getKnowledgeFile,
  exportKnowledgeFile,
} from '@/api/expert'
import type { ExpertStatus, ExpertRoleStatus } from '@/api/expert'

/**
 * 知识库管理（V2 本地文件知识库 · 运维页）。
 * 知识以 {report.expert.base-dir}/AG-01~AG-05/*.md + SHARED/*.md 本地文件维护，本页提供：
 * 状态查看（来源/文件清单/是否注入指引）+ 上传(.md) + 在线编辑/新建(.md) + 导出 + 热加载 + 注入开关。
 * SHARED 为共享知识目录（所有角色 agent 均可读取，不参与角色指引注入）。
 */
const ROLES = ['AG-01', 'AG-02', 'AG-03', 'AG-04', 'AG-05', 'SHARED'] as const

const status = ref<ExpertStatus | null>(null)
const loading = ref(false)
const reloading = ref(false)
const switchLoading = ref(false)
const injectEnabled = ref(true)

const roles = computed<ExpertRoleStatus[]>(() => {
  if (!status.value) return []
  return ROLES.map((r) => status.value![r] as ExpertRoleStatus).filter(Boolean)
})
const baseDir = computed(() => status.value?.baseDir || '-')

const sourceMeta: Record<string, { label: string; type: 'success' | 'warning' | 'info' }> = {
  file: { label: '文件', type: 'success' },
  builtin: { label: '内置兜底', type: 'warning' },
  none: { label: '缺失', type: 'info' },
}

// ===== 上传 =====
const fileInput = ref<HTMLInputElement>()
const activeUploadRole = ref<string | null>(null)
const uploadingRole = ref<string | null>(null)

// ===== 编辑/新建 =====
const dialog = ref({ visible: false, role: '', fileName: '', content: '', isNew: false, saving: false, loading: false })

// ===== 导出 =====
const exportingRole = ref<string | null>(null)

async function load() {
  loading.value = true
  try {
    status.value = await getExpertStatus()
    injectEnabled.value = !!status.value?.injectEnabled
  } catch (e: any) {
    ElMessage.error(e?.message || '加载知识库状态失败')
  } finally {
    loading.value = false
  }
}

async function reload() {
  reloading.value = true
  try {
    status.value = await reloadKnowledgeBase()
    ElMessage.success('知识库已热加载')
  } catch (e: any) {
    ElMessage.error(e?.message || '热加载失败')
  } finally {
    reloading.value = false
  }
}

async function toggleInject(v: boolean) {
  switchLoading.value = true
  try {
    const res = await setInjectEnabled(v)
    injectEnabled.value = res.enabled
    ElMessage.success(res.enabled ? '已开启知识库指引注入' : '已关闭知识库指引注入')
  } catch (e: any) {
    ElMessage.error(e?.message || '切换失败')
  } finally {
    switchLoading.value = false
  }
}

// ===== 上传 =====
function pickUpload(role: string) {
  activeUploadRole.value = role
  fileInput.value?.click()
}

async function onFilePicked(e: Event) {
  const el = e.target as HTMLInputElement
  const f = el.files?.[0]
  const role = activeUploadRole.value
  el.value = ''
  activeUploadRole.value = null
  if (!f || !role) return
  if (!f.name.toLowerCase().endsWith('.md')) {
    ElMessage.warning('仅支持上传 .md 文件')
    return
  }
  uploadingRole.value = role
  try {
    const res = await uploadKnowledgeFile(role, f)
    status.value = res.status
    ElMessage.success(`已上传 ${res.saved}`)
  } catch (err: any) {
    ElMessage.error(err?.message || '上传失败')
  } finally {
    uploadingRole.value = null
  }
}

// ===== 编辑/新建 =====
function openNew(role: string) {
  dialog.value = { visible: true, role, fileName: '', content: '', isNew: true, saving: false, loading: false }
}

async function openEdit(role: string, fileName: string) {
  dialog.value = { visible: true, role, fileName, content: '', isNew: false, saving: false, loading: true }
  try {
    const res = await getKnowledgeFile(role, fileName)
    dialog.value.content = res.content
  } catch (e: any) {
    ElMessage.error(e?.message || '读取文件失败')
    dialog.value.visible = false
  } finally {
    dialog.value.loading = false
  }
}

async function saveDialog() {
  const d = dialog.value
  if (!d.fileName.trim().toLowerCase().endsWith('.md')) {
    ElMessage.warning('文件名必须以 .md 结尾')
    return
  }
  d.saving = true
  try {
    const res = await saveKnowledgeFile(d.role, d.fileName.trim(), d.content)
    status.value = res.status
    ElMessage.success(`已保存 ${res.saved}`)
    d.visible = false
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    d.saving = false
  }
}

// ===== 导出 =====
async function exportRole(role: string) {
  exportingRole.value = role
  try {
    const blob = await exportKnowledgeFile(role)
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `knowledge_${role}.md`
    document.body.appendChild(a)
    a.click()
    document.body.removeChild(a)
    URL.revokeObjectURL(url)
  } catch (e: any) {
    ElMessage.error(e?.message || '导出失败')
  } finally {
    exportingRole.value = null
  }
}

onMounted(load)
</script>

<template>
  <div class="expert-ops">
    <el-card shadow="never" class="ops-card">
      <template #header>
        <div class="ops-header">
          <span>本地文件知识库 · 运维</span>
          <el-button :loading="reloading" type="primary" size="small" @click="reload">热加载</el-button>
        </div>
      </template>

      <div class="ops-meta">
        <div class="meta-item">
          <span class="meta-label">知识库根目录</span>
          <code>{{ baseDir }}</code>
        </div>
        <div class="meta-item">
          <span class="meta-label">指引注入开关（A/B）</span>
          <el-switch :model-value="injectEnabled" :loading="switchLoading" @change="toggleInject" />
          <span class="meta-hint">关闭后不再注入角色知识库指引，仅走 DB 提示词</span>
        </div>
      </div>

      <el-table :data="roles" v-loading="loading" border stripe size="small">
        <el-table-column prop="role" label="角色" width="80" />
        <el-table-column prop="roleName" label="角色名" min-width="110" />
        <el-table-column label="来源" width="100">
          <template #default="{ row }">
            <el-tag :type="sourceMeta[row.source]?.type || 'info'" size="small">
              {{ sourceMeta[row.source]?.label || row.source }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="知识文件（.md）" min-width="240">
          <template #default="{ row }">
            <div class="file-list">
              <span v-for="f in row.files" :key="f" class="file-item">
                <code>{{ f }}</code>
                <el-link type="primary" :underline="false" @click="openEdit(row.role, f)">编辑</el-link>
              </span>
              <span v-if="!row.files.length" class="empty">（无文件）</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="chars" label="字符数" width="90" />
        <el-table-column label="注入指引" width="90">
          <template #default="{ row }">
            <el-tag v-if="row.injectable" type="success" size="small">是</el-tag>
            <el-tag v-else type="info" size="small">否</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210">
          <template #default="{ row }">
            <el-button size="small" :loading="uploadingRole === row.role" @click="pickUpload(row.role)">上传</el-button>
            <el-button size="small" @click="openNew(row.role)">新建</el-button>
            <el-button size="small" :loading="exportingRole === row.role" @click="exportRole(row.role)">导出</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card shadow="never" class="ops-card">
      <template #header>知识文件维护说明</template>
      <ul class="ops-tips">
        <li>按角色在 <code>{根目录}/AG-01~AG-05/</code> 下维护 <code>.md</code> 知识文件；<b>共享知识放 <code>{根目录}/SHARED/</code></b>（所有角色 agent 均可读取，不绑定具体角色）。上传/在线编辑仅支持 .md，单文件建议 10~50KB。</li>
        <li>修改文件后自动热加载，无需重启；agent 需要知识时经 <code>list_files</code> / <code>read_file</code> 工具按需读取，正文不再整体注入。</li>
        <li>角色知识内容含「请填写」占位或目录为空 → 该角色不注入指引，零行为变化（机制就绪、内容待填）。</li>
        <li>来源：<b>文件</b>=读取到本地知识文件；<b>内置兜底</b>=未放文件、回退 classpath 内置模板；<b>缺失</b>=均无。「导出」下载对应知识桶合并版 .md。</li>
      </ul>
    </el-card>

    <input ref="fileInput" type="file" class="hidden-input" accept=".md" @change="onFilePicked" />

    <el-dialog
      v-model="dialog.visible"
      :title="dialog.isNew ? `新建知识文件 · ${dialog.role}` : `编辑知识文件 · ${dialog.fileName}`"
      width="640px"
      top="6vh"
    >
      <el-form label-width="70px" v-loading="dialog.loading">
        <el-form-item label="文件名">
          <el-input v-model="dialog.fileName" :disabled="!dialog.isNew" placeholder="如 原则.md（必须以 .md 结尾）" />
        </el-form-item>
        <el-form-item label="内容">
          <el-input v-model="dialog.content" type="textarea" :rows="18" class="md-editor" placeholder="Markdown 内容…" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="saveDialog">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.ops-card {
  margin-bottom: 16px;
}
.ops-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.ops-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 24px;
  margin-bottom: 12px;
}
.meta-item {
  display: flex;
  align-items: center;
  gap: 8px;
}
.meta-label {
  color: var(--el-text-color-secondary);
}
.meta-hint {
  color: var(--el-text-color-placeholder);
  font-size: 12px;
}
.file-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 12px;
}
.file-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.file-item .empty,
.empty {
  color: var(--el-text-color-placeholder);
}
.ops-tips {
  margin: 0;
  padding-left: 18px;
  line-height: 1.9;
}
.ops-tips li {
  color: var(--el-text-color-regular);
}
code {
  background: var(--el-fill-color-light);
  padding: 1px 6px;
  border-radius: 4px;
}
.hidden-input {
  display: none;
}
.md-editor :deep(textarea) {
  font-family: var(--el-font-family-mono, Consolas, Monaco, monospace);
  font-size: 13px;
  line-height: 1.6;
}
</style>
