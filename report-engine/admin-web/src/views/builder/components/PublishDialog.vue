<script setup lang="ts">
/**
 * 发布对话框（P1C，API 3.5/#11）— 先 publishGate 门禁预检（清单式展示），确认后 publish。
 * 门禁失败（11005）草稿完全不变；发布成功返回新版本 + smokeRunId。
 */
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { publishGate, publishTemplate, type GateResult, type PublishResult } from '@/api/builder'

const props = defineProps<{
  open: boolean
  templateCode: string
  baseVersion: string
  revision: number
}>()

const emit = defineEmits<{ (e: 'close'): void; (e: 'published', r: PublishResult): void }>()

const gate = ref<GateResult | null>(null)
const gateLoading = ref(false)
const publishing = ref(false)
const gateError = ref('')

watch(
  () => props.open,
  async (open) => {
    if (!open) return
    gate.value = null
    gateError.value = ''
    // 无草稿（revision<=0，后端 draft() 未保存时返回 0）：不调门禁接口，直接引导保存
    if (props.revision <= 0) {
      gateError.value = '当前无草稿：画布内容尚未保存。请先点击「保存」生成草稿，再执行发布。'
      return
    }
    gateLoading.value = true
    try {
      gate.value = await publishGate(props.templateCode)
    } catch (e: any) {
      // 无草稿（400 PARAM_INVALID）等门禁无法评估场景 → 引导提示；其余原样展示
      gateError.value =
        e?.message && e.message.includes('无草稿')
          ? '当前无草稿：画布内容尚未保存。请先点击「保存」生成草稿，再执行发布。'
          : e?.message || '门禁预检失败'
    } finally {
      gateLoading.value = false
    }
  },
)

async function confirmPublish() {
  if (!gate.value?.passed) return
  publishing.value = true
  try {
    const r = await publishTemplate({
      templateCode: props.templateCode,
      baseVersion: props.baseVersion,
      revision: props.revision,
    })
    ElMessage.success(`发布成功 v${r.version}（冒烟已触发）`)
    emit('published', r)
    emit('close')
  } catch (e: any) {
    if (e?.code === 11005) {
      // 门禁失败：草稿不变，展示明细
      ElMessage.warning('发布门禁未通过，草稿已保留')
      gate.value = e?.data || gate.value
    } else {
      ElMessage.error(e?.message || '发布失败')
    }
  } finally {
    publishing.value = false
  }
}

function close() {
  emit('close')
}
</script>

<template>
  <el-dialog :model-value="open" title="发布确认" width="560px" @close="close" @update:model-value="close">
    <div v-loading="gateLoading">
      <template v-if="gateError">
        <el-alert :title="gateError" type="error" :closable="false" />
      </template>
      <template v-else-if="gate">
        <div class="publish-meta">
          发布 v{{ props.baseVersion }} → 新版本（草稿 rev {{ props.revision }}）
        </div>
        <!-- 门禁报告清单 -->
        <div class="publish-gate">
          <div
            v-for="(item, i) in gate.items"
            :key="i"
            class="publish-gate__item"
            :class="item.result === 'PASS' ? 'is-pass' : 'is-fail'"
          >
            <span class="publish-gate__type">{{ item.type }}</span>
            <span class="publish-gate__result">{{ item.result }}</span>
            <span class="publish-gate__msg">{{ item.message }}</span>
          </div>
        </div>
        <el-alert
          v-if="!gate.passed"
          title="门禁未通过：草稿完全保留，修正后重新发布"
          type="warning"
          :closable="false"
          style="margin-top: 8px"
        />
      </template>
    </div>
    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button
        type="primary"
        :disabled="!gate?.passed"
        :loading="publishing"
        @click="confirmPublish"
      >
        确认发布
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.publish-meta {
  font-size: 13px;
  color: var(--el-text-color-regular);
  margin-bottom: 10px;
}
.publish-gate__item {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding: 6px 8px;
  border-radius: 6px;
  margin-bottom: 4px;
  font-size: 12px;
}
.publish-gate__item.is-pass {
  background: var(--el-color-success-light-9);
  color: var(--el-color-success);
}
.publish-gate__item.is-fail {
  background: var(--el-color-danger-light-9);
  color: var(--el-color-danger);
}
.publish-gate__type {
  font-weight: 600;
  min-width: 90px;
}
.publish-gate__result {
  font-weight: 600;
  min-width: 36px;
}
.publish-gate__msg {
  color: var(--el-text-color-regular);
}
</style>
