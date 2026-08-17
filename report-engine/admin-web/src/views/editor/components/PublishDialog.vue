<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { apiFetch } from '@/api/http'

/**
 * 发布/灰度/取消发布对话框（TASK-2 阶段③，迁移旧编辑器 publishTemplate/doPublish/unpublishTemplate）。
 * - versionGray + agentGray 双滑块
 * - 已发布/灰度/下线状态可取消发布
 */

const props = defineProps<{
  modelValue: boolean
  templateId: number | null
  templateStatus?: number
}>()

const emit = defineEmits<{ (e: 'update:modelValue', v: boolean): void; (e: 'published'): void }>()

const versionGray = ref(100)
const agentGray = ref(0)
const publishing = ref(false)
const unpublishing = ref(false)

const canUnpublish = ref(false)

watch(() => props.modelValue, (v) => {
  if (v) {
    canUnpublish.value = props.templateStatus === 2 || props.templateStatus === 1 || props.templateStatus === 3
  }
})

function cancel() { emit('update:modelValue', false) }

async function publish() {
  if (props.templateId == null) { ElMessage.warning('请先保存模板'); return }
  publishing.value = true
  try {
    await apiFetch('/api/admin/template/publish', {
      method: 'POST',
      body: {
        templateId: props.templateId,
        versionGrayPercent: versionGray.value,
        agentGrayPercent: agentGray.value,
      },
    })
    ElMessage.success('模板发布成功')
    emit('update:modelValue', false)
    emit('published')
  } catch (e: any) {
    ElMessage.error(e?.message || '发布失败')
  } finally {
    publishing.value = false
  }
}

async function unpublish() {
  if (props.templateId == null) return
  unpublishing.value = true
  try {
    await apiFetch(`/api/admin/template/${props.templateId}/unpublish`, { method: 'POST' })
    ElMessage.success('模板已取消发布，回到草稿状态')
    emit('update:modelValue', false)
    emit('published')
  } catch (e: any) {
    ElMessage.error(e?.message || '取消发布失败')
  } finally {
    unpublishing.value = false
  }
}
</script>

<template>
  <el-dialog :model-value="modelValue" title="发布模板" width="480px" @update:model-value="emit('update:modelValue', $event)">
    <el-form label-position="top" size="small">
      <el-form-item label="版本灰度">
        <el-slider v-model="versionGray" :min="0" :max="100" :step="5" show-input />
        <div class="publish-tip">
          100% 灰度 = 全量发布；5% = 仅 5% 用户看到新版本
        </div>
      </el-form-item>
      <el-form-item label="Agent 灰度">
        <el-slider v-model="agentGray" :min="0" :max="100" :step="5" show-input />
        <div class="publish-tip">
          控制 AI Agent 新策略流量的百分比（0 = 不使用 Agent）
        </div>
      </el-form-item>
      <el-form-item v-if="canUnpublish" label="当前已发布/灰度">
        <el-button type="warning" plain size="small" :loading="unpublishing" @click="unpublish">
          取消发布（回到草稿）
        </el-button>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="cancel">取消</el-button>
      <el-button type="primary" :loading="publishing" @click="publish">确认发布</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.publish-tip { font-size: 11px; color: #94a3b8; margin-top: 4px; }
</style>
