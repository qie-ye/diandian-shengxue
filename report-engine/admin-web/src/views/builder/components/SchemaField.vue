<script setup lang="ts">
/**
 * SchemaField — Schema 驱动的递归属性控件（T12 / TASK-P1B 补齐）。
 *
 * 覆盖 Schema 规范 §5.1 propsSchema 方言全类型：
 *   string→input（maxLength 计数 + pattern 校验）、enum→select（enumNames）、
 *   boolean→switch、number→input-number（min/max）、
 *   array→dynamic-items（items 递归）、object→嵌套表单（properties 递归，深度 ≤3）。
 * 校验映射（§5.1 + P1B 卡"required/maxLength/pattern 映射校验"）：required/minLength/maxLength/pattern/min/max。
 *
 * 提交语义：update:modelValue 只更新父级本地表单状态；change 才触发父级写回画布
 * （对齐旧实现 string→@change 落盘，避免逐键写 data-* 属性）。
 */
import { computed } from 'vue'
import { Delete } from '@element-plus/icons-vue'

const props = defineProps<{
  schema: Record<string, any>
  modelValue: any
  depth?: number
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', v: any): void
  (e: 'change'): void
}>()

/** 深度上限（Schema §5.2：嵌套深度 >3 非法；方言已在服务端校验，前端仅防御性截断） */
const MAX_DEPTH = 3

const type = computed(() => (props.schema?.type || 'string') as string)
const isDeep = computed(() => (props.depth || 0) >= MAX_DEPTH)

/** 由 schema 生成该字段默认值（对齐 defaultProps 语义） */
function defaultValueOf(schema: Record<string, any>): any {
  const t = schema?.type || 'string'
  if (schema?.default !== undefined) return schema.default
  if (t === 'enum') return schema.enum?.[0]
  if (t === 'boolean') return false
  if (t === 'number') return 0
  if (t === 'array') return []
  if (t === 'object') {
    const o: Record<string, any> = {}
    for (const k of Object.keys(schema?.properties || {})) o[k] = defaultValueOf(schema.properties[k])
    return o
  }
  return ''
}

/** 仅更新本地表单状态（父级 v-model） */
function setValue(v: any) {
  emit('update:modelValue', v)
}

/** 提交（父级写回画布 data-* 属性） */
function commit() {
  emit('change')
}

// ========== 校验（required/minLength/maxLength/pattern/min/max） ==========

const isRequired = computed(() => !!props.schema?.required)
const errorMsg = computed(() => {
  const v = props.modelValue
  if (isRequired.value && (v === undefined || v === null || v === '' || (Array.isArray(v) && v.length === 0))) return '必填'
  if (typeof v === 'string') {
    const minLen = props.schema?.minLength
    const maxLen = props.schema?.maxLength
    if (minLen !== undefined && v.length < minLen) return `至少 ${minLen} 个字符`
    if (maxLen !== undefined && v.length > maxLen) return `最多 ${maxLen} 个字符`
    const pattern = props.schema?.pattern
    if (pattern) {
      try {
        if (!new RegExp(pattern).test(v)) return '格式不符'
      } catch {
        /* 非法 pattern 忽略（服务端方言校验兜底） */
      }
    }
  }
  if (typeof v === 'number') {
    const min = props.schema?.min
    const max = props.schema?.max
    if (min !== undefined && v < min) return `不能小于 ${min}`
    if (max !== undefined && v > max) return `不能大于 ${max}`
  }
  return ''
})

// ========== array → dynamic-items ==========

const itemsSchema = computed(() => props.schema?.items || { type: 'string' })
const items = computed(() => (Array.isArray(props.modelValue) ? props.modelValue : []))

function addItem() {
  setValue([...items.value, defaultValueOf(itemsSchema.value)])
  commit()
}

function removeItem(index: number) {
  const next = [...items.value]
  next.splice(index, 1)
  setValue(next)
  commit()
}

/** 数组项本地更新（不写画布；写回由子级 change 链触发） */
function updateItem(index: number, v: any) {
  const next = [...items.value]
  next[index] = v
  setValue(next)
}

// ========== object → 嵌套表单 ==========

const propEntries = computed(() => {
  const p = props.schema?.properties || {}
  return Object.keys(p).map((k) => ({ key: k, schema: p[k] }))
})

