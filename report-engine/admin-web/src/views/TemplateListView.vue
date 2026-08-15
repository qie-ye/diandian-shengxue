<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { apiFetch } from '@/api/http'
import { useListCacheStore } from '@/stores/listCache'

const listCache = useListCacheStore()

/**
 * 模板管理列表页 — 按模块分组（志愿分析/升学评估/选科沙盘/多元升学/学情诊断），
 * 点击具体报告卡片才进入模板编辑（iframe 嵌入旧编辑器）。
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

const moduleList = computed(() => Object.entries(MODULES).map(([code, m]) => ({
  code,
  ...m,
  count: templates.value.filter((t) => t.category === code).length,
})))

const currentTemplates = computed(() =>
  templates.value.filter((t) => t.category === activeModule.value),
)

async function load(force = false) {
  if (!force && listCache.templateValid) {
    templates.value = listCache.templateList!.data
    return
  }
  loading.value = true
  try {
    const res = await apiFetch<any>('/api/admin/template/list?size=100')
    templates.value = res?.content || []
    listCache.setTemplateList(templates.value)
  } catch (e: any) {
    ElMessage.error(e?.message || '加载模板列表失败')
  } finally {
    loading.value = false
  }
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
  router.push(`/template/${t.templateCode}/edit`)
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

    <!-- 当前模块的报告列表 -->
    <div class="tpl-list" v-loading="loading">
      <div class="list-header">
        <span class="lh-title">{{ MODULES[activeModule]?.label }} · 报告模板</span>
        <el-button size="small" @click="load(true)">刷新</el-button>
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
          </div>
        </div>
      </div>
      <el-empty v-else-if="!loading" description="该模块暂无模板" />
    </div>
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
