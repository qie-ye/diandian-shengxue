<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { apiFetch } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const canEdit = computed(() => auth.can('super_admin'))

interface RouteItem {
  reportId: number
  templateCode: string
  channel: string
  snapshotBuilder: string
  status: number
}

const items = ref<RouteItem[]>([])
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const form = ref({ reportId: null as number | null, templateCode: '', channel: 'engine', snapshotBuilder: 'evaluate' })
const builders = ['evaluate', 'sandbox', 'multi', 'diagnosis']

async function loadList() {
  loading.value = true
  try {
    items.value = await apiFetch<RouteItem[]>('/api/admin/route-config/list')
  } catch (e: any) {
    ElMessage.error(e?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

function openAdd() {
  form.value = { reportId: null, templateCode: '', channel: 'engine', snapshotBuilder: 'evaluate' }
  dialogVisible.value = true
}

function openEdit(r: RouteItem) {
  form.value = { reportId: r.reportId, templateCode: r.templateCode, channel: r.channel, snapshotBuilder: r.snapshotBuilder }
  dialogVisible.value = true
}

async function save() {
  if (!form.value.reportId || !form.value.templateCode) {
    ElMessage.warning('reportId 与 templateCode 必填')
    return
  }
  saving.value = true
  try {
    await apiFetch('/api/admin/route-config/save', { method: 'POST', body: form.value })
    ElMessage.success('保存成功')
    dialogVisible.value = false
    await loadList()
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(r: RouteItem) {
  try {
    await ElMessageBox.confirm(`确认删除 reportId=${r.reportId}（${r.templateCode}）的切流配置？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await apiFetch(`/api/admin/route-config/delete?reportId=${r.reportId}`, { method: 'POST' })
    ElMessage.success('已删除')
    await loadList()
  } catch (e: any) {
    ElMessage.error(e?.message || '删除失败')
  }
}

onMounted(loadList)
</script>

<template>
  <div class="route-page">
    <div class="route-header">
      <div>
        <div class="r-title">切流配置</div>
        <div class="r-sub">reportId → templateCode → channel → snapshotBuilder（写时校验，服务端拦截非法值）</div>
      </div>
      <el-button type="primary" :disabled="!canEdit" @click="openAdd">
        <el-icon><Plus /></el-icon> 新增
      </el-button>
    </div>

    <el-table :data="items" v-loading="loading" size="small">
      <el-table-column prop="reportId" label="reportId" width="100" />
      <el-table-column prop="templateCode" label="模板" min-width="180" />
      <el-table-column prop="channel" label="通道" width="110">
        <template #default="{ row }">
          <el-tag :type="row.channel === 'engine' ? 'success' : 'info'" size="small">{{ row.channel }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="snapshotBuilder" label="快照构造器" width="150">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ row.snapshotBuilder }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150">
        <template #default="{ row }">
          <el-button size="small" text type="primary" :disabled="!canEdit" @click="openEdit(row)">编辑</el-button>
          <el-button size="small" text type="danger" :disabled="!canEdit" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="form.reportId ? '编辑切流配置' : '新增切流配置'" width="480px">
      <el-form label-width="140px">
        <el-form-item label="reportId" required>
          <el-input-number v-model="form.reportId" :min="1" style="width: 100%" />
        </el-form-item>
        <el-form-item label="templateCode" required>
          <el-input v-model="form.templateCode" placeholder="如 shengxue_A2" />
        </el-form-item>
        <el-form-item label="channel">
          <el-radio-group v-model="form.channel">
            <el-radio value="engine">engine</el-radio>
            <el-radio value="legacy">legacy</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="snapshotBuilder">
          <el-select v-model="form.snapshotBuilder" style="width: 100%">
            <el-option v-for="b in builders" :key="b" :value="b" :label="b" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.route-page {
  padding: 16px 20px;
  background: #fff;
  border-radius: 8px;
  height: 100%;
  overflow: auto;
}
.route-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}
.r-title {
  font-size: 18px;
  font-weight: 700;
}
.r-sub {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 4px;
}
</style>
