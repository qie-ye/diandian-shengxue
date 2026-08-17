<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listPrompts, createPrompt, deletePrompt } from '@/api/prompt'
import type { PromptListItem } from '@/api/prompt'
import { useListCacheStore } from '@/stores/listCache'

const listCache = useListCacheStore()

/**
 * 提示词管理列表页 — 按模块分组（升学评估/多元升学/选科沙盘/学情诊断/志愿分析），
 * 点击具体 Agent 进入编辑页；支持新建智能体。
 */
const router = useRouter()

const MODULES: Record<string, { label: string; icon: string; desc: string }> = {
  '升学评估': { label: '升学评估', icon: 'TrendCharts', desc: '定位/成绩/政策/选科/建议' },
  '多元升学': { label: '多元升学', icon: 'Compass', desc: '路径全景/画像/申请要点' },
  '选科沙盘': { label: '选科沙盘', icon: 'Grid', desc: '能力评估/组合推荐/后效验证' },
  '学情诊断': { label: '学情诊断', icon: 'DataAnalysis', desc: '成绩/诊断/短板/提分/专业' },
  '志愿分析': { label: '志愿分析', icon: 'Aim', desc: '合理性/就业/专业解读/冲稳保' },
}

const agents = ref<PromptListItem[]>([])
const loading = ref(false)
const activeModule = ref('升学评估')

const moduleList = computed(() => Object.entries(MODULES).map(([code, m]) => ({
  code,
  ...m,
  count: agents.value.filter((a) => a.module === code).length,
})))

const currentAgents = computed(() =>
  agents.value.filter((a) => a.module === activeModule.value),
)

async function load(force = false) {
  if (!force && listCache.promptValid) {
    agents.value = listCache.promptList!.data
    return
  }
  loading.value = true
  try {
    agents.value = await listPrompts()
    listCache.setPromptList(agents.value)
  } catch (e: any) {
    ElMessage.error(e?.message || '加载提示词列表失败')
  } finally {
    loading.value = false
  }
}

function enterEdit(a: PromptListItem) {
  router.push(`/prompt/${a.agentCode}/edit`)
}

