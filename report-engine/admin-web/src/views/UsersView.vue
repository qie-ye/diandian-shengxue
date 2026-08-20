<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { apiFetch } from '@/api/http'

interface UserItem {
  id: number
  username: string
  displayName: string
  role: string
  enabled: boolean
  createdAt: string
  updatedAt: string
}

const users = ref<UserItem[]>([])
const loading = ref(false)
const dialogVisible = ref(false)
const editing = ref<UserItem | null>(null)
const form = ref({ username: '', password: '', displayName: '', role: 'admin', enabled: true })
const resetDialog = ref(false)
const resetTarget = ref<UserItem | null>(null)
const resetPassword = ref('')
// 分页 + 搜索状态
const page = ref(1)
const size = ref(50)
const total = ref(0)
const keyword = ref('')
const roleFilter = ref('')
let reqSeq = 0

const roleLabel = (r: string) => ({ super_admin: '超管', admin: '管理员', viewer: '查看者' }[r] || r)
const roleType = (r: string): 'danger' | 'primary' | 'info' =>
  r === 'super_admin' ? 'danger' : r === 'admin' ? 'primary' : 'info'

async function load() {
  const seq = ++reqSeq
  loading.value = true
  try {
    const q = new URLSearchParams()
    q.set('page', String(page.value - 1))
    q.set('size', String(size.value))
    if (keyword.value) q.set('keyword', keyword.value)
    if (roleFilter.value) q.set('role', roleFilter.value)
    const res = await apiFetch<{ content: UserItem[]; total: number }>(`/api/admin/system/users?${q.toString()}`)
    if (seq !== reqSeq) return
    users.value = res.content
    total.value = res.total
  } catch (e: any) {
    if (seq !== reqSeq) return
    ElMessage.error(e?.message || '加载用户失败')
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

function search() {
  page.value = 1 // 筛选变化回第一页
  load()
}

function handlePageChange() {
  load()
}
function handleSizeChange() {
  page.value = 1 // size 变化回第一页
  load()
}

function openAdd() {
  editing.value = null
  form.value = { username: '', password: '', displayName: '', role: 'admin', enabled: true }
  dialogVisible.value = true
}

function openEdit(u: UserItem) {
  editing.value = u
  form.value = { username: u.username, password: '', displayName: u.displayName, role: u.role, enabled: u.enabled }
  dialogVisible.value = true
}

async function save() {
  if (!editing.value) {
    // 新增
    if (!form.value.username || !form.value.password) {
      ElMessage.warning('用户名和密码必填')
      return
    }
    try {
      await apiFetch('/api/admin/system/users', { method: 'POST', body: form.value })
      ElMessage.success('用户已创建')
      dialogVisible.value = false
      await load()
    } catch (e: any) {
      ElMessage.error(e?.message || '创建失败')
    }
  } else {
    // 编辑
    try {
      await apiFetch(`/api/admin/system/users/${editing.value.id}/update`, {
        method: 'POST',
        body: { displayName: form.value.displayName, role: form.value.role, enabled: form.value.enabled },
      })
      ElMessage.success('已更新')
      dialogVisible.value = false
      await load()
    } catch (e: any) {
      ElMessage.error(e?.message || '更新失败')
    }
  }
}

function openReset(u: UserItem) {
  resetTarget.value = u
  resetPassword.value = ''
  resetDialog.value = true
}

async function doReset() {
  if (!resetPassword.value || resetPassword.value.length < 6) {
    ElMessage.warning('新密码至少 6 位')
    return
  }
  try {
    await apiFetch(`/api/admin/system/users/${resetTarget.value!.id}/reset-password`, {
      method: 'POST',
      body: { password: resetPassword.value },
    })
    ElMessage.success('密码已重置')
    resetDialog.value = false
  } catch (e: any) {
    ElMessage.error(e?.message || '重置失败')
  }
}

async function remove(u: UserItem) {
  try {
    await ElMessageBox.confirm(`确认删除用户「${u.displayName || u.username}」？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await apiFetch(`/api/admin/system/users/${u.id}/delete`, { method: 'POST' })
    ElMessage.success('已删除')
    // 删除后页码回退：若当前页只剩这一条且不在第一页，回退一页避免永久空页
    if (users.value.length === 1 && page.value > 1) {
      page.value--
    }
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '删除失败')
  }
}

onMounted(load)
</script>

<template>
  <div class="users-page">
    <div class="users-header">
      <div>
        <div class="u-title">用户管理</div>
        <div class="u-sub">管理端登录账号（角色：超管/管理员/查看者）</div>
      </div>
      <el-button type="primary" @click="openAdd">
        <el-icon><Plus /></el-icon> 新增用户
      </el-button>
    </div>

    <div class="users-filter">
      <el-input v-model="keyword" placeholder="用户名 / 显示名（模糊）" clearable style="width: 220px" @keyup.enter="search" />
      <el-select v-model="roleFilter" placeholder="角色" clearable style="width: 150px" @change="search">
        <el-option value="super_admin" label="超管" />
        <el-option value="admin" label="管理员" />
        <el-option value="viewer" label="查看者" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="load">刷新</el-button>
    </div>

    <el-table :data="users" v-loading="loading" size="small" max-height="560">
      <el-table-column prop="username" label="用户名" width="140" />
      <el-table-column prop="displayName" label="显示名" width="140" />
      <el-table-column label="角色" width="110">
        <template #default="{ row }">
          <el-tag :type="roleType(row.role)" size="small">{{ roleLabel(row.role) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="创建时间" width="170" />
      <el-table-column label="操作" min-width="220">
        <template #default="{ row }">
          <el-button size="small" text type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button size="small" text type="warning" @click="openReset(row)">重置密码</el-button>
          <el-button size="small" text type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div class="pager-bar">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        :page-sizes="[20, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </div>

    <!-- 新增/编辑 -->
    <el-dialog v-model="dialogVisible" :title="editing ? '编辑用户' : '新增用户'" width="440px">
      <el-form label-width="100px">
        <el-form-item label="用户名" required>
          <el-input v-model="form.username" :disabled="!!editing" placeholder="登录用户名" />
        </el-form-item>
        <el-form-item v-if="!editing" label="密码" required>
          <el-input v-model="form.password" type="password" placeholder="至少 6 位" show-password />
        </el-form-item>
        <el-form-item label="显示名">
          <el-input v-model="form.displayName" placeholder="如：运营张三" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.role" style="width: 100%">
            <el-option value="super_admin" label="超管（全部权限）" />
            <el-option value="admin" label="管理员（可编辑业务内容）" />
            <el-option value="viewer" label="查看者（只读）" />
          </el-select>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码 -->
    <el-dialog v-model="resetDialog" title="重置密码" width="400px">
      <el-form label-width="100px">
        <el-form-item label="用户">
          <span>{{ resetTarget?.displayName || resetTarget?.username }}</span>
        </el-form-item>
        <el-form-item label="新密码" required>
          <el-input v-model="resetPassword" type="password" placeholder="至少 6 位" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resetDialog = false">取消</el-button>
        <el-button type="primary" @click="doReset">重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.users-page {
  padding: 16px 20px;
  background: #fff;
  border-radius: 8px;
  height: 100%;
  overflow: auto;
}
.users-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}
.users-filter {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}
.pager-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
.u-title {
  font-size: 18px;
  font-weight: 700;
}
.u-sub {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 4px;
}
</style>
