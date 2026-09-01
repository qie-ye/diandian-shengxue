<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import MonacoEditor from '@/components/MonacoEditor.vue'
import {
  listExpertPackages,
  getExpertPackage,
  saveExpertPackage,
  resetExpertPackage,
  validateExpertPackage,
} from '@/api/expert'
import type { ExpertPackageItem, ExpertPackageDetail } from '@/api/expert'

/**
 * 知识库管理 — 专家知识底座（V1.1）配套。
 * 管理 5 个角色专家包（AG-01~05）：列表状态 + Monaco 编辑 + 三要素校验 + 保存热重载 + 重置内置模板。
 * 内容由业务团队按 V1.1 SOP 填写；保存后无需重启即生效（ExpertPackageService 热重载）。
 */
const packages = ref<ExpertPackageItem[]>([])
const loading = ref(false)
const activeRole = ref('AG-01')
const detail = ref<ExpertPackageDetail | null>(null)
const content = ref('')
const saving = ref(false)
const validating = ref(false)
const warnings = ref<string[]>([])
const showBuiltin = ref(false)
const expanded = ref<Record<string, boolean>>({})
const fileInput = ref<HTMLInputElement>()

const current = computed(() => packages.value.find((p) => p.role === activeRole.value))
const dirty = computed(() => detail.value !== null && content.value !== (detail.value.content || ''))

function toggleAgents(role: string) {
  expanded.value = { ...expanded.value, [role]: !expanded.value[role] }
}

function triggerImport() {
  fileInput.value?.click()
}