async function removeAgent(a: PromptListItem) {
  const refCount = a.references?.length || 0
  try {
    await ElMessageBox.confirm(
      `确认删除智能体「${a.agentName || a.agentCode}」？${refCount > 0 ? `\n该智能体被 ${refCount} 个模板引用，删除后这些模板将无法使用该板块。` : ''}`,
      '删除确认',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await deletePrompt(a.agentCode)
    ElMessage.success('已删除')
    listCache.invalidatePrompt()
    await load(true)
  } catch (e: any) {
    ElMessage.error(e?.message || '删除失败')
  }
}

// ============ 新建智能体 ============
const createDialog = ref(false)
const createForm = ref({ module: '升学评估', agentName: '', content: '' })
const creating = ref(false)

function openCreate() {
  createForm.value = { module: activeModule.value, agentName: '', content: '' }
  createDialog.value = true
}

async function submitCreate() {
  if (!createForm.value.agentName) {
    ElMessage.warning('请填写智能体中文名')
    return
  }
  if (!createForm.value.content) {
    ElMessage.warning('请填写提示词内容')
    return
  }
  creating.value = true
  try {
    const res = await createPrompt(createForm.value.module, createForm.value.agentName, createForm.value.content)
    ElMessage.success(`智能体已创建：${res.agentCode}`)
    createDialog.value = false
    listCache.invalidatePrompt()
    await load(true)
    router.push(`/prompt/${res.agentCode}/edit`)
  } catch (e: any) {
    ElMessage.error(e?.message || '创建失败')
  } finally {
    creating.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="pm-page">
    <!-- 模块分组导航 -->
    <div class="module-nav">
      <div
        v-for="m in moduleList"
        :key="m.code"
        class="module-card"
        :class="{ active: m.code === activeModule }"
        @click="activeModule = m.code"
      >
        <div class="m-icon"><el-icon :size="22"><component :is="m.icon" /></el-icon></div>
        <div class="m-body">
          <div class="m-label">{{ m.label }}</div>
          <div class="m-desc">{{ m.desc }}</div>
        </div>
        <div class="m-count">{{ m.count }}</div>
      </div>
    </div>

    <!-- 当前模块的 Agent 列表 -->
    <div class="agent-list-wrap" v-loading="loading">
      <div class="list-header">
        <span class="lh-title">{{ MODULES[activeModule]?.label }} · Agent 提示词</span>
        <div class="lh-actions">
          <el-button type="primary" size="small" @click="openCreate">
            <el-icon><Plus /></el-icon> 新建智能体
          </el-button>
          <el-button size="small" @click="load(true)">刷新</el-button>
        </div>
      </div>

      <div v-if="currentAgents.length" class="agent-grid">
        <div
          v-for="a in currentAgents"
          :key="a.agentCode"
          class="agent-card"
          @click="enterEdit(a)"
        >
          <div class="ac-header">
            <span class="ac-name-main">{{ a.agentName || a.agentCode }}</span>
            <el-tag size="small" type="info" effect="plain">{{ a.version }}</el-tag>
          </div>
          <div class="ac-code-sub">{{ a.agentCode }}</div>
          <div class="ac-meta">
            <span v-if="a.references.some((r) => r.online)" class="ac-online">在线</span>
            <span v-else class="ac-offline">未上线</span>
            <span>{{ a.references.length }} 个引用模板</span>
          </div>
          <div class="ac-action">
            <el-icon><Right /></el-icon> 进入编辑
            <el-button size="small" text type="danger" style="margin-left:auto;" @click.stop="removeAgent(a)">删除</el-button>
          </div>
        </div>
      </div>
      <el-empty v-else-if="!loading" description="该模块暂无 Agent" />
    </div>

    <!-- 新建智能体弹窗 -->
    <el-dialog v-model="createDialog" title="新建智能体" width="640px" top="6vh">
      <el-form label-width="90px">
        <el-form-item label="所属模块" required>
          <el-select v-model="createForm.module" style="width: 100%">
            <el-option v-for="(m, code) in MODULES" :key="code" :value="code" :label="m.label" />
          </el-select>
        </el-form-item>
        <el-form-item label="智能体名称" required>
          <el-input v-model="createForm.agentName" placeholder="如：专业对比分析" maxlength="30" show-word-limit />
          <div class="create-hint">将自动生成 agentCode（中文名转拼音，如 sxpg_zhuanyeduibifenxi）</div>
        </el-form-item>
        <el-form-item label="提示词内容" required>
          <el-input
            v-model="createForm.content"
            type="textarea"
            :rows="10"
            placeholder="请输入提示词内容，可用 ${student.xxx} 等白名单变量"
            style="font-family: monospace;"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialog = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.pm-page {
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
.agent-list-wrap {
  background: #fff;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  padding: 16px;
}
.list-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
}
.lh-actions {
  display: flex;
  gap: 8px;
}
.create-hint {
  font-size: 11px;
  color: #94a3b8;
  margin-top: 4px;
}
.lh-title {
  font-size: 15px;
  font-weight: 700;
}
.agent-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 12px;
}
.agent-card {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 14px 16px;
  cursor: pointer;
  transition: all 0.15s;
}
.agent-card:hover {
  border-color: #409eff;
  box-shadow: 0 2px 8px rgba(64, 158, 255, 0.12);
}
.ac-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
}
.ac-name-main {
  font-family: inherit;
  font-size: 14px;
  font-weight: 700;
  color: #1f2937;
}
.ac-code-sub {
  font-family: monospace;
  font-size: 11px;
  color: #94a3b8;
  margin: 2px 0 8px;
}
.ac-meta {
  font-size: 12px;
  color: #94a3b8;
  display: flex;
  gap: 12px;
  margin-bottom: 8px;
}
.ac-online {
  color: #67c23a;
}
.ac-offline {
  color: #94a3b8;
}
.ac-action {
  font-size: 12px;
  color: #409eff;
  display: flex;
  align-items: center;
  gap: 4px;
}
</style>
