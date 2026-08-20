<script setup lang="ts">
/**
 * 模板编排列表页（P1A）— 列表 + 新建向导 + 打开编辑器。
 * 数据源：/api/admin/builder/templates/list（#7）；新建：#6。
 */
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listTemplates, createTemplate, type AtbTemplate } from '@/api/builder'

const router = useRouter()
const rows = ref<AtbTemplate[]>([])
const total = ref(0)
const page = ref(0)
const size = ref(20)
const loading = ref(false)
const category = ref('')
const status = ref<number | undefined>()

const showCreate = ref(false)
const createForm = ref({ templateCode: '', templateName: '', category: 'EVALUATION' })
const creating = ref(false)

const CATEGORIES = [
  { value: 'VOLUNTEER', label: '志愿分析' },
  { value: 'EVALUATION', label: '升学评估' },
  { value: 'DIAGNOSIS', label: '学情诊断' },
  { value: 'SUBJECT', label: '选科沙盘' },
  { value: 'MULTI', label: '多元升学' },
]

const STATUS_LABEL: Record<number, string> = { 0: '未发布', 1: '已发布', 2: '已下线' }

async function load() {
  loading.value = true
  try {
    const r = await listTemplates({ page: page.value, size: size.value, category: category.value || undefined, status: status.value })
    rows.value = r.content
    total.value = r.total
  } finally {
    loading.value = false
  }
}

async function doCreate() {
  if (!createForm.value.templateCode || !createForm.value.templateName) {
    ElMessage.warning('请填写模板编码与名称')
    return
  }
  creating.value = true
  try {
    await createTemplate(createForm.value)
    showCreate.value = false
    ElMessage.success('创建成功')
    // "创建并打开"：创建后直接进入编辑器
    router.push({ path: `/builder/${createForm.value.templateCode}`, query: { name: createForm.value.templateName } })
  } catch (e: any) {
    ElMessage.error(e?.message || '创建失败')
  } finally {
    creating.value = false
  }
}

function open(code: string, name: string) {
  router.push({ path: `/builder/${code}`, query: { name } })
}

onMounted(load)
</script>

<template>
  <div class="atb-list">
    <div class="atb-list__head">
      <el-button type="primary" @click="showCreate = true">新建模板</el-button>
      <div class="atb-list__filters">
        <el-select v-model="category" placeholder="全部分类" clearable style="width: 140px" @change="page = 0; load()">
          <el-option v-for="c in CATEGORIES" :key="c.value" :label="c.label" :value="c.value" />
        </el-select>
        <el-select v-model="status" placeholder="全部状态" clearable style="width: 120px" @change="page = 0; load()">
          <el-option label="未发布" :value="0" />
          <el-option label="已发布" :value="1" />
          <el-option label="已下线" :value="2" />
        </el-select>
        <el-button @click="page = 0; load()">刷新</el-button>
      </div>
    </div>

    <el-table :data="rows" v-loading="loading" @row-dblclick="(r: any) => open(r.templateCode, r.templateName)">
      <el-table-column prop="templateCode" label="模板编码" min-width="160" />
      <el-table-column prop="templateName" label="模板名称" min-width="180" />
      <el-table-column label="分类" width="110">
        <template #default="{ row }">{{ CATEGORIES.find((c) => c.value === row.category)?.label || row.category }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : row.status === 2 ? 'info' : 'warning'" size="small">
            {{ STATUS_LABEL[row.status] }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="version" label="版本" width="90" />
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button size="small" type="primary" link @click="open(row.templateCode, row.templateName)">打开编辑器</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="page"
      :page-size="size"
      :total="total"
      layout="total, prev, pager, next"
      style="margin-top: 12px; justify-content: flex-end"
      @current-change="load"
    />

    <!-- 新建向导 -->
    <el-dialog v-model="showCreate" title="新建模板" width="460px">
      <el-form label-width="90px">
        <el-form-item label="模板编码" required>
          <el-input v-model="createForm.templateCode" placeholder="小写字母数字下划线，如 atb_zy_demo_001" />
        </el-form-item>
        <el-form-item label="模板名称" required>
          <el-input v-model="createForm.templateName" placeholder="模板中文名" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="createForm.category" style="width: 100%">
            <el-option v-for="c in CATEGORIES" :key="c.value" :label="c.label" :value="c.value" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showCreate = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="doCreate">创建并打开</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.atb-list {
  padding: 16px;
}
.atb-list__head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.atb-list__filters {
  display: flex;
  gap: 8px;
}
</style>
