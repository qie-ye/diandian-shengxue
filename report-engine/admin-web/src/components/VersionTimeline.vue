<script setup lang="ts">
import { computed } from 'vue'
import { ElTag } from 'element-plus'
import type { PromptVersion, PromptChangeLog } from '@/api/prompt'

/**
 * 版本时间线（自研小组件，设计 v1.3 §八）。
 *
 * - 发布/草稿/回滚节点纵向排列（时间倒序）
 * - FAIL 版本标"验证失败"黄牌
 * - 任意两节点可选中做 diff（emit diff）
 */
const props = defineProps<{
  versions: PromptVersion[]
  changeLogs?: PromptChangeLog[]
  activeVersion?: string
  compareWith?: string
}>()

const emit = defineEmits<{
  (e: 'compare', from: string, to: string): void
  (e: 'rollback', target: string): void
}>()

interface Node {
  key: string
  kind: 'version' | 'draft'
  version?: string
  smokeStatus?: string
  label: string
  time: string
  operator?: string
}

const nodes = computed<Node[]>(() => {
  const list: Node[] = []
  // 版本快照（倒序：最新在前）
  for (const v of props.versions) {
    list.push({
      key: `v-${v.id}`,
      kind: 'version',
      version: v.version,
      smokeStatus: v.smokeStatus,
      label: `发布 ${v.version}`,
      time: v.publishedAt || v.createdAt,
    })
  }
  // 变更日志补充操作节点
  if (props.changeLogs) {
    for (const log of props.changeLogs) {
      const exists = list.some((n) => n.label.includes(log.createdVersion || ''))
      if (log.operation === 'ROLLBACK' && !exists) {
        list.push({
          key: `log-${log.id}`,
          kind: 'version',
          label: `回滚（${log.fromVersion} → ${log.createdVersion}）`,
          time: log.changedAt,
          operator: log.operatorName,
        })
      }
    }
  }
  // 按时间倒序（无时间的排最前）
  return list.sort((a, b) => (b.time || '').localeCompare(a.time || ''))
})

function smokeType(s: string): 'success' | 'warning' | 'danger' | 'info' {
  if (s === 'PASS') return 'success'
  if (s === 'WARN') return 'warning'
  if (s === 'FAIL') return 'danger'
  return 'info'
}

function smokeLabel(s: string): string {
  if (s === 'PASS') return '已验证'
  if (s === 'WARN') return '验证警告'
  if (s === 'FAIL') return '验证失败'
  if (s === 'RUNNING') return '验证中'
  return '未验证'
}

function compare(v: string) {
  const other = props.compareWith || props.activeVersion
  if (other && other !== v) emit('compare', v, other)
}
</script>

<template>
  <div class="timeline">
    <div v-for="n in nodes" :key="n.key" class="tl-item">
      <div class="tl-dot" :class="{ fail: n.smokeStatus === 'FAIL' }">
        <span v-if="n.kind === 'version'">●</span>
        <span v-else>▸</span>
      </div>
      <div class="tl-body">
        <div class="tl-line1">
          <b>{{ n.label }}</b>
          <el-tag
            v-if="n.smokeStatus"
            size="small"
            :type="smokeType(n.smokeStatus)"
            effect="light"
          >{{ smokeLabel(n.smokeStatus) }}</el-tag>
          <el-tag v-if="n.smokeStatus === 'FAIL'" size="small" type="danger">验证失败</el-tag>
        </div>
        <div class="tl-line2">
          <span class="tl-time">{{ n.time }}</span>
          <span v-if="n.operator" class="tl-op">by {{ n.operator }}</span>
        </div>
        <div v-if="n.version" class="tl-actions">
          <el-button size="small" text type="primary" @click="compare(n.version!)">对比</el-button>
          <el-button size="small" text type="danger" @click="emit('rollback', n.version!)">回滚</el-button>
        </div>
      </div>
    </div>
    <el-empty v-if="nodes.length === 0" description="暂无版本记录" :image-size="60" />
  </div>
</template>

<style scoped>
.timeline {
  padding: 8px 4px;
  max-height: 480px;
  overflow: auto;
}
.tl-item {
  display: flex;
  gap: 12px;
  position: relative;
  padding-bottom: 18px;
}
.tl-item::before {
  content: '';
  position: absolute;
  left: 7px;
  top: 18px;
  bottom: 0;
  width: 2px;
  background: #e2e8f0;
}
.tl-item:last-child::before {
  display: none;
}
.tl-dot {
  width: 16px;
  height: 16px;
  border-radius: 50%;
  background: #409eff;
  color: #fff;
  font-size: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1;
  flex-shrink: 0;
}
.tl-dot.fail {
  background: #f56c6c;
}
.tl-body {
  flex: 1;
  background: #f8fafc;
  border: 1px solid #f1f5f9;
  border-radius: 6px;
  padding: 8px 12px;
}
.tl-line1 {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}
.tl-line2 {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 2px;
  display: flex;
  gap: 12px;
}
.tl-actions {
  margin-top: 4px;
  display: flex;
  gap: 4px;
}
</style>