/** 示例参考包（仅用于理解格式与测试注入，非业务最终内容；填入编辑器后仍需保存才生效） */
const EXAMPLES: Record<string, string> = {
  'AG-01': `# AG-01 升学规划顾问 · 专家知识子包（示例参考）

> ⚠️ 本内容为格式示例，仅用于理解模板结构与测试注入效果，请替换为您业务团队自己的原则与案例后再保存。

## 一、核心原则

### 原则 1：录取确定性优先
- **适用条件**：当考生有明确专业倾向，且该专业为目标院校王牌专业时
- **执行规则**：将"该校该专业是否为国家级特色/一流学科"作为第一筛选条件，其次才比较院校整体名气
- **例外情况**：若考生家庭明确签署"有名校情结且接受调剂"声明，则校名优先

### 原则 2：冲稳保按概率硬分档
- **适用条件**：数据服务提供 admissionRate（录取概率）时
- **执行规则**：admissionRate<40% 归"冲刺"（仅尝试）、40%~80% 归"稳妥"（核心分析）、>80% 归"保底"（必须保留至少一所）；严禁凭校名声望主观调档
- **例外情况**：无

### 原则 3：经济硬约束一票否决
- **适用条件**：候选含高学费/中外合作办学，且家庭年收入低于该类费用门槛时
- **执行规则**：直接放弃该选项，不纳入最终推荐清单
- **例外情况**：家庭明确确认可承担并留痕

## 二、高价值案例

### 案例 1：看专业内涵，不看校名光环
- **当时场景**：数据服务推荐 A 校（211，稳妥档）与 B 校（双非，保底档）；A 校稳妥专业为新建学科点无硕士点，B 校保底专业为国家级特色
- **我们怎么做的**：放弃 A 校，将 B 校提档至"稳妥"序列
- **为什么这么做**：在稳妥区间内，专业实力比学校 Title 更有长期价值（引用原则 1）
- **可迁移的启示**：同档位优先比专业王牌，而非院校名气

### 案例 2：经济成本一票否决
- **当时场景**：某中外合作院校作冲刺项（概率 38%），年学费 8 万，家庭年收入约 10 万
- **我们怎么做的**：直接砍掉该冲刺项，降档至普通公办院校稳妥项
- **为什么这么做**：填报策略必须建立在家庭经济承受红线内（引用原则 3）
- **可迁移的启示**：高费用选项必须先核对家庭经济约束再决定
`,
  'AG-02': `# AG-02 班主任 · 专家知识子包（示例参考）

> ⚠️ 本内容为格式示例，仅用于理解模板结构与测试注入效果，请替换为您业务团队自己的原则与案例后再保存。

## 一、核心原则

### 原则 1：严守轻诊断边界
- **适用条件**：所有学科/学情类解读
- **执行规则**：只分析学科层面（强弱科、兴趣匹配），严禁输出"知识点薄弱项""具体解题训练方案"或"推荐补课机构"
- **例外情况**：无

### 原则 2：建议落到可观察行为
- **适用条件**：给家长的任何一条配合建议
- **执行规则**：必须落实到"一句可替换的话"或"一件可观察的具体事"
- **例外情况**：无

### 原则 3：不贴负面标签
- **适用条件**：描述孩子类型或状态时
- **执行规则**：只做正向或中性引导，严禁使用"笨""懒""基础差"等贬义词汇
- **例外情况**：无

## 二、高价值案例

### 案例 1：成绩波动的亲子沟通
- **当时场景**：高三模考大幅下滑，家长焦虑
- **我们怎么做的**：把追问过去（"为什么考砸"）转化为建设未来（"需要我帮你找老师要套基础题吗"）
- **为什么这么做**：说教加剧逆反，把控制权还给孩子（引用原则 2）
- **可迁移的启示**：情绪期先接住情绪，再给可执行的下一步
`,
  'AG-03': `# AG-03 政策解读员 · 专家知识子包（示例参考）

> ⚠️ 本内容为格式示例，仅用于理解模板结构与测试注入效果，请替换为您业务团队自己的原则与案例后再保存。

## 一、核心原则

### 原则 1：顾问转述三件套
- **适用条件**：解读任何政策/规则
- **执行规则**：必须含①政策一句话（15字内概括）②跟您家孩子的关系（结合分数/位次/选科）③您要做什么（明确可选动作）
- **例外情况**：无

### 原则 2：来源随数据走
- **适用条件**：所有政策引用
- **执行规则**：年份/文号/发布单位由数据实例带出，禁止手动编撰"据某某文件"
- **例外情况**：无

## 二、高价值案例

### 案例 1：平行志愿"一轮投档"的翻译
- **当时场景**：家长对平行志愿投档规则不理解
- **我们怎么做的**：一句话：档案投进 A 校后 B~Z 校瞬间失效；跟您家孩子：A 校压线则必须服从调剂；您要做什么：决定 A 校排位前确认是否接受调剂
- **为什么这么做**：把规则翻译成家庭决策动作（引用原则 1）
- **可迁移的启示**：政策解读必须落到"孩子怎么做"
`,
  'AG-04': `# AG-04 结论撰写员 · 专家知识子包（示例参考）

> ⚠️ 本内容为格式示例，仅用于理解模板结构与测试注入效果，请替换为您业务团队自己的原则与案例后再保存。

## 一、核心原则

### 原则 1：结论数字化
- **适用条件**：一切结论句
- **执行规则**：必须包含具体数字（占比区间/位次差/分数差），严禁"有希望""需努力""不错"等模糊词
- **例外情况**：无

### 原则 2：预警带出口
- **适用条件**：红/黄灯预警结论
- **执行规则**：同一句或紧随其后必须指明"怎么办"
- **例外情况**：无

## 二、高价值案例

### 案例 1：从"不错"到"具体"
- **当时场景**：家长问"孩子这成绩怎么样"
- **我们怎么做的**：输出"当前全省占比 65%，距一本线还差约 8 分（约 2 道数学大题）"
- **为什么这么做**：数字让家长知道差距与努力方向（引用原则 1）
- **可迁移的启示**：结论给数字，不给形容词
`,
  'AG-05': `# AG-05 叙事作者 · 专家知识子包（示例参考）

> ⚠️ 本内容为格式示例，仅用于理解模板结构与测试注入效果，请替换为您业务团队自己的原则与案例后再保存。

## 一、核心原则

### 原则 1：事实锚定
- **适用条件**：所有叙事（成长时间轴/转折点故事）
- **执行规则**：锚定系统真实数据节点（某次大考/测评），允许感性表达、严禁虚构事件
- **例外情况**：无

### 原则 2：无付费钩子
- **适用条件**：纪念型报告
- **执行规则**：只做回顾与确认，严禁插入预测/提升建议/引导付费内容
- **例外情况**：无

## 二、高价值案例（本角色可不填）

### 案例 1：转折点的"真"
- **当时场景**：高三某次模考跃升，家长想记下这一刻
- **我们怎么做的**：锚定该次模考的真实日期与名次跃升幅度，写一句话定格
- **为什么这么做**：事实即力量，编造会毁掉纪念价值（引用原则 1）
- **可迁移的启示**：叙事只提炼真实数据，不做虚构加工
`,
}

