<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import MonacoEditor from '@/components/MonacoEditor.vue'
import VersionTimeline from '@/components/VersionTimeline.vue'
import {
  getCurrent,
  getVersions,
  getChangeLogs,
  getReferences,
  getDiff,
  savePrompt,
  publishPrompt,
  rollbackPrompt,
  getGlobalConstraints,
  updateGlobalConstraints,
  getSmokeResult,
  resmokePrompt,
  rollbackToVerified,
  comparePrompt,
} from '@/api/prompt'
import type {
  PromptCurrent,
  PromptVersion,
  PromptChangeLog,
  TemplateRef,
  PromptCompareResult,
} from '@/api/prompt'
import { ConflictError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { useListCacheStore } from '@/stores/listCache'

const auth = useAuthStore()
const listCache = useListCacheStore()
const canEdit = computed(() => auth.can('admin'))

const route = useRoute()
const router = useRouter()

// ============ 状态 ============
const current = ref<PromptCurrent | null>(null)
const versions = ref<PromptVersion[]>([])
const changeLogs = ref<PromptChangeLog[]>([])
const references = ref<TemplateRef[]>([])
const loadingCurrent = ref(false)

const editorContent = ref('')
const dirty = ref(false)
const saving = ref(false)
const publishing = ref(false)

const showDraftBadge = computed(() => !!current.value?.draft)
const draftBase = computed(() => current.value?.draft?.baseVersion || '')
const draftRevision = computed(() => current.value?.draft?.revision || 0)
const draftUpdatedBy = computed(() => current.value?.draft?.updatedBy || '')

const onlineRefs = computed(() => references.value.filter((r) => r.online))
const offlineRefs = computed(() => references.value.filter((r) => !r.online))

const activeAgent = computed(() => current.value?.agentCode || '')

// 全局约束弹窗
const showGlobalDialog = ref(false)
const globalContent = ref('')
const globalSource = ref('')

function back() {
  router.push('/prompt')
}

// ============ 当前 agent 加载 ============
async function loadCurrent(code: string) {
  loadingCurrent.value = true
  dirty.value = false
  try {
    const [c, v, logs, refs] = await Promise.all([
      getCurrent(code),
      getVersions(code),
      getChangeLogs(code),
      getReferences(code),
    ])
    current.value = c
    versions.value = v
    changeLogs.value = logs
    references.value = refs
    editorContent.value = c.draft?.content ?? c.content
    startSmokePolling()
  } catch (e: any) {
    ElMessage.error(e?.message || '加载失败')
  } finally {
    loadingCurrent.value = false
  }
}

function onEditorChange(v: string) {
  editorContent.value = v
  dirty.value = true
}

/** 跳转试渲染：把当前 agent 引用的模板带过去预填（P15） */
function goPlayground() {
  const firstRef = references.value[0]
  const q = new URLSearchParams()
  if (firstRef?.templateCode) q.set('templateCode', firstRef.templateCode)
  const qs = q.toString()
  router.push(`/playground${qs ? '?' + qs : ''}`)
}

// ============ save ============
async function handleSave() {
  if (!current.value) return
  saving.value = true
  try {
    const res = await savePrompt(activeAgent.value, editorContent.value,
      current.value.draft ? draftRevision.value : null)
    ElMessage.success(`草稿已保存（revision=${res.revision}）`)
    listCache.invalidatePrompt()
    if (res.warnings.length > 0) {
      ElMessageBox.alert(res.warnings.join('\n'), '变量校验警告（已保存，发布时会拦截）', { type: 'warning' })
    }
    dirty.value = false
    await loadCurrent(activeAgent.value)
  } catch (e: any) {
    if (e instanceof ConflictError) {
      await showConflictDialog(e.detail)
    } else {
      ElMessage.error(e?.message || '保存失败')
    }
  } finally {
    saving.value = false
  }
}

// ============ publish ============
async function handlePublish() {
  if (!current.value) return
  if (!showDraftBadge.value) {
    ElMessage.warning('无草稿可发布')
    return
  }
  try {
    await ElMessageBox.confirm(
      buildImpactHtml(),
      '确认发布？',
      {
        confirmButtonText: '发布',
        cancelButtonText: '取消',
        type: 'warning',
        dangerouslyUseHTMLString: true,
        customClass: 'impact-dialog',
      },
    )
  } catch {
    return
  }
  publishing.value = true
  try {
    const res = await publishPrompt(activeAgent.value, draftBase.value, draftRevision.value)
    ElMessage.success(`发布成功：${current.value.version} → ${res.version}`)
    listCache.invalidatePrompt()
    dirty.value = false
    await loadCurrent(activeAgent.value)
  } catch (e: any) {
    if (e instanceof ConflictError) {
      await showConflictDialog(e.detail)
    } else {
      ElMessage.error(e?.message || '发布失败（门禁拦截）')
      await loadCurrent(activeAgent.value)
    }
  } finally {
    publishing.value = false
  }
}

function buildImpactHtml(): string {
  const onlineRows = onlineRefs.value.map((r) =>
    `<tr><td>${r.reportId ?? '-'}</td><td>${r.templateCode}</td><td>${r.templateName}</td><td><el-tag>${r.channel}</el-tag></td></tr>`).join('')
  const offlineRows = offlineRefs.value.map((r) =>
    `<tr><td>${r.reportId ?? '-'}</td><td>${r.templateCode}</td><td>${r.templateName}</td><td>未上线</td></tr>`).join('')
  return `
    <div class="impact-body">
      <div style="font-size:13px;color:#64748b;margin-bottom:8px;">发布后以下引用模板将使用新提示词（${current.value?.version} → 新版本）</div>
      <div style="font-weight:600;margin:8px 0 4px;">已上线引用模板（参与自动冒烟）</div>
      <table class="impact-table">${onlineRows || '<tr><td style="color:#94a3b8">无</td></tr>'}</table>
      <div style="font-weight:600;margin:8px 0 4px;">未上线引用模板（不参与冒烟）</div>
      <table class="impact-table">${offlineRows || '<tr><td style="color:#94a3b8">无</td></tr>'}</table>
      <div style="font-size:12px;color:#94a3b8;margin-top:8px;">草稿基于 ${draftBase.value} · revision=${draftRevision.value} · 变更人 ${draftUpdatedBy.value}</div>
    </div>`
}

// ============ rollback ============
async function handleRollback(targetVersion: string) {
  try {
    await ElMessageBox.confirm(
      `以 v${targetVersion} 的内容发布为新版本（将产生新版本号），确认回滚？`,
      '回滚确认',
      { confirmButtonText: '回滚', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  try {
    const res = await rollbackPrompt(activeAgent.value, targetVersion, 'MANUAL')
    ElMessage.success(`已回滚，新版本：${res.version}`)
    listCache.invalidatePrompt()
    await loadCurrent(activeAgent.value)
  } catch (e: any) {
    ElMessage.error(e?.message || '回滚失败')
  }
}

// ============ 409 冲突 ============
async function showConflictDialog(detail: Record<string, unknown>) {
  const rev = detail.currentRevision as number
  const by = (detail.draftUpdatedBy as string) || '他人'
  try {
    await ElMessageBox.confirm(
      `提示词已被 ${by} 修改（当前 revision=${rev}）。<br>您的修改基于旧 revision，请选择处理方式：`,
      '版本冲突',
      {
        confirmButtonText: '重新加载最新内容',
        cancelButtonText: '放弃我的修改',
        type: 'warning',
        dangerouslyUseHTMLString: true,
      },
    )
    // 重新加载 → 丢弃本地修改，基于最新草稿继续
    await loadCurrent(activeAgent.value)
  } catch {
    // 放弃修改 → 也重新加载
    await loadCurrent(activeAgent.value)
  }
}

// ============ 冒烟横幅（P2） ============
const currentSmoke = ref<'NOT_RUN' | 'RUNNING' | 'PASS' | 'WARN' | 'FAIL' | null>(null)
const smokeLoading = ref(false)
const smokePollTimer = ref<ReturnType<typeof setInterval> | null>(null)

const smokeBanner = computed(() => {
  switch (currentSmoke.value) {
    case 'PASS': return { type: 'success' as const, text: '最新版本冒烟验证通过', icon: 'CircleCheck' }
    case 'WARN': return { type: 'warning' as const, text: '最新版本冒烟验证有警告，可继续使用或回滚', icon: 'Warning' }
    case 'FAIL': return { type: 'danger' as const, text: '最新版本冒烟验证失败！建议立即一键回滚到最近已验证版本', icon: 'CircleClose' }
    case 'RUNNING': return { type: 'info' as const, text: '正在冒烟验证中...', icon: 'Loading' }
    default: return null
  }
})

async function pollSmoke() {
  if (!current.value) return
  try {
    const r = await getSmokeResult(activeAgent.value, current.value.version)
    currentSmoke.value = r.smokeStatus
    // RUNNING 时持续轮询；终态停止
    if (r.smokeStatus !== 'RUNNING' && r.smokeStatus !== 'NOT_RUN') {
      if (smokePollTimer.value) { clearInterval(smokePollTimer.value); smokePollTimer.value = null }
    }
  } catch {
    // 静默
  }
}

function startSmokePolling() {
  if (smokePollTimer.value) clearInterval(smokePollTimer.value)
  pollSmoke()
  smokePollTimer.value = setInterval(pollSmoke, 3000)
}

async function handleResmoke() {
  if (!current.value) return
  smokeLoading.value = true
  try {
    await resmokePrompt(activeAgent.value, current.value.version)
    ElMessage.success('已触发重新验证')
    startSmokePolling()
  } catch (e: any) {
    ElMessage.error(e?.message || '触发失败')
  } finally {
    smokeLoading.value = false
  }
}

async function handleRollbackToVerified() {
  try {
    await ElMessageBox.confirm(
      '将回滚到最近一个冒烟验证通过（PASS/WARN）的发布版并生成新版本，确认？',
      '一键回滚',
      { confirmButtonText: '回滚', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  try {
    const res = await rollbackToVerified(activeAgent.value)
    ElMessage.success(`已回滚，新版本：${res.version}`)
    listCache.invalidatePrompt()
    await loadCurrent(activeAgent.value)
    startSmokePolling()
  } catch (e: any) {
    ElMessage.error(e?.message || '回滚失败')
  }
}

// ============ 提示词对比生成（旧发布版 vs 草稿，两栏） ============
const compareDialog = ref(false)
const comparing = ref(false)
const compareResult = ref<PromptCompareResult | null>(null)

async function handleCompare() {
  if (!current.value) return
  if (!editorContent.value.trim()) {
    ElMessage.warning('请输入草稿提示词后再对比')
    return
  }
  comparing.value = true
  compareDialog.value = true
  compareResult.value = null
  try {
    const firstRef = references.value.find((r) => r.online) ?? references.value[0]
    compareResult.value = await comparePrompt(activeAgent.value, editorContent.value, firstRef?.templateCode)
    if (compareResult.value?.error) {
      ElMessage.warning(`对比失败：${compareResult.value.error}`)
    }
  } catch (e: any) {
    ElMessage.error(e?.message || '对比生成失败')
    compareDialog.value = false
  } finally {
    comparing.value = false
  }
}

// ============ 版本 diff 预览 ============
const diffDialog = ref(false)
const diffHtml = ref('')
const diffFrom = ref('')
const diffTo = ref('')

async function showDiff(from: string, to: string) {
  try {
    const d = await getDiff(activeAgent.value, from, to)
    diffFrom.value = from
    diffTo.value = to
    // 简易 diff：行级并排（P1-C 做完整 side-by-side）
    const aLines = d.from.content.split('\n')
    const bLines = d.to.content.split('\n')
    const max = Math.max(aLines.length, bLines.length)
    const rows: string[] = []
    for (let i = 0; i < max; i++) {
      const a = aLines[i] ?? ''
      const b = bLines[i] ?? ''
      const cls = a === b ? 'diff-same' : 'diff-changed'
      rows.push(`<tr class="${cls}"><td class="ln">${i + 1}</td><td class="a">${escapeHtml(a)}</td><td class="ln">${i + 1}</td><td class="b">${escapeHtml(b)}</td></tr>`)
    }
    diffHtml.value = `<table class="diff-table">${rows.join('')}</table>`
    diffDialog.value = true
  } catch (e: any) {
    ElMessage.error(e?.message || '加载 diff 失败')
  }
}

function escapeHtml(s: string): string {
  return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
}

// ============ 全局约束 ============
async function openGlobalDialog() {
  try {
    const g = await getGlobalConstraints()
    globalContent.value = g.content
    globalSource.value = g.source
    showGlobalDialog.value = true
  } catch (e: any) {
    ElMessage.error(e?.message || '加载全局约束失败')
  }
}

async function saveGlobal() {
  try {
    await updateGlobalConstraints(globalContent.value)
    ElMessage.success('全局约束已更新（即时生效）')
    showGlobalDialog.value = false
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  }
}

// ============ 状态徽标 ============

onMounted(async () => {
  // 编辑页：从路由 agentCode 加载（兼容 query.agentCode 跳转）
  const code = (route.params.agentCode as string) || (route.query.agentCode as string)
  if (code) {
    await loadCurrent(code)
  }
})
</script>

<template>
  <div class="prompt-page">
    <!-- 编辑页头部：返回 + 标题 + 全局约束 -->
    <div class="prompt-edit-header">
      <el-button size="small" text @click="back">
        <el-icon><ArrowLeft /></el-icon> 返回提示词管理
      </el-button>
      <el-button size="small" text @click="openGlobalDialog" style="margin-left:auto;">
        <el-icon><EditPen /></el-icon> 全局约束
      </el-button>
    </div>

    <!-- 编辑区 + 版本 + 日志 -->
    <div class="prompt-main" v-loading="loadingCurrent">
      <template v-if="current">
        <div class="prompt-header">
          <div>
          <div class="p-title">{{ current.agentName || current.agentCode }}</div>
          <div class="p-sub">
            <span class="p-code">{{ current.agentCode }}</span> · {{ current.module }} · 当前版本 <b>{{ current.version }}</b>
              <el-tag v-if="showDraftBadge" size="small" type="warning" effect="plain" style="margin-left:8px;">
                基于 {{ draftBase }} 的草稿 (r{{ draftRevision }})
              </el-tag>
            </div>
          </div>
          <div class="p-actions">
            <el-button :disabled="!current" @click="goPlayground">
              <el-icon><Aim /></el-icon> 试渲染
            </el-button>
            <el-button :disabled="!current || !dirty" @click="handleCompare">
              <el-icon><Sort /></el-icon> 对比生成
            </el-button>
            <el-button type="primary" :loading="saving" :disabled="!dirty || !canEdit" @click="handleSave">保存草稿</el-button>
            <el-button type="success" :loading="publishing" :disabled="!showDraftBadge || !canEdit" @click="handlePublish">发布</el-button>
          </div>
        </div>

        <!-- 冒烟横幅（P2） -->
        <el-alert
          v-if="smokeBanner"
          :type="smokeBanner.type"
          :closable="false"
          show-icon
          style="margin-bottom: 12px"
        >
          <template #title>
            <span>{{ smokeBanner.text }}</span>
            <el-button
              v-if="currentSmoke === 'FAIL'"
              size="small"
              type="danger"
              style="margin-left: 12px"
              @click="handleRollbackToVerified"
            >一键回滚</el-button>
            <el-button
              v-if="currentSmoke === 'FAIL' || currentSmoke === 'WARN'"
              size="small"
              style="margin-left: 8px"
              :loading="smokeLoading"
              @click="handleResmoke"
            >重新验证</el-button>
          </template>
        </el-alert>

        <el-tabs>
          <!-- 编辑 -->
          <el-tab-pane label="编辑">
            <MonacoEditor v-model="editorContent" @update:model-value="onEditorChange" height="460px" />
            <div class="editor-hint">
              <i class="hint-icon">i</i> 输入 <code>${</code> 触发契约字段补全（白名单：student/sxpg/scores/xkpt/interest/dysx/profile/xqzd）。保存仅静态校验，发布时白名单外变量将被拦截。
            </div>
          </el-tab-pane>

          <!-- 版本历史 -->
          <el-tab-pane label="版本历史">
            <VersionTimeline
              :versions="versions"
              :change-logs="changeLogs"
              :active-version="current.version"
              @compare="showDiff"
              @rollback="handleRollback"
            />
          </el-tab-pane>

          <!-- 改动日志 -->
          <el-tab-pane label="改动日志">
            <el-table :data="changeLogs" size="small" max-height="460">
              <el-table-column prop="changedAt" label="时间" width="160" />
              <el-table-column prop="operation" label="操作" width="90">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.operation === 'PUBLISH' ? 'success' : row.operation === 'ROLLBACK' ? 'danger' : 'info'">
                    {{ row.operation }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="版本" width="150">
                <template #default="{ row }">
                  <span v-if="row.fromVersion">{{ row.fromVersion }} → {{ row.createdVersion || row.toVersion }}</span>
                  <span v-else>-</span>
                </template>
              </el-table-column>
              <el-table-column prop="reason" label="原因" width="110" />
              <el-table-column prop="operatorName" label="操作人" width="100" />
            </el-table>
          </el-tab-pane>

          <!-- 引用模板 -->
          <el-tab-pane label="引用模板">
            <div class="ref-list">
              <div v-for="r in references" :key="r.templateId" class="ref-item">
                <span class="ref-code">{{ r.templateCode }}</span>
                <span class="ref-name">{{ r.templateName }}</span>
                <el-tag v-if="r.reportId" size="small" type="info" effect="plain">reportId {{ r.reportId }}</el-tag>
                <el-tag v-if="r.online" size="small" type="success">在线</el-tag>
                <el-tag v-else size="small" type="info" effect="plain">未上线</el-tag>
                <el-tag v-if="r.snapshotBuilder" size="small" effect="plain">{{ r.snapshotBuilder }}</el-tag>
              </div>
              <el-empty v-if="references.length === 0" description="暂无引用模板" />
            </div>
          </el-tab-pane>
        </el-tabs>
      </template>
      <el-empty v-else-if="!loadingCurrent" description="请选择左侧 Agent" style="height:100%;" />
    </div>

    <!-- diff 弹窗 -->
    <el-dialog v-model="diffDialog" title="版本对比" width="80%" top="5vh">
      <div class="diff-meta">对比：{{ diffFrom }} → {{ diffTo }}</div>
      <div class="diff-scroll" v-html="diffHtml"></div>
    </el-dialog>

    <!-- 全局约束弹窗 -->
    <el-dialog v-model="showGlobalDialog" title="全局输出约束" width="70%">
      <div class="global-hint">
        全局约束对全部 25 个 agent 生效（拼接在提示词末尾）。来源：{{ globalSource === 'redis' ? 'Redis（当前生效）' : '代码常量兜底' }}
      </div>
      <MonacoEditor v-model="globalContent" height="360px" />
      <template #footer>
        <el-button @click="showGlobalDialog = false">取消</el-button>
        <el-button type="primary" @click="saveGlobal">保存并生效</el-button>
      </template>
    </el-dialog>

    <!-- 提示词对比弹窗（两栏：旧发布版 vs 草稿） -->
    <el-dialog v-model="compareDialog" title="提示词对比生成（当前发布版 vs 草稿）" width="92%" top="4vh">
      <div v-loading="comparing" style="min-height: 300px;">
        <div class="compare-hint">
          同一份 mock 上下文 + 同一全局约束，仅 systemPrompt 不同。原提示词 = 当前发布版（{{ current?.version }}）。
          <span v-if="compareResult?.costMs"> 耗时 {{ compareResult.costMs }}ms</span>
          <el-alert v-if="compareResult?.error" type="error" :closable="false" show-icon style="margin-top:8px;">
            {{ compareResult.error }}
          </el-alert>
        </div>
        <div class="compare-grid" v-if="compareResult">
          <div class="compare-col">
            <div class="compare-col-title">
              <el-tag size="small" type="info">原提示词 · 发布版 {{ current?.version }}</el-tag>
            </div>
            <div class="compare-prompt">{{ compareResult.original.prompt }}</div>
            <div class="compare-col-label">模型输出</div>
            <div class="compare-output">{{ compareResult.original.output || (compareResult.original.error ? '（生成失败：' + compareResult.original.error + '）' : '生成中/为空...') }}</div>
          </div>
          <div class="compare-col">
            <div class="compare-col-title">
              <el-tag size="small" type="warning">草稿提示词</el-tag>
            </div>
            <div class="compare-prompt">{{ compareResult.modified.prompt }}</div>
            <div class="compare-col-label">模型输出</div>
            <div class="compare-output">{{ compareResult.modified.output || (compareResult.modified.error ? '（生成失败：' + compareResult.modified.error + '）' : '生成中/为空...') }}</div>
          </div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.prompt-page {
  display: flex;
  height: 100%;
  background: #f8fafc;
}
.prompt-side {
  width: 300px;
  background: #fff;
  border-right: 1px solid #e5e7eb;
  display: flex;
  flex-direction: column;
}
.module-tabs {
  display: flex;
  border-bottom: 1px solid #f1f5f9;
}
.module-tab {
  flex: 1;
  text-align: center;
  padding: 10px 4px;
  font-size: 13px;
  color: #64748b;
  cursor: pointer;
  border-bottom: 2px solid transparent;
}
.module-tab.active {
  color: #409eff;
  border-bottom-color: #409eff;
  font-weight: 600;
}
.agent-list {
  flex: 1;
  overflow: auto;
}
.agent-item {
  padding: 10px 14px;
  border-bottom: 1px solid #f1f5f9;
  cursor: pointer;
}
.agent-item:hover {
  background: #f8fafc;
}
.agent-item.active {
  background: #eff6ff;
  border-left: 3px solid #409eff;
}
.agent-name {
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
}
.agent-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 4px;
  font-size: 12px;
  color: #94a3b8;
}
.agent-code {
  font-family: monospace;
}
.side-footer {
  padding: 10px;
  border-top: 1px solid #f1f5f9;
  text-align: center;
}
.prompt-main {
  flex: 1;
  padding: 16px 20px;
  overflow: auto;
  background: #fff;
}
.prompt-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 12px;
}
.p-title {
  font-size: 18px;
  font-weight: 700;
  color: #1f2937;
}
.p-sub {
  font-size: 13px;
  color: #64748b;
  margin-top: 4px;
}
.p-code {
  font-family: monospace;
  color: #2563eb;
}
.p-actions {
  display: flex;
  gap: 8px;
}
.editor-hint {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 8px;
  line-height: 1.8;
}
.editor-hint code {
  background: #f1f5f9;
  padding: 1px 5px;
  border-radius: 3px;
  font-family: monospace;
}
.hint-icon {
  display: inline-block;
  width: 14px;
  height: 14px;
  line-height: 14px;
  text-align: center;
  border-radius: 50%;
  background: #c9a96e;
  color: #fff;
  font-style: normal;
  font-size: 10px;
  margin-right: 4px;
}
.version-list {
  max-height: 460px;
  overflow: auto;
}
.version-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 12px;
  border: 1px solid #f1f5f9;
  border-radius: 6px;
  margin-bottom: 8px;
}
.v-left {
  display: flex;
  align-items: center;
  gap: 10px;
}
.v-time {
  font-size: 12px;
  color: #94a3b8;
}
.ref-list {
  max-height: 460px;
  overflow: auto;
}
.ref-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border: 1px solid #f1f5f9;
  border-radius: 6px;
  margin-bottom: 8px;
}
.ref-code {
  font-family: monospace;
  font-weight: 600;
}
.ref-name {
  flex: 1;
  font-size: 13px;
  color: #64748b;
}
.diff-scroll {
  max-height: 60vh;
  overflow: auto;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
}
.diff-meta {
  font-size: 13px;
  color: #64748b;
  margin-bottom: 8px;
}
.compare-hint {
  font-size: 13px;
  color: #64748b;
  margin-bottom: 12px;
}
.compare-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.compare-col {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 12px;
  min-width: 0;
}
.compare-col-title {
  margin-bottom: 8px;
}
.compare-prompt {
  font-family: monospace;
  font-size: 12px;
  color: #475569;
  background: #f8fafc;
  border: 1px solid #f1f5f9;
  border-radius: 6px;
  padding: 8px;
  max-height: 160px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}
.compare-col-label {
  font-size: 12px;
  color: #94a3b8;
  margin: 10px 0 6px;
}
.compare-output {
  font-size: 13px;
  color: #1f2937;
  line-height: 1.7;
  background: #f8fafc;
  border: 1px solid #f1f5f9;
  border-radius: 6px;
  padding: 10px;
  max-height: 46vh;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>

<style>
/* 影响半径弹窗表格 */
.impact-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}
.impact-table td {
  padding: 4px 8px;
  border-bottom: 1px solid #f1f5f9;
}
.impact-body {
  max-height: 50vh;
  overflow: auto;
}
/* diff 表格 */
.diff-table {
  width: 100%;
  border-collapse: collapse;
  font-family: monospace;
  font-size: 12px;
}
.diff-table td {
  padding: 3px 8px;
  border-bottom: 1px solid #f8fafc;
  white-space: pre-wrap;
  word-break: break-all;
}
.diff-table .ln {
  color: #94a3b8;
  background: #f8fafc;
  text-align: right;
  width: 40px;
  user-select: none;
}
.diff-table .changed {
  background: #fef2f2;
}
.diff-table .changed td {
  color: #dc2626;
}
.diff-same td {
  color: #475569;
}
.diff-changed td {
  background: #fef2f2;
  color: #b91c1c;
}
</style>