/** 对象字段本地更新（不写画布；写回由子级 change 链触发） */
function updateProp(key: string, v: any) {
  const o: Record<string, any> = { ...((props.modelValue as any) || {}) }
  if (v === undefined || v === null || v === '') delete o[key]
  else o[key] = v
  setValue(o)
}

const maxLen = computed(() => props.schema?.maxLength as number | undefined)
</script>

<template>
  <div class="sf">
    <!-- string -->
    <el-input
      v-if="type === 'string'"
      :model-value="String(modelValue ?? '')"
      size="small"
      :maxlength="maxLen"
      :show-word-limit="maxLen !== undefined"
      @update:model-value="setValue"
      @change="commit"
    />

    <!-- enum -->
    <el-select
      v-else-if="type === 'enum'"
      :model-value="modelValue"
      size="small"
      style="width: 100%"
      clearable
      @update:model-value="setValue"
      @change="commit"
    >
      <el-option
        v-for="(opt, i) in schema?.enum || []"
        :key="String(opt)"
        :label="(schema?.enumNames?.[i]) || String(opt)"
        :value="opt"
      />
    </el-select>

    <!-- boolean -->
    <el-switch v-else-if="type === 'boolean'" :model-value="!!modelValue" size="small" @update:model-value="setValue" @change="commit" />

    <!-- number -->
    <el-input-number
      v-else-if="type === 'number'"
      :model-value="modelValue"
      size="small"
      controls-position="right"
      style="width: 100%"
      :min="schema?.min"
      :max="schema?.max"
      @update:model-value="setValue"
      @change="commit"
    />

    <!-- array → dynamic-items（items 递归） -->
    <div v-else-if="type === 'array' && !isDeep" class="sf-array">
      <div v-for="(item, i) in items" :key="i" class="sf-array__row">
        <SchemaField
          :schema="itemsSchema"
          :model-value="item"
          :depth="(depth || 0) + 1"
          class="sf-array__control"
          @update:model-value="(v: any) => updateItem(i, v)"
          @change="commit"
        />
        <el-button size="small" text type="danger" :icon="Delete" class="sf-array__del" @click="removeItem(i)" />
      </div>
      <el-button size="small" text type="primary" class="sf-array__add" @click="addItem">+ 添加一项</el-button>
    </div>
    <div v-else-if="type === 'array' && isDeep" class="sf--too-deep">嵌套层级过深，无法编辑</div>

    <!-- object → 嵌套表单（properties 递归，深度 ≤3） -->
    <div v-else-if="type === 'object' && !isDeep" class="sf-object">
      <div v-for="e in propEntries" :key="e.key" class="sf-object__field">
        <label class="sf-object__label">{{ e.schema?.title || e.key }}<span v-if="e.schema?.required" class="sf-object__req">*</span></label>
        <SchemaField
          :schema="e.schema"
          :model-value="(modelValue as any)?.[e.key]"
          :depth="(depth || 0) + 1"
          @update:model-value="(v: any) => updateProp(e.key, v)"
          @change="commit"
        />
      </div>
      <div v-if="propEntries.length === 0" class="sf--muted">无子字段</div>
    </div>
    <div v-else-if="type === 'object' && isDeep" class="sf--too-deep">嵌套层级过深，无法编辑</div>

    <!-- 未知类型兜底 -->
    <el-input v-else :model-value="modelValue === undefined || modelValue === null ? '' : String(modelValue)" size="small" @update:model-value="setValue" @change="commit" />

    <!-- 行内校验错误提示 -->
    <div v-if="errorMsg" class="sf__error">{{ errorMsg }}</div>
  </div>
</template>

<style scoped>
.sf__error {
  margin-top: 2px;
  font-size: 11px;
  color: var(--el-color-danger);
  line-height: 1.4;
}
.sf--muted {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  padding: 4px 0;
}
.sf--too-deep {
  font-size: 11px;
  color: var(--el-text-color-placeholder);
  padding: 2px 0;
}
.sf-array__row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 6px;
}
.sf-array__control {
  flex: 1;
  min-width: 0;
}
.sf-array__add {
  padding: 0;
}
.sf-object {
  border-left: 2px solid var(--el-border-color-lighter);
  padding-left: 8px;
}
.sf-object__field {
  margin-bottom: 8px;
}
.sf-object__label {
  display: block;
  font-size: 12px;
  color: var(--el-text-color-regular);
  margin-bottom: 4px;
}
.sf-object__req {
  color: var(--el-color-danger);
  margin-left: 2px;
}
</style>
