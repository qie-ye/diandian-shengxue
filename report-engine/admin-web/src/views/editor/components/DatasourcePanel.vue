<script setup lang="ts">
import { ref, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { SECTION_BLOCKS } from '../lib/blocks'

/**
 * 数据源面板（TASK-2 阶段②）。
 * - 未选中章节：展示全部 Section 的数据源总览，点击卡片定位画布组件
 * - 选中章节：编辑数据源（类型/配置JSON/结果变量名）→ 应用写回 data-source-config 属性
 */

const props = defineProps<{
  editor: any
}>()

const selected = ref<any>(null)

const typeOptions = [
  { value: 'BUILTIN', label: 'BUILTIN (内置函数)' },
  { value: 'SQL_LOCAL', label: 'SQL_LOCAL (本地SQL)' },
  { value: 'REMOTE', label: 'REMOTE (HTTP远程)' },
  { value: 'AI', label: 'AI (大模型生成)' },
]

const typeLabels: Record<string, string> = { BUILTIN: '内置函数', SQL_LOCAL: '本地SQL', REMOTE: 'HTTP远程', AI: 'AI大模型' }
const typeColors: Record<string, string> = { BUILTIN: '#2563eb', SQL_LOCAL: '#16a34a', REMOTE: '#7c3aed', AI: '#d97706' }

const editing = ref(false)
const formType = ref('BUILTIN')
const formConfig = ref('{}')
const formResultKey = ref('')

const selectedSectionType = computed(() =>
  selected.value?.getAttributes?.()?.['data-section-type'] || null,
)

/** 当前选中组件的 block 定义（含 dataSource） */
const selectedBlock = computed(() =>
  SECTION_BLOCKS.find((b: any) => b.typeCode === selectedSectionType.value) || null,
)

const isEditing = computed(() => !!selectedSectionType.value)

function onSelect(component: any) {
  selected.value = component
  editing.value = false
  if (component?.getAttributes && component.getAttributes()['data-section-type']) {
    const block = SECTION_BLOCKS.find((b: any) => b.typeCode === component.getAttributes()['data-section-type'])
    const ds = block?.dataSource
    editing.value = true
    formType.value = ds?.type || 'BUILTIN'
    formConfig.value = JSON.stringify(ds || { type: 'BUILTIN' }, null, 2)
    formResultKey.value = ds?.resultKey || ''
  }
}

function onDeselect() {
  selected.value = null
  editing.value = false
}

/** 总览卡片：定位画布组件 */
function locateSection(typeCode: string, label: string) {
  if (!props.editor) return
  const comps = props.editor.getWrapper().find('[data-section-type="' + typeCode + '"]')
  if (comps.length > 0) {
    props.editor.select(comps[0])
  } else {
    ElMessage.warning(`请先将「${label}」拖入画布`)
  }
}

function applyConfig() {
  try {
    const parsed = JSON.parse(formConfig.value)
    parsed.type = formType.value
    if (formResultKey.value) parsed.resultKey = formResultKey.value
    if (selected.value) {
      selected.value.addAttributes({ 'data-source-config': JSON.stringify(parsed) })
    }
    ElMessage.success('数据源配置已应用')
  } catch (e: any) {
    ElMessage.error('配置JSON格式错误: ' + e.message)
  }
}

defineExpose({ onSelect, onDeselect })
</script>

<template>
  <div class="ds-panel">
    <!-- 未选中 → 总览 -->
    <div v-if="!isEditing" class="ds-overview">
      <div class="ds-ov-title">数据源总览</div>
      <div class="ds-ov-tip">点击卡片编辑对应章节的数据源</div>
      <div class="ds-ov-list">
        <div
          v-for="b in SECTION_BLOCKS"
          :key="b.typeCode"
          class="ds-card"
          @click="locateSection(b.typeCode!, b.label)"
        >
          <div class="ds-card-name">{{ b.label }}</div>
          <div class="ds-card-meta">
            <span class="ds-card-type" :style="{ color: typeColors[b.dataSource?.type || ''] || '#94a3b8' }">
              {{ b.dataSource ? (typeLabels[b.dataSource.type] || b.dataSource.type) : '无数据源' }}
            </span>
            <span v-if="b.dataSource?.resultKey" class="ds-card-key">{{ b.dataSource.resultKey }}</span>
          </div>
          <div class="ds-card-detail">
            {{ b.dataSource ? (b.dataSource.model || b.dataSource.function || b.dataSource.dataView || '') : '静态内容' }}
          </div>
        </div>
      </div>
    </div>

    <!-- 选中 → 编辑表单 -->
    <div v-else class="ds-form">
      <el-form label-position="top" size="small">
        <el-form-item label="章节类型">
          <el-input :model-value="selectedSectionType || ''" readonly />
        </el-form-item>
        <el-form-item label="数据源类型">
          <el-select v-model="formType" style="width: 100%">
            <el-option v-for="o in typeOptions" :key="o.value" :value="o.value" :label="o.label" />
          </el-select>
        </el-form-item>
        <el-form-item label="配置JSON">
          <el-input v-model="formConfig" type="textarea" :rows="6" />
        </el-form-item>
        <el-form-item label="结果变量名">
          <el-input v-model="formResultKey" placeholder="data" />
        </el-form-item>
        <el-button type="primary" size="small" style="width: 100%" @click="applyConfig">应用配置</el-button>
      </el-form>
    </div>
  </div>
</template>

<style scoped>
.ds-panel { height: 100%; overflow: auto; padding: 10px 12px; }
.ds-ov-title { font-size: 13px; font-weight: 600; color: #1f2937; }
.ds-ov-tip { font-size: 11px; color: #94a3b8; margin: 4px 0 10px; }
.ds-card {
  border: 1px solid #e5e7eb; border-radius: 8px; padding: 10px 12px; margin-bottom: 8px;
  cursor: pointer; background: #fff; transition: all 0.12s;
}
.ds-card:hover { border-color: #409eff; box-shadow: 0 1px 4px rgba(64, 158, 255, 0.15); }
.ds-card-name { font-size: 12px; font-weight: 600; color: #1f2937; }
.ds-card-meta { display: flex; justify-content: space-between; align-items: center; margin-top: 4px; }
.ds-card-type { font-size: 10px; font-weight: 600; }
.ds-card-key { font-size: 10px; color: #94a3b8; font-family: monospace; }
.ds-card-detail { font-size: 11px; color: #94a3b8; margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>
