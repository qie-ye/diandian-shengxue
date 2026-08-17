<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { VARIABLE_CATEGORIES, getVariableSyntax, VAR_LABEL_MAP } from '../lib/variables'
import { SECTION_BLOCKS } from '../lib/blocks'
import { apiFetch } from '@/api/http'

/**
 * 变量面板（TASK-2 阶段②）。
 * - 渲染变量分类目录（静态 + 后端动态目录覆盖）
 * - 搜索过滤
 * - 按选中章节（data-section-type）筛选该章节用到的变量
 * - 拖拽变量 → 写入 dataTransfer（GrapesJS canvas:dragdata 拦截插入 dd-var-tag）
 */

const search = ref('')
const currentSectionVars = ref<string[] | null>(null)
const currentSectionName = ref('')

/** 当前生效的变量分类（可能被后端目录替换） */
const categories = ref(VARIABLE_CATEGORIES)

interface VarItem { name: string; type: string; desc: string; exampleValue: string }

function extractVarsFromBlock(block: any): string[] {
  if (!block || !block.freemarker) return []
  const pattern = /\$\{([a-zA-Z_][\w.]*)/g
  const vars = new Set<string>()
  let m: RegExpExecArray | null
  while ((m = pattern.exec(block.freemarker)) !== null) {
    const name = m[1].split('!')[0].split('?')[0].trim()
    if (!/^(\.now|item)\b/.test(name)) vars.add(name)
  }
  return Array.from(vars)
}

/** 切换选中章节的变量筛选 */
function setSectionFilter(component: any) {
  const sectionType = component?.getAttributes ? component.getAttributes()['data-section-type'] : null
  if (!sectionType) {
    currentSectionVars.value = null
    currentSectionName.value = ''
    return
  }
  const block = SECTION_BLOCKS.find((b: any) => b.typeCode === sectionType)
  if (!block) {
    currentSectionVars.value = null
    currentSectionName.value = ''
    return
  }
  currentSectionVars.value = extractVarsFromBlock(block)
  currentSectionName.value = block.label || sectionType
}

/** 展示用分类列表（按搜索 + 章节筛选） */
const displayGroups = computed(() => {
  const f = search.value.toLowerCase()
  const bySection = currentSectionVars.value
  return categories.value
    .map((cat) => {
      let items = cat.variables
      if (bySection) {
        items = items.filter((v: VarItem) => bySection.includes(v.name))
      }
      if (f) {
        items = items.filter((v: VarItem) => v.name.toLowerCase().indexOf(f) >= 0 || v.desc.indexOf(f) >= 0)
      }
      return { ...cat, variables: items }
    })
    .filter((cat) => cat.variables.length > 0)
})

const collapsedCats = ref<Record<string, boolean>>({})

function toggleCat(name: string) {
  collapsedCats.value[name] = !collapsedCats.value[name]
}

function onDragStart(e: DragEvent, v: VarItem) {
  const syntax = getVariableSyntax(v.name, v.type)
  e.dataTransfer?.setData('text/plain', syntax)
  e.dataTransfer?.setData('variable', v.name)
}

function resetFilter() {
  currentSectionVars.value = null
  currentSectionName.value = ''
  search.value = ''
}

/** 从后端拉取变量目录（失败保持静态目录） */
async function loadCatalog(templateId?: number) {
  try {
    const data = await apiFetch<any>(`/api/admin/template/${templateId || 0}/variable-catalog`)
    if (data?.categories?.length) {
      categories.value = data.categories.map((cat: any) => ({
        name: cat.name,
        icon: cat.icon,
        variables: cat.variables.map((v: any) => ({
          name: v.code, type: v.type, desc: v.label, exampleValue: v.exampleValue,
        })),
      }))
      // 重建中文标签映射
      for (const k of Object.keys(VAR_LABEL_MAP)) delete VAR_LABEL_MAP[k]
      categories.value.forEach((cat) => cat.variables.forEach((v) => { VAR_LABEL_MAP[v.name] = v.desc }))
    }
  } catch {
    // 静默降级静态目录
  }
}

defineExpose({ setSectionFilter, resetFilter, loadCatalog })

onMounted(() => {})
</script>

<template>
  <div class="vars-panel">
    <div v-if="currentSectionName" class="vp-section-filter">
      <span class="vp-section-label">当前章节: <strong>{{ currentSectionName }}</strong></span>
      <el-button size="small" text type="primary" @click="resetFilter">显示全部</el-button>
    </div>
    <div class="vp-search">
      <el-input v-model="search" size="small" placeholder="搜索变量..." clearable>
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
    </div>
    <div class="vp-categories">
      <div v-for="cat in displayGroups" :key="cat.name" class="vp-cat">
        <div class="vp-cat-title" @click="toggleCat(cat.name)">
          <el-icon class="vp-chevron" :class="{ collapsed: collapsedCats[cat.name] }"><ArrowDown /></el-icon>
          <span class="vp-cat-dot" /> {{ cat.name }} ({{ cat.variables.length }})
        </div>
        <div v-if="!collapsedCats[cat.name]" class="vp-items">
          <div
            v-for="v in cat.variables"
            :key="v.name"
            class="vp-item"
            draggable="true"
            :title="v.desc + ' · ' + v.type + ' · 示例: ' + (v.exampleValue || '-')"
            @dragstart="onDragStart($event, v)"
          >
            <span class="vp-item-label">{{ v.desc }}</span>
            <span class="vp-item-code">${v.name}</span>
          </div>
        </div>
      </div>
      <el-empty v-if="displayGroups.length === 0" description="无匹配变量" :image-size="50" />
    </div>
  </div>
</template>

<style scoped>
.vars-panel { height: 100%; display: flex; flex-direction: column; min-height: 0; }
.vp-section-filter {
  display: flex; align-items: center; justify-content: space-between;
  padding: 8px 12px; background: #eff6ff; border-bottom: 1px solid #dbeafe;
}
.vp-section-label { font-size: 12px; color: #374151; }
.vp-search { padding: 8px 12px; }
.vp-categories { flex: 1; overflow: auto; padding: 0 12px 12px; }
.vp-cat { margin-bottom: 8px; }
.vp-cat-title {
  display: flex; align-items: center; gap: 4px; font-size: 12px; font-weight: 600;
  color: #64748b; cursor: pointer; padding: 4px 0;
}
.vp-chevron { transition: transform 0.15s; font-size: 12px; }
.vp-chevron.collapsed { transform: rotate(-90deg); }
.vp-cat-dot { width: 8px; height: 8px; border-radius: 4px; background: #409eff; display: inline-block; }
.vp-items { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 4px; }
.vp-item {
  flex: 1 1 calc(50% - 6px); min-width: 0; cursor: grab; user-select: none;
  border: 1px solid #e5e7eb; border-radius: 6px; padding: 6px 8px; background: #fff;
}
.vp-item:hover { border-color: #409eff; box-shadow: 0 1px 4px rgba(64, 158, 255, 0.15); }
.vp-item-label { display: block; font-size: 12px; color: #1f2937; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.vp-item-code { display: block; font-size: 10px; color: #94a3b8; font-family: monospace; margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>
