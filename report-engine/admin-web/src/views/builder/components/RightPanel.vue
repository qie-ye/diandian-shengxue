<script setup lang="ts">
/**
 * P1B 右侧面板 — Schema 驱动属性面板 + 数据绑定面板 + 样式槽位。
 *
 * 控件映射（Schema 规范 §5.3）：string→input / enum→select / boolean→switch /
 * number→input-number / array→dynamic-items。
 * dataSource 三态（§6.2）：static 值编辑 / context 路径输入 / agent 下拉+path（outputKeys 提示）。
 * 变更写回 GrapesJS 选中节点的 data-atb-props / data-atb-ds / data-atb-style 属性。
 */
import { ref, watch, computed } from 'vue'
import type { ComponentContract, AgentInfo } from '@/api/builder'
import SchemaField from './SchemaField.vue'

const props = defineProps<{
  editor: any
  selectedId: string | null
  contract: ComponentContract | null
  agents: AgentInfo[]
}>()

const emit = defineEmits<{
  (e: 'changed'): void
  // T12 / P1B：agent 下拉展开时通知父级重新拉 3.4，新建智能体无刷新可见
  (e: 'refresh-agents'): void
}>()

// ========== 表单状态（从选中节点 data-* 属性反解） ==========

const formProps = ref<Record<string, any>>({})
const dataSource = ref<Record<string, any>>({ type: 'none' })
const formStyle = ref<Record<string, any>>({})

/** 反解选中节点属性 → 表单状态 */
function loadFromNode() {
  formProps.value = {}
  dataSource.value = { type: 'none' }
  formStyle.value = {}
  if (!props.editor || !props.selectedId) return
  const node = props.editor.getSelected()
  if (!node) return
  const attrs = node.get('attributes') || {}
  try {
    if (attrs['data-atb-props']) formProps.value = JSON.parse(attrs['data-atb-props'])
  } catch { /* 忽略 */ }
  try {
    if (attrs['data-atb-ds']) dataSource.value = JSON.parse(attrs['data-atb-ds'])
  } catch { /* 忽略 */ }
  try {
    if (attrs['data-atb-style']) formStyle.value = JSON.parse(attrs['data-atb-style'])
  } catch { /* 忽略 */ }
}

watch(() => props.selectedId, loadFromNode, { immediate: true })

// ========== 写回 ==========

function writeAttr(key: string, value: unknown) {
  const node = props.editor?.getSelected()
  if (!node) return
  const attrs = { ...(node.get('attributes') || {}) }
  if (value === undefined || value === null) {
    delete attrs[key]
  } else {
    attrs[key] = JSON.stringify(value)
  }
  node.setAttributes(attrs)
  emit('changed')
}

function onPropsChange() {
  writeAttr('data-atb-props', formProps.value)
}

function onDataSourceChange() {
  if (dataSource.value.type === 'none') {
    writeAttr('data-atb-ds', undefined)
  } else {
    writeAttr('data-atb-ds', dataSource.value)
  }
}

function onStyleChange() {
  writeAttr('data-atb-style', formStyle.value)
}

// ========== propsSchema 控件解析 ==========

function schemaOf(key: string): any {
  return props.contract?.propsSchema?.properties?.[key] || {}
}

/** 字段必填判定：字段级 required:true，或 propsSchema 根 required[] 数组包含该键（§4.2/§5.1 两种写法兼容） */
function isFieldRequired(key: string): boolean {
  const s = schemaOf(key)
  if (s?.required === true) return true
  const root = props.contract?.propsSchema as any
  return Array.isArray(root?.required) && root.required.includes(key)
}

function propKeys(): string[] {
  const p = props.contract?.propsSchema?.properties
  return p ? Object.keys(p) : []
}

function styleKeys(): string[] {
  const p = props.contract?.styleSchema?.properties
  return p ? Object.keys(p) : []
}

// ========== Agent path 提示 ==========

const agentOutputKeys = computed(() => {
  const code = dataSource.value.agentCode as string
  const agent = props.agents.find((a) => a.agentCode === code)
  return agent?.outputKeys || []
})
</script>

