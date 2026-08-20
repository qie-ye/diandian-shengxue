<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import AgentConfigEditor from '@/components/AgentConfigEditor.vue'
import { apiFetch } from '@/api/http'
import { useListCacheStore } from '@/stores/listCache'
import { editorRoute } from '@/views/editor/useEditorSwitch'

const listCache = useListCacheStore()

/**
 * 模板管理列表页 — 按模块分组（志愿分析/升学评估/选科沙盘/多元升学/学情诊断），
 * 点击具体报告卡片进入模板编辑；支持复制为报告/新建报告（自由组合智能体）。
 */

const router = useRouter()

interface TemplateItem {
  id: number
  templateCode: string
  templateName: string
  category: string
  status: number
  version: string
  agentGrayPercent: number
}

interface TemplateCodeResult {
  templateCode: string
}

const MODULES: Record<string, { label: string; icon: string; desc: string }> = {
  VOLUNTEER: { label: '志愿分析', icon: 'Aim', desc: '志愿 AI 诊断/冲稳保分析' },
  EVALUATION: { label: '升学评估', icon: 'TrendCharts', desc: '预测/定位/竞争力/冲稳保' },
  SUBJECT: { label: '选科沙盘', icon: 'Grid', desc: '选科组合/决策模拟/后效验证' },
  MULTI: { label: '多元升学', icon: 'Compass', desc: '强基/综评/港澳/专项路径' },
  XQZD: { label: '学情诊断', icon: 'DataAnalysis', desc: '学业适应/目标差距/提分方案' },
}

const templates = ref<TemplateItem[]>([])
const loading = ref(false)
const activeModule = ref('VOLUNTEER')
// 分页状态（当前模块内分页，用后端 Pageable + total）
const page = ref(1)
const size = ref(50)
const total = ref(0)
let reqSeq = 0

const moduleList = computed(() => Object.entries(MODULES).map(([code, m]) => ({
  code,
  ...m,
  // 当前激活模块显示后端真实总数，其余模块显示前端已加载子集计数
  count: code === activeModule.value ? total.value : templates.value.filter((t) => t.category === code).length,
})))

const currentTemplates = computed(() =>
  templates.value.filter((t) => t.category === activeModule.value),
)

