<script setup lang="ts">
/**
 * 预览对话框（P1C，API 3.3）— 无状态优先（当前画布树直传 content）；iframe 直出 HTML；components 降级明细。
 */
import { ref, watch, nextTick } from 'vue'
import { previewTemplate, type RenderResult } from '@/api/builder'
import { gjsToTree } from '../lib/adapter'

const props = defineProps<{
  open: boolean
  editor: any
  templateCode: string
  themeId?: string
}>()

const emit = defineEmits<{ (e: 'close'): void }>()

const loading = ref(false)
const result = ref<RenderResult | null>(null)
const errorMsg = ref('')
const iframeRef = ref<HTMLElement>()

watch(
  () => props.open,
  async (open) => {
    if (!open) return
    loading.value = true
    errorMsg.value = ''
    result.value = null
    try {
      // 无状态预览：当前画布树直传 content（无需先保存）；themeId 决定页面级主题
      const tree = props.editor ? gjsToTree(props.editor, props.themeId || undefined) : undefined
      const r = await previewTemplate({
        content: tree,
        templateCode: tree ? undefined : props.templateCode,
        mockAgent: true,
      })
      result.value = r
      await nextTick()
      if (iframeRef.value) {
        const iframe = iframeRef.value as HTMLIFrameElement
        iframe.srcdoc = r.html
      }
    } catch (e: any) {
      errorMsg.value = e?.message || '预览失败'
    } finally {
      loading.value = false
    }
  },
)

function close() {
  emit('close')
}
</script>

<template>
  <el-dialog :model-value="open" title="预览" width="860px" top="4vh" @close="close" @update:model-value="close">
    <div v-loading="loading" class="preview-body">
      <div v-if="errorMsg" class="preview-error">{{ errorMsg }}</div>
      <iframe v-else-if="result" ref="iframeRef" class="preview-iframe" :srcdoc="result.html" />
      <div v-else class="preview-empty">渲染中...</div>
    </div>
    <!-- 组件明细（降级定位） -->
    <div v-if="result && result.components.length > 0" class="preview-detail">
      <div class="preview-detail__title">组件明细（{{ result.elapsedMs }}ms）</div>
      <el-tag
        v-for="(c, i) in result.components"
        :key="i"
        size="small"
        :type="c.status === 'OK' ? 'success' : c.status === 'DEGRADED' ? 'warning' : 'danger'"
        style="margin: 0 4px 4px 0"
      >
        {{ c.componentCode || 'root' }}:{{ c.status }}
      </el-tag>
    </div>
    <template #footer>
      <el-button @click="close">关闭</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.preview-body {
  height: 62vh;
}
.preview-iframe {
  width: 100%;
  height: 100%;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  background: #fff;
}
.preview-error,
.preview-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  color: var(--el-text-color-secondary);
}
.preview-detail {
  margin-top: 8px;
}
.preview-detail__title {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 6px;
}
</style>
