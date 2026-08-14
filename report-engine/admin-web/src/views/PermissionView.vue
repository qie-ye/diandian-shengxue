<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { apiFetch } from '@/api/http'

interface PermRule {
  id: number
  perm_code: string
  perm_name: string
  required_role: string
  updated_by: string
  updated_at: string
}

const rules = ref<PermRule[]>([])
const loading = ref(false)
const saving = ref<string | null>(null)

const roleLabel = (r: string) => ({ super_admin: '超管', admin: '管理员', viewer: '查看者' }[r] || r)

async function load() {
  loading.value = true
  try {
    rules.value = await apiFetch<PermRule[]>('/api/admin/system/permissions')
  } catch (e: any) {
    ElMessage.error(e?.message || '加载权限规则失败')
  } finally {
    loading.value = false
  }
}

async function updateRole(r: PermRule, newRole: string) {
  saving.value = r.perm_code
  try {
    await apiFetch('/api/admin/system/permissions/update', {
      method: 'POST',
      body: { permCode: r.perm_code, requiredRole: newRole },
    })
    ElMessage.success(`「${r.perm_name}」已改为 ${roleLabel(newRole)}`)
    r.required_role = newRole
    r.updated_by = '当前操作人'
  } catch (e: any) {
    ElMessage.error(e?.message || '更新失败')
  } finally {
    saving.value = null
  }
}

// 按权限域分组
function groupOf(code: string): string {
  const prefix = code.split('.')[0]
  const map: Record<string, string> = {
    prompt: '提示词管理',
    template: '模板管理',
    config: '运营配置',
    route: '切流配置',
    stats: '运营看板',
    logs: '操作日志',
    playground: '试渲染',
    user: '用户管理',
    perm: '权限配置',
  }
  return map[prefix] || '其他'
}

const grouped = ref<Record<string, PermRule[]>>({})

onMounted(async () => {
  await load()
  const g: Record<string, PermRule[]> = {}
  for (const r of rules.value) {
    const grp = groupOf(r.perm_code)
    if (!g[grp]) g[grp] = []
    g[grp].push(r)
  }
  grouped.value = g
})
</script>

<template>
  <div class="perm-page">
    <div class="perm-header">
      <div>
        <div class="p-title">权限配置</div>
        <div class="p-sub">操作级权限点 → 所需角色（修改后即时生效；超管才可改）</div>
      </div>
      <el-button size="small" @click="load">刷新</el-button>
    </div>

    <div class="perm-tip">
      <el-icon><InfoFilled /></el-icon>
      角色层级：超管 ⊃ 管理员 ⊃ 查看者。某权限点设为"管理员"时，超管和管理员都能操作，查看者不能。
    </div>

    <div v-for="(items, grp) in grouped" :key="grp" class="perm-group">
      <div class="pg-title">{{ grp }}</div>
      <el-table :data="items" size="small" v-loading="loading">
        <el-table-column prop="perm_name" label="权限点" min-width="200" />
        <el-table-column prop="perm_code" label="编码" width="170">
          <template #default="{ row }">
            <span class="perm-code">{{ row.perm_code }}</span>
          </template>
        </el-table-column>
        <el-table-column label="所需角色" width="200">
          <template #default="{ row }">
            <el-select
              v-model="row.required_role"
              size="small"
              :loading="saving === row.perm_code"
              @change="updateRole(row, $event)"
            >
              <el-option value="super_admin" label="超管" />
              <el-option value="admin" label="管理员" />
              <el-option value="viewer" label="查看者" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column prop="updated_at" label="更新时间" width="170" />
      </el-table>
    </div>
  </div>
</template>

<style scoped>
.perm-page {
  padding: 16px 20px;
  background: #fff;
  border-radius: 8px;
  height: 100%;
  overflow: auto;
}
.perm-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 12px;
}
.p-title {
  font-size: 18px;
  font-weight: 700;
}
.p-sub {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 4px;
}
.perm-tip {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #3b6fd4;
  background: #eff6ff;
  border: 1px solid #bfdbfe;
  border-radius: 6px;
  padding: 8px 12px;
  margin-bottom: 16px;
}
.perm-group {
  margin-bottom: 20px;
}
.pg-title {
  font-size: 14px;
  font-weight: 700;
  color: #1f2937;
  margin-bottom: 8px;
  padding-left: 8px;
  border-left: 4px solid #409eff;
}
.perm-code {
  font-family: monospace;
  font-size: 12px;
  color: #64748b;
}
</style>
