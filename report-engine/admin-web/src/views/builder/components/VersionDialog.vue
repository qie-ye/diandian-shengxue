<script setup lang="ts">
/**
 * 版本时间线（P1C，API 3.5/#12/#13）— 版本列表（smoke 四态）+ 一键回滚（最近 PASS/WARN，无则置灰）。
 */
import { ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listTemplateVersions, rollbackTemplate, type AtbTemplateVersion } from '@/api/builder'

const props = defineProps<{
  open: boolean
  templateCode: string
  currentVersion: string
}>()

const emit = defineEmits<{ (e: 'close'): void; (e: 'changed'): void }>()

const versions = ref<AtbTemplateVersion[]>([])
const loading = ref(false)
const rollingBack = ref(false)

const SMOKE_MAP: Record<string, { label: string; type: 'info' | 'success' | 'warning' | 'danger' }> = {
  NOT_RUN: { label: '未验证', type: 'info' },
  RUNNING: { label: '验证中', type: 'info' },
  PASS: { label: '已验证', type: 'success' },
  WARN: { label: '警告', type: 'warning' },
  FAIL: { label: '验证失败', type: 'danger' },
}

watch(
  () => props.open,
  async (open) => {
    if (!open) return
    loading.value = true
    try {
      versions.value = await listTemplateVersions(props.templateCode)
    } finally {
      loading.value = false
    }
  },
)

async function doRollback() {
  try {
    await ElMessageBox.confirm(
      '一键回滚：以最近一个 PASS/WARN 版本内容发布为新版本（旧版本保留）',
      '确认回滚',
      { confirmButtonText: '回滚', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  rollingBack.value = true
  try {
    // 不传 targetVersion = 服务端选最近 PASS/WARN；11006 时前端置灰已拦，此处兜底
    await rollbackTemplate({ templateCode: props.templateCode })
    ElMessage.success('回滚完成，新版本已发布并自动冒烟')
    emit('changed')
    emit('close')
  } catch (e: any) {
    ElMessage.error(e?.message || '回滚失败')
  } finally {
    rollingBack.value = false
  }
}

function close() {
  emit('close')
}
</script>

<template>
  <el-dialog :model-value="open" title="版本时间线" width="720px" @close="close" @update:model-value="close">
    <div v-loading="loading" class="ver-list">
      <el-empty v-if="!loading && versions.length === 0" description="暂无版本" />
      <div v-for="v in versions" :key="v.id" class="ver-item">
        <div class="ver-item__left">
          <span class="ver-item__version">{{ v.version }}</span>
          <span v-if="v.version === currentVersion" class="ver-item__current">当前</span>
        </div>
        <el-tag size="small" :type="SMOKE_MAP[v.smokeStatus]?.type || 'info'">
          {{ SMOKE_MAP[v.smokeStatus]?.label || v.smokeStatus }}
        </el-tag>
        <span class="ver-item__time">{{ v.createdAt?.replace('T', ' ')?.slice(0, 19) }}</span>
        <span v-if="v.smokeAt" class="ver-item__time">验证 {{ v.smokeAt?.replace('T', ' ')?.slice(0, 19) }}</span>
      </div>
    </div>
    <template #footer>
      <el-button @click="close">关闭</el-button>
      <el-button
        type="danger"
        :loading="rollingBack"
        :disabled="!versions.some((v) => v.smokeStatus === 'PASS' || v.smokeStatus === 'WARN')"
        @click="doRollback"
      >
        一键回滚（最近已验证版本）
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.ver-list {
  max-height: 50vh;
  overflow-y: auto;
}
.ver-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 6px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  font-size: 13px;
}
.ver-item__left {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 90px;
}
.ver-item__version {
  font-weight: 600;
}
.ver-item__current {
  font-size: 11px;
  color: var(--el-color-primary);
  border: 1px solid var(--el-color-primary);
  border-radius: 4px;
  padding: 0 4px;
}
.ver-item__time {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  margin-left: auto;
}
</style>
