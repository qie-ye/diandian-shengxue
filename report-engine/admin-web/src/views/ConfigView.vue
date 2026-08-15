<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { apiFetch } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const canEdit = computed(() => auth.can('admin'))

/**
 * 运营配置 — 生成时间仪式感（时间调节器）。
 * 后端接口已存在：/api/admin/config/generation-time（GET/PUT/DELETE，Redis 即时生效）。
 * 按模块分组展示每报告调参表。
 */

interface TemplateOverride { overrideMinutes: number | null; reviewOverrideMinutes: number | null }
interface GenTimeConfig {
  enabled: boolean
  sourceMode: string
  defaultMinutes: number
  statsWindowDays: number
  statsMinSeconds: number
  statsMaxSeconds: number
  minSamples: number
  reviewEnabled: boolean
  reviewMinutes: number
  templates: Record<string, Record<string, TemplateOverride>>
}

interface ConfigRow {
  code: string
  level: number
  minutes: number
  reviewMinutes: number
}

const MODULES: Record<string, { label: string; icon: string }> = {
  VOLUNTEER: { label: '志愿分析', icon: 'Aim' },
  EVALUATION: { label: '升学评估', icon: 'TrendCharts' },
  SUBJECT: { label: '选科沙盘', icon: 'Grid' },
  MULTI: { label: '多元升学', icon: 'Compass' },
  XQZD: { label: '学情诊断', icon: 'DataAnalysis' },
}

const config = ref<GenTimeConfig>({
  enabled: true,
  sourceMode: 'MANUAL',
  defaultMinutes: 5,
  statsWindowDays: 7,
  statsMinSeconds: 3,
  statsMaxSeconds: 120,
  minSamples: 5,
  reviewEnabled: false,
  reviewMinutes: 30,
  templates: {},
})

const templates = ref<{ id: number; templateCode: string; templateName: string; category: string }[]>([])
const rows = ref<ConfigRow[]>([])
const loading = ref(false)
const saving = ref(false)
const activeModule = ref('VOLUNTEER')

const moduleList = computed(() => Object.entries(MODULES).map(([code, m]) => ({
  code,
  ...m,
  count: rows.value.filter((r) => categoryOf(r.code) === code).length,
})))

const currentRows = computed(() =>
  rows.value.filter((r) => r.code === '' || categoryOf(r.code) === activeModule.value),
)

/** 模板下拉分组（全模块，新增调参时跨模块可选） */
const templateGroups = computed(() => {
  return Object.entries(MODULES).map(([code, m]) => ({
    label: m.label,
    items: templates.value.filter((t) => t.category === code),
  })).filter((g) => g.items.length > 0)
})

function categoryOf(code: string): string {
  return templates.value.find((t) => t.templateCode === code)?.category || 'OTHER'
}

async function load() {
  loading.value = true
  try {
    const [cfg, tplList] = await Promise.all([
      apiFetch<GenTimeConfig>('/api/admin/config/generation-time'),
      apiFetch<any>('/api/admin/template/list?size=100'),
    ])
    config.value = cfg
    templates.value = (tplList?.content || []).map((t: any) => ({
      id: t.id, templateCode: t.templateCode, templateName: t.templateName, category: t.category,
    }))
    // 解析 templates → rows
    rows.value = []
    for (const [code, byLevel] of Object.entries(cfg.templates || {})) {
      for (const [level, ov] of Object.entries(byLevel)) {
        if (ov?.overrideMinutes != null || ov?.reviewOverrideMinutes != null) {
          rows.value.push({
            code, level: Number(level), minutes: ov?.overrideMinutes ?? 5,
            reviewMinutes: ov?.reviewOverrideMinutes ?? 30,
          })
        }
      }
    }
  } catch (e: any) {
    ElMessage.error(e?.message || '加载配置失败')
  } finally {
    loading.value = false
  }
}

function addRow() {
  rows.value.push({ code: '', level: 1, minutes: 5, reviewMinutes: 30 })
}

function removeRow(r: ConfigRow) {
  const i = rows.value.indexOf(r)
  if (i >= 0) rows.value.splice(i, 1)
}