/** 填入示例参考包到编辑器（不保存；运营检查后可继续编辑/保存） */
function fillExample() {
  const ex = EXAMPLES[activeRole.value]
  if (!ex) return
  content.value = ex
  warnings.value = []
  ElMessage.info('已填入示例参考内容（含"⚠️ 示例参考"标注）。请替换为您业务团队自己的原则与案例后再保存。')
}

/** 导入 .md：读入编辑器（不立即保存），运营检查后点保存 */
function onFileImport(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  const reader = new FileReader()
  reader.onload = () => {
    content.value = String(reader.result || '')
    warnings.value = []
    ElMessage.success(`已导入「${file.name}」内容，请检查后点击「保存并生效」`)
  }
  reader.onerror = () => ElMessage.error('文件读取失败，请确认 .md 文件编码为 UTF-8')
  reader.readAsText(file, 'utf-8')
  input.value = '' // 允许重复选择同一文件
}

async function load(role?: string) {
  loading.value = true
  try {
    packages.value = await listExpertPackages()
    if (role) activeRole.value = role
    await loadDetail()
  } catch (e: any) {
    ElMessage.error(e?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

async function loadDetail() {
  detail.value = null
  warnings.value = []
  showBuiltin.value = false
  try {
    detail.value = await getExpertPackage(activeRole.value)
    content.value = detail.value.content || ''
  } catch (e: any) {
    ElMessage.error(e?.message || '加载详情失败')
  }
}

function select(role: string) {
  activeRole.value = role
  loadDetail()
}

async function doValidate() {
  validating.value = true
  try {
    const res = await validateExpertPackage(activeRole.value, content.value)
    warnings.value = res.warnings
    if (res.warnings.length === 0) ElMessage.success('校验通过（三要素齐全）')
    else ElMessage.warning('存在待完善项，见下方提示')
  } catch (e: any) {
    ElMessage.error(e?.message || '校验失败')
  } finally {
    validating.value = false
  }
}

async function doSave() {
  if (!content.value.trim()) {
    ElMessage.warning('内容不能为空')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认保存「${detail.value?.roleName}」专家包？保存后立即生效（无需重启）。`,
      '保存确认',
      { confirmButtonText: '保存', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  saving.value = true
  try {
    const res = await saveExpertPackage(activeRole.value, content.value)
    warnings.value = res.warnings
    ElMessage.success(`已保存，版本 ${res.version}（立即生效）`)
    await load(activeRole.value)
  } catch (e: any) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function doReset() {
  try {
    await ElMessageBox.confirm(
      '确认重置为内置模板？当前编辑内容将从数据库移除，运行时回退内置模板。',
      '重置确认',
      { confirmButtonText: '重置', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  try {
    const res = await resetExpertPackage(activeRole.value)
    ElMessage.success(`已重置为内置模板（版本 ${res.version}）`)
    await load(activeRole.value)
  } catch (e: any) {
    ElMessage.error(e?.message || '重置失败')
  }
}

onMounted(() => load())
</script>

<template>
  <div class="expert-page">
    <!-- 左：5 个角色专家包列表 -->
    <div class="expert-side">
      <div class="side-head">角色专家包（AG-01~05）</div>
      <div v-loading="loading">
        <div
          v-for="p in packages"
          :key="p.role"
          class="pkg-card"
          :class="{ active: p.role === activeRole }"
          @click="select(p.role)"
        >
          <div class="pkg-title">
            <span class="pkg-role">{{ p.role }}</span>
            <span class="pkg-name">{{ p.roleName }}</span>
            <el-tag
              :type="p.filled ? 'success' : 'info'"
              size="small"
              effect="light"
              class="pkg-badge"
            >
              {{ p.filled ? '已填写' : '未填写' }}
            </el-tag>
          </div>
          <div class="pkg-meta">
            <span>来源：{{ p.source === 'db' ? '数据库' : '内置模板' }}</span>
            <span>版本 {{ p.version }}</span>
          </div>
          <div class="pkg-stats">
            <span>原则 {{ p.principleCount }}</span>
            <span>案例 {{ p.caseCount }}</span>
            <span v-if="p.missingCount > 0" class="risk">三要素缺 {{ p.missingCount }} 条</span>
            <span v-else class="ok">三要素齐</span>
          </div>
          <div class="pkg-agents">
            <div class="pkg-agents-toggle" @click.stop="toggleAgents(p.role)">
              <span>映射智能体（{{ p.agents.length }}）</span>
              <span class="arrow">{{ expanded[p.role] ? '▾' : '▸' }}</span>
            </div>
            <div v-if="expanded[p.role]" class="pkg-agents-list">
              <div v-for="a in p.agents" :key="a.agentCode" class="agent-line">
                <span class="agent-name">{{ a.agentName || '-' }}</span>
                <span class="agent-code">{{ a.agentCode }}</span>
              </div>
              <div v-if="p.agents.length === 0" class="agent-empty">未分配智能体</div>
            </div>
          </div>
        </div>
      </div>
      <div class="side-note">
        内容由业务团队按《专家知识底座集成方案 V1.1》SOP 填写；保存即生效。
      </div>
    </div>

    <!-- 右：编辑区 -->
    <div class="expert-main">
      <div v-if="detail" class="editor-head">
        <div>
          <span class="editor-title">{{ detail.roleName }} · 专家知识子包</span>
          <el-tag size="small" :type="detail.source === 'db' ? 'primary' : 'info'" class="ml8">
            {{ detail.source === 'db' ? '数据库版本' : '内置模板（未编辑）' }}
          </el-tag>
          <el-tag size="small" class="ml8">版本 {{ detail.version }}</el-tag>
          <el-tag size="small" v-if="detail.updatedAt" class="ml8">更新 {{ detail.updatedAt }}</el-tag>
        </div>
        <div class="editor-actions">
          <el-button size="small" @click="fillExample">填入示例</el-button>
          <el-button size="small" @click="triggerImport">导入 .MD</el-button>
          <el-button size="small" @click="showBuiltin = !showBuiltin">
            {{ showBuiltin ? '隐藏内置模板' : '查看内置模板' }}
          </el-button>
          <el-button size="small" :loading="validating" @click="doValidate">三要素校验</el-button>
          <el-button size="small" type="danger" plain @click="doReset">重置为内置模板</el-button>
          <el-button size="small" type="primary" :loading="saving" :disabled="!dirty" @click="doSave">
            保存并生效{{ dirty ? '' : '（无改动）' }}
          </el-button>
        </div>
      </div>

      <el-alert
        v-if="current && !current.filled"
        type="warning"
        :closable="false"
        class="mb8"
        :title="`本角色专家包尚未填写（含占位符「请填写」），运行时不会注入——请按模板补全原则与案例。`"
      />

      <div v-if="warnings.length > 0" class="warn-box">
        <div class="warn-title">校验提示（三要素检查，V1.1 验收标准）</div>
        <div v-for="(w, i) in warnings" :key="i" class="warn-item">• {{ w }}</div>
      </div>

      <div class="editor-body">
        <MonacoEditor v-model="content" height="560px" />
      </div>

      <div v-if="showBuiltin && detail && detail.builtin" class="builtin-box">
        <div class="builtin-title">内置模板（只读参考，保存将写入数据库）</div>
        <pre class="builtin-pre">{{ detail.builtin }}</pre>
      </div>

      <div v-if="detail && detail.report" class="report-line">
        当前：原则 {{ detail.report.principleCount }} 条 / 案例 {{ detail.report.caseCount }} 条
        <template v-for="item in detail.report.missing" :key="item.index">
          ｜原则{{ item.index }}缺 {{ item.missing.join('、') }}
        </template>
      </div>
    </div>

    <!-- 隐藏文件输入：导入 .md -->
    <input
      ref="fileInput"
      type="file"
      accept=".md,.markdown,.txt"
      style="display: none"
      @change="onFileImport"
    />
  </div>
</template>

<style scoped>
.expert-page {
  display: flex;
  gap: 16px;
  height: calc(100vh - 120px);
  padding: 16px;
}
.expert-side {
  width: 340px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.side-head {
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
}
.pkg-card {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 10px 12px;
  cursor: pointer;
  background: #fff;
  transition: border-color 0.2s;
}
.pkg-card:hover {
  border-color: #3b82f6;
}
.pkg-card.active {
  border-color: #3b82f6;
  box-shadow: 0 0 0 1px #3b82f6 inset;
}
.pkg-title {
  display: flex;
  align-items: center;
  gap: 8px;
}
.pkg-role {
  font-weight: 700;
  color: #8b5cf6;
  font-size: 13px;
}
.pkg-name {
  font-size: 14px;
  color: #1f2937;
  font-weight: 500;
}
.pkg-badge {
  margin-left: auto;
}
.pkg-meta {
  margin-top: 6px;
  display: flex;
  gap: 12px;
  font-size: 12px;
  color: #6b7280;
}
.pkg-stats {
  margin-top: 4px;
  display: flex;
  gap: 12px;
  font-size: 12px;
}
.risk {
  color: #ef4444;
}
.ok {
  color: #10b981;
}
.pkg-agents {
  margin-top: 6px;
  border-top: 1px dashed #e5e7eb;
  padding-top: 6px;
}
.pkg-agents-toggle {
  font-size: 12px;
  color: #3b82f6;
  cursor: pointer;
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.arrow {
  color: #9ca3af;
  font-size: 10px;
}
.pkg-agents-list {
  margin-top: 4px;
  max-height: 180px;
  overflow: auto;
}
.agent-line {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 11px;
  padding: 1px 0;
  line-height: 1.6;
}
.agent-name {
  color: #374151;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.agent-code {
  color: #9ca3af;
  flex-shrink: 0;
}
.agent-empty {
  font-size: 11px;
  color: #9ca3af;
}
.side-note {
  font-size: 12px;
  color: #9ca3af;
  margin-top: auto;
}
.expert-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.editor-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.editor-title {
  font-size: 15px;
  font-weight: 600;
  color: #1f2937;
}
.editor-actions {
  display: flex;
  gap: 8px;
}
.ml8 {
  margin-left: 8px;
}
.mb8 {
  margin-bottom: 8px;
}
.warn-box {
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 8px;
  padding: 8px 12px;
}
.warn-title {
  font-size: 13px;
  font-weight: 600;
  color: #92400e;
}
.warn-item {
  font-size: 12px;
  color: #b45309;
  margin-top: 2px;
}
.editor-body {
  flex: 1;
  min-height: 0;
}
.builtin-box {
  border: 1px dashed #c4b5fd;
  border-radius: 8px;
  padding: 8px 12px;
  max-height: 240px;
  overflow: auto;
  background: #faf5ff;
}
.builtin-title {
  font-size: 12px;
  font-weight: 600;
  color: #7c3aed;
}
.builtin-pre {
  white-space: pre-wrap;
  font-size: 12px;
  color: #6b7280;
  margin: 6px 0 0;
}
.report-line {
  font-size: 12px;
  color: #6b7280;
}
</style>