<template>
  <div class="atb-right">
    <template v-if="!contract">
      <div class="atb-right__empty">选择画布中的组件查看属性</div>
    </template>
    <template v-else>
      <div class="atb-right__title">{{ contract.name }}<span class="atb-right__code">{{ contract.componentCode }}</span></div>

      <!-- 属性面板（propsSchema 驱动，T12：SchemaField 递归控件 + 校验映射） -->
      <div class="atb-right__section">
        <div class="atb-right__section-title">属性</div>
        <div v-for="k in propKeys()" :key="k" class="atb-field">
          <label class="atb-field__label">
            {{ schemaOf(k).title || k }}<span v-if="isFieldRequired(k)" class="atb-field__req">*</span>
          </label>
          <SchemaField :schema="schemaOf(k)" v-model="formProps[k]" @change="onPropsChange" />
        </div>
      </div>

      <!-- 数据绑定面板（dataSource 三态） -->
      <div class="atb-right__section">
        <div class="atb-right__section-title">数据绑定</div>
        <div class="atb-field">
          <label class="atb-field__label">绑定方式</label>
          <el-select v-model="dataSource.type" size="small" style="width: 100%" @change="onDataSourceChange">
            <el-option label="无（静态组件）" value="none" />
            <el-option label="静态值" value="static" />
            <el-option label="上下文路径" value="context" />
            <el-option label="智能体输出" value="agent" />
          </el-select>
        </div>

        <template v-if="dataSource.type === 'static'">
          <div class="atb-field">
            <label class="atb-field__label">静态值</label>
            <el-input v-model="dataSource.value" size="small" @change="onDataSourceChange" />
          </div>
        </template>

        <template v-if="dataSource.type === 'context'">
          <div class="atb-field">
            <label class="atb-field__label">路径</label>
            <el-input v-model="dataSource.path" size="small" placeholder="如 student.name" @change="onDataSourceChange" />
          </div>
          <div class="atb-field__hint">context 绑定 V1 不强校验，上线前请人工核对</div>
        </template>

        <template v-if="dataSource.type === 'agent'">
          <div class="atb-field">
            <label class="atb-field__label">智能体</label>
            <el-select
              v-model="dataSource.agentCode"
              size="small"
              style="width: 100%"
              filterable
              @change="onDataSourceChange"
              @visible-change="(v: boolean) => { if (v) emit('refresh-agents') }"
            >
              <el-option
                v-for="a in agents"
                :key="a.agentCode"
                :label="`${a.agentName} (${a.agentCode})`"
                :value="a.agentCode"
              />
            </el-select>
          </div>
          <div class="atb-field" v-if="agentOutputKeys.length > 0">
            <label class="atb-field__label">输出字段（path）</label>
            <el-select
              v-model="dataSource.path"
              size="small"
              clearable
              style="width: 100%"
              @change="onDataSourceChange"
              @visible-change="(v: boolean) => { if (v) emit('refresh-agents') }"
            >
              <el-option label="（整包输出）" value="" />
              <el-option v-for="k in agentOutputKeys" :key="k" :label="k" :value="k" />
            </el-select>
          </div>
          <div class="atb-field__hint">outputKey 恒等于 agentCode（编排器零改动约定）</div>
        </template>
      </div>

      <!-- 样式槽位（styleSchema 三槽位） -->
      <div class="atb-right__section" v-if="styleKeys().length > 0">
        <div class="atb-right__section-title">样式</div>
        <div v-for="k in styleKeys()" :key="k" class="atb-field">
          <label class="atb-field__label">{{ k }}</label>
          <el-select
            v-model="formStyle[k]"
            size="small"
            style="width: 100%"
            @change="onStyleChange"
          >
            <el-option
              v-for="opt in props.contract?.styleSchema?.properties?.[k]?.enum || []"
              :key="String(opt)"
              :label="String(opt)"
              :value="opt"
            />
          </el-select>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.atb-right {
  width: 300px;
  border-left: 1px solid var(--el-border-color-light);
  padding: 12px;
  overflow-y: auto;
  flex-shrink: 0;
}
.atb-right__empty {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  padding: 20px 8px;
}
.atb-right__title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.atb-right__code {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  font-weight: 400;
}
.atb-right__section {
  margin-bottom: 16px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  padding-bottom: 12px;
}
.atb-right__section-title {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 8px;
}
.atb-field {
  margin-bottom: 8px;
}
.atb-field__label {
  display: block;
  font-size: 12px;
  margin-bottom: 4px;
  color: var(--el-text-color-regular);
}
.atb-field__req {
  color: var(--el-color-danger);
  margin-left: 2px;
}
.atb-field__hint {
  font-size: 11px;
  color: var(--el-text-color-placeholder);
  margin-top: 2px;
}
</style>