async function save() {
  saving.value = true
  try {
    // rows → templates map
    const tplMap: Record<string, Record<string, TemplateOverride>> = {}
    for (const r of rows.value) {
      if (!r.code) continue
      if (!tplMap[r.code]) tplMap[r.code] = {}
      tplMap[r.code][String(r.level)] = {
        overrideMinutes: r.minutes,
        reviewOverrideMinutes: r.reviewMinutes,
      }
    }
    const payload = {
      ...config.value,
      templates: tplMap,
    }
    await apiFetch('/api/admin/config/generation-time', { method: 'PUT', body: payload })
    ElMessage.success('配置已保存，即时生效')
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function reset() {
  try {
    await ElMessageBox.confirm('将删除 Redis 覆盖项，恢复 yml 默认配置。确认重置？', '重置配置', { type: 'warning' })
  } catch {
    return
  }
  try {
    await apiFetch('/api/admin/config/generation-time', { method: 'DELETE' })
    ElMessage.success('已重置为默认配置')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '重置失败')
  }
}

onMounted(load)
</script>

<template>
  <div class="cfg-page">
    <div class="cfg-header">
      <div>
        <div class="cfg-title">运营配置 · 生成时间仪式感</div>
        <div class="cfg-sub">报告生成等待时长配置，保存后即时生效（Redis 动态配置 + 审计落库）</div>
      </div>
      <div class="cfg-actions">
        <el-button :disabled="!canEdit" @click="reset">重置为默认</el-button>
        <el-button type="primary" :loading="saving" :disabled="!canEdit" @click="save">保存配置</el-button>
      </div>
    </div>

    <!-- 全局设置 -->
    <el-card shadow="never" class="cfg-card">
      <template #header>全局设置</template>
      <el-form label-width="200px" label-position="left">
        <el-form-item label="启用生成时间仪式感">
          <el-switch v-model="config.enabled" />
          <span class="cfg-hint">关闭 = 完即见（不等待），仍返回参考时长供前端展示</span>
        </el-form-item>
        <el-form-item label="兜底默认分钟">
          <el-input-number v-model="config.defaultMinutes" :min="1" :max="1440" />
          <span class="cfg-hint">未单独配置的报告使用此值（1~1440）</span>
        </el-form-item>
        <el-form-item label="参考时长来源">
          <el-input v-model="config.sourceMode" readonly style="width: 120px" />
          <span class="cfg-hint">MANUAL（人工，本期生效）/ AUTO（统计，M2b 后启用）</span>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 运营审核（生成完成后人工放行） -->
    <el-card shadow="never" class="cfg-card" style="margin-top: 16px">
      <template #header>运营审核（生成完成 → 人工校验放行）</template>
      <el-form label-width="200px" label-position="left">
        <el-form-item label="启用运营审核">
          <el-switch v-model="config.reviewEnabled" />
          <span class="cfg-hint">开 = 生成完成后进入待审核窗口，运营预览放行后用户可见；超时自动放行。进度条按「生成+审核」总时长平滑走</span>
        </el-form-item>
        <el-form-item label="审核等待分钟">
          <el-input-number v-model="config.reviewMinutes" :min="1" :max="1440" />
          <span class="cfg-hint">生成完成后的等待窗口，超时未放行自动展示给用户（1~1440）</span>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 每报告调参 -->
    <el-card shadow="never" class="cfg-card" style="margin-top: 16px">
      <template #header>
        <div class="cfg-table-header">
          <span>每报告调参（等待分钟，按模块分组）</span>
          <el-button size="small" type="primary" plain @click="addRow">
            <el-icon><Plus /></el-icon> 新增调参
          </el-button>
        </div>
      </template>

      <!-- 模块分组导航 -->
      <div class="module-nav">
        <div
          v-for="m in moduleList"
          :key="m.code"
          class="module-tab"
          :class="{ active: m.code === activeModule }"
          @click="activeModule = m.code"
        >
          <el-icon><component :is="m.icon" /></el-icon>
          {{ m.label }}
          <span class="tab-count">{{ m.count }}</span>
        </div>
      </div>

      <el-table :data="currentRows" size="small" v-loading="loading">
        <el-table-column label="模板" min-width="200">
          <template #default="{ row }">
            <el-select v-model="row.code" placeholder="选择模板" filterable>
              <el-option-group
                v-for="grp in templateGroups"
                :key="grp.label"
                :label="grp.label"
              >
                <el-option
                  v-for="t in grp.items"
                  :key="t.templateCode"
                  :label="`${t.templateCode}（${t.templateName}）`"
                  :value="t.templateCode"
                />
              </el-option-group>
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="等级 level" width="120">
          <template #default="{ row }">
            <el-input-number v-model="row.level" :min="1" :max="4" size="small" />
          </template>
        </el-table-column>
        <el-table-column label="overrideMinutes (1~1440)" width="180">
          <template #default="{ row }">
            <el-input-number v-model="row.minutes" :min="1" :max="1440" size="small" />
          </template>
        </el-table-column>
        <el-table-column label="审核等待分钟 (1~1440)" width="180">
          <template #default="{ row }">
            <el-input-number v-model="row.reviewMinutes" :min="1" :max="1440" size="small" />
          </template>
        </el-table-column>
        <el-table-column label="生效" width="200">
          <template #default="{ row }">
            <span class="effect-hint">{{ row.code || '未选模板' }} · level {{ row.level }} → 生成{{ row.minutes }}分 / 审核{{ row.reviewMinutes }}分</span>
          </template>
        </el-table-column>
        <el-table-column width="80">
          <template #default="{ row }">
            <el-button size="small" text type="danger" @click="removeRow(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!currentRows.length && !loading" description="该模块暂无单独配置（走兜底默认分钟）" />
      <div class="cfg-footer-hint">
        每个 (模板, 等级) 单独设生成等待分钟 与 审核等待分钟；保存后即时生效，无需重启
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.cfg-page {
  padding: 16px 20px;
  height: 100%;
  overflow: auto;
}
.cfg-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}
.cfg-title {
  font-size: 18px;
  font-weight: 700;
  color: #1f2937;
}
.cfg-sub {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 4px;
}
.cfg-actions {
  display: flex;
  gap: 8px;
}
.cfg-card {
  border-radius: 8px;
}
.cfg-hint {
  font-size: 12px;
  color: #94a3b8;
  margin-left: 12px;
}
.cfg-table-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  width: 100%;
}
.module-nav {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
.module-tab {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  font-size: 13px;
  color: #64748b;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.15s;
}
.module-tab:hover {
  border-color: #409eff;
  color: #409eff;
}
.module-tab.active {
  background: #eff6ff;
  border-color: #409eff;
  color: #409eff;
  font-weight: 600;
}
.tab-count {
  font-size: 11px;
  background: #f1f5f9;
  border-radius: 8px;
  padding: 1px 6px;
  color: #94a3b8;
}
.module-tab.active .tab-count {
  background: #dbeafe;
  color: #2563eb;
}
.effect-hint {
  font-size: 12px;
  color: #64748b;
  font-family: monospace;
}
.cfg-footer-hint {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 8px;
}
</style>