async function load(force = false) {
  if (!force && listCache.templateValid) {
    templates.value = listCache.templateList!.data
    // 缓存命中：total 用当前模块缓存条数近似（强制刷新后用后端 totalElements 校准）
    total.value = templates.value.filter((t) => t.category === activeModule.value).length
    return
  }
  const seq = ++reqSeq
  loading.value = true
  try {
    const q = new URLSearchParams()
    q.set('page', String(page.value - 1))
    q.set('size', String(size.value))
    q.set('category', activeModule.value)
    const res = await apiFetch<any>(`/api/admin/template/list?${q.toString()}`)
    if (seq !== reqSeq) return
    templates.value = res?.content || []
    // 后端返回 Spring Page 结构：totalElements 是真实总数
    total.value = res?.totalElements ?? templates.value.length
    listCache.setTemplateList(templates.value)
  } catch (e: any) {
    if (seq !== reqSeq) return
    ElMessage.error(e?.message || '加载模板列表失败')
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

function switchModule(code: string) {
  activeModule.value = code
  page.value = 1 // 切换模块回第一页
  load(true)
}

function handlePageChange() {
  load(true)
}
function handleSizeChange() {
  page.value = 1 // size 变化回第一页
  load(true)
}

function statusTag(s: number): { label: string; type: 'success' | 'warning' | 'info' | 'danger' } {
  const map: Record<number, any> = {
    0: { label: '草稿', type: 'info' },
    1: { label: '灰度', type: 'warning' },
    2: { label: '已发布', type: 'success' },
    3: { label: '已下线', type: 'danger' },
  }
  return map[s] || { label: `状态${s}`, type: 'info' }
}

function enterEditor(t: TemplateItem) {
  router.push(editorRoute(t.templateCode))
}

// ============ 复制为报告 ============
const copyDialog = ref(false)
const copyForm = ref<{ sourceTemplateId: number | null; newTemplateCode: string; newTemplateName: string; agentConfig: string }>(
  { sourceTemplateId: null, newTemplateCode: '', newTemplateName: '', agentConfig: '' },
)
const copying = ref(false)

async function openCopy(t: TemplateItem) {
  copyForm.value = { sourceTemplateId: t.id, newTemplateCode: '', newTemplateName: `${t.templateName}（副本）`, agentConfig: '' }
  // 加载源模板的 agent_config 作为默认编排
  try {
    const detail = await apiFetch<any>(`/api/admin/template/${t.id}`)
    copyForm.value.agentConfig = detail?.agentConfig || '{"orchestrator":"generic_parallel","agents":[]}'
  } catch {
    copyForm.value.agentConfig = '{"orchestrator":"generic_parallel","agents":[]}'
  }
  copyDialog.value = true
}

async function submitCopy() {
  if (!copyForm.value.newTemplateCode) { ElMessage.warning('请填写新模板 code'); return }
  copying.value = true
  try {
    const res = await apiFetch<TemplateCodeResult>('/api/admin/template/copy', {
      method: 'POST',
      body: copyForm.value,
    })
    ElMessage.success(`已复制为新模板：${res.templateCode}`)
    copyDialog.value = false
    listCache.invalidateTemplate()
    await load(true)
    router.push(editorRoute(res.templateCode))
  } catch (e: any) {
    ElMessage.error(e?.message || '复制失败')
  } finally {
    copying.value = false
  }
}

async function removeTemplate(t: TemplateItem) {
  try {
    await ElMessageBox.confirm(
      `确认删除模板「${t.templateName}」（${t.templateCode}）？\n删除后不可恢复。`,
      '删除确认',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await apiFetch(`/api/admin/template/${t.id}`, { method: 'DELETE' })
    ElMessage.success('已删除')
    listCache.invalidateTemplate()
    await load(true)
  } catch (e: any) {
    ElMessage.error(e?.message || '删除失败')
  }
}

// ============ 新建报告（从零，第一版从简） ============
const createDialog = ref(false)
const createStep = ref(0)
const createForm = ref<{ templateCode: string; templateName: string; category: string; agentConfig: string }>(
  { templateCode: '', templateName: '', category: 'EVALUATION', agentConfig: '' },
)
const creating = ref(false)

function openCreate() {
  createStep.value = 0
  createForm.value = { templateCode: '', templateName: '', category: activeModule.value, agentConfig: '' }
  createDialog.value = true
}

async function submitCreate() {
  if (!createForm.value.templateCode) { ElMessage.warning('请填写模板 code'); return }
  if (!createForm.value.templateName) { ElMessage.warning('请填写模板名称'); return }
  creating.value = true
  try {
    // 骨架 HTML（第一版从简，板块由后续编辑器搭建）
    // 若已编排 agent → 按 outputKey 生成占位段，让画布/预览能看到智能体内容位置（编排可见性 TASK-1）
    const skeleton = buildSkeletonHtml(createForm.value.templateName, createForm.value.agentConfig)
    const body = {
      templateCode: createForm.value.templateCode,
      templateName: createForm.value.templateName,
      category: createForm.value.category,
      htmlContent: skeleton,
      agentConfig: createForm.value.agentConfig || '{"orchestrator":"generic_parallel","agents":[]}',
      status: 0,
      version: 'v1.0',
    }
    const res = await apiFetch<TemplateCodeResult>('/api/admin/template/save', { method: 'POST', body })
    ElMessage.success(`报告已创建：${res.templateCode}`)
    createDialog.value = false
    listCache.invalidateTemplate()
    await load(true)
    router.push(editorRoute(res.templateCode))
  } catch (e: any) {
    ElMessage.error(e?.message || '创建失败')
  } finally {
    creating.value = false
  }
}

/** 按 agent_config 生成骨架 HTML：每个 agent 输出一个占位板块（${ai.{outputKey}} 引用） */
function buildSkeletonHtml(templateName: string, agentConfig: string): string {
  const agents: { agentCode: string; outputKey: string }[] = []
  try {
    const cfg = JSON.parse(agentConfig || '{}')
    if (Array.isArray(cfg?.agents)) {
      for (const a of cfg.agents) {
        if (a?.agentCode && a?.outputKey) agents.push({ agentCode: a.agentCode, outputKey: a.outputKey })
      }
    }
  } catch {
    // 非法 agent_config → 保留原骨架
  }

  const head = `<html><body><h1>${templateName}</h1>`
  const placeholderNote = `<p>（请在模板编辑器中搭建板块内容，或继续配置 Agent 编排）</p>`
  if (agents.length === 0) {
    return `${head}${placeholderNote}</body></html>`
  }

  const sections = agents
    .map((a) =>
      `<div class="sec"><div class="sec-title">智能体板块 · ${a.agentCode}</div>` +
      `<div class="card text-justify">${'${ai.' + a.outputKey + '!""}'}</div></div>`,
    )
    .join('\n')
  return `${head}${placeholderNote}${sections}</body></html>`
}

onMounted(load)
</script>

<template>
  <div class="tpl-page">
    <!-- 模块分组导航 -->
    <div class="module-nav">
      <div
        v-for="m in moduleList"
        :key="m.code"
        class="module-card"
        :class="{ active: m.code === activeModule }"
        @click="switchModule(m.code)"
      >
        <div class="m-icon"><el-icon :size="22"><component :is="m.icon" /></el-icon></div>
        <div class="m-body">
          <div class="m-label">{{ m.label }}</div>
          <div class="m-desc">{{ m.desc }}</div>
        </div>
        <div class="m-count">{{ m.count }}</div>
      </div>
    </div>

    <!-- 当前模块的报告列表 -->
    <div class="tpl-list" v-loading="loading">
      <div class="list-header">
        <span class="lh-title">{{ MODULES[activeModule]?.label }} · 报告模板</span>
        <div class="lh-actions">
          <el-button type="primary" size="small" @click="openCreate">
            <el-icon><Plus /></el-icon> 新建报告
          </el-button>
          <el-button size="small" @click="load(true)">刷新</el-button>
        </div>
      </div>

      <div v-if="currentTemplates.length" class="tpl-grid">
        <div
          v-for="t in currentTemplates"
          :key="t.id"
          class="tpl-card"
          @click="enterEditor(t)"
        >
          <div class="tc-header">
            <span class="tc-code">{{ t.templateCode }}</span>
            <el-tag size="small" :type="statusTag(t.status).type">{{ statusTag(t.status).label }}</el-tag>
          </div>
          <div class="tc-name">{{ t.templateName }}</div>
          <div class="tc-meta">
            <span>版本 {{ t.version }}</span>
            <span v-if="t.agentGrayPercent > 0">Agent 灰度 {{ t.agentGrayPercent }}%</span>
          </div>
          <div class="tc-action">
            <el-icon><Right /></el-icon> 进入编辑
            <el-button size="small" text type="primary" style="margin-left:auto;" @click.stop="openCopy(t)">
              复制为报告
            </el-button>
            <el-button size="small" text type="danger" @click.stop="removeTemplate(t)">删除</el-button>
          </div>
        </div>
      </div>
      <el-empty v-else-if="!loading" description="该模块暂无模板" />
      <div v-if="total > size" class="pager-bar">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :total="total"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </div>

    <!-- 复制为报告弹窗 -->
    <el-dialog v-model="copyDialog" title="复制为报告" width="760px" top="4vh">
      <el-form label-width="100px">
        <el-form-item label="新模板 code" required>
          <el-input v-model="copyForm.newTemplateCode" placeholder="如 my_report_v1" />
        </el-form-item>
        <el-form-item label="新模板名称" required>
          <el-input v-model="copyForm.newTemplateName" placeholder="如：我的升学报告（副本）" />
        </el-form-item>
        <el-form-item label="Agent 编排">
          <AgentConfigEditor v-model="copyForm.agentConfig" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="copyDialog = false">取消</el-button>
        <el-button type="primary" :loading="copying" @click="submitCopy">复制</el-button>
      </template>
    </el-dialog>

    <!-- 新建报告弹窗（从零向导） -->
    <el-dialog v-model="createDialog" title="新建报告" width="760px" top="4vh">
      <el-steps :active="createStep" simple style="margin-bottom: 20px;">
        <el-step title="基本信息" />
        <el-step title="挂载智能体" />
      </el-steps>

      <template v-if="createStep === 0">
        <el-form label-width="100px">
          <el-form-item label="模板 code" required>
            <el-input v-model="createForm.templateCode" placeholder="如 my_report_v1" />
          </el-form-item>
          <el-form-item label="模板名称" required>
            <el-input v-model="createForm.templateName" placeholder="如：我的升学报告" />
          </el-form-item>
          <el-form-item label="分类">
            <el-select v-model="createForm.category" style="width: 100%">
              <el-option v-for="(m, code) in MODULES" :key="code" :value="code" :label="m.label" />
            </el-select>
          </el-form-item>
        </el-form>
      </template>
      <template v-else>
        <AgentConfigEditor v-model="createForm.agentConfig" />
      </template>

      <template #footer>
        <el-button @click="createDialog = false">取消</el-button>
        <el-button v-if="createStep === 1" @click="createStep = 0">上一步</el-button>
        <el-button v-if="createStep === 0" type="primary" @click="createStep = 1">下一步</el-button>
        <el-button v-else type="primary" :loading="creating" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.tpl-page {
  padding: 16px 20px;
  height: 100%;
  overflow: auto;
}
.module-nav {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 20px;
}
.module-card {
  flex: 1;
  min-width: 200px;
  display: flex;
  align-items: center;
  gap: 12px;
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  padding: 14px 16px;
  cursor: pointer;
  transition: all 0.15s;
}
.module-card:hover {
  border-color: #409eff;
  box-shadow: 0 2px 8px rgba(64, 158, 255, 0.12);
}
.module-card.active {
  border-color: #409eff;
  background: #eff6ff;
}
.m-icon {
  width: 44px;
  height: 44px;
  border-radius: 8px;
  background: #f1f5f9;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #409eff;
}
.m-body {
  flex: 1;
}
.m-label {
  font-size: 15px;
  font-weight: 700;
  color: #1f2937;
}
.m-desc {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 2px;
}
.m-count {
  font-size: 20px;
  font-weight: 700;
  color: #c9a96e;
}
.tpl-list {
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  padding: 16px;
}
.pager-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}
.list-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
}
.lh-title {
  font-size: 15px;
  font-weight: 700;
}
.tpl-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 12px;
}
.tpl-card {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 14px 16px;
  cursor: pointer;
  transition: all 0.15s;
}
.tpl-card:hover {
  border-color: #409eff;
  box-shadow: 0 2px 8px rgba(64, 158, 255, 0.12);
}
.tc-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
}
.tc-code {
  font-family: monospace;
  font-size: 13px;
  font-weight: 600;
  color: #2563eb;
}
.tc-name {
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
  margin-bottom: 8px;
}
.tc-meta {
  font-size: 12px;
  color: #94a3b8;
  display: flex;
  gap: 12px;
  margin-bottom: 8px;
}
.tc-action {
  font-size: 12px;
  color: #409eff;
  display: flex;
  align-items: center;
  gap: 4px;
}
</style>
