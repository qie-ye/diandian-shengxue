<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, watch, nextTick } from 'vue'
import * as monaco from 'monaco-editor'
import { VARIABLE_CATEGORIES } from '../lib/variables'

/**
 * 源码编辑对话框（TASK-2 阶段④ Monaco 集成，迁移旧编辑器 openCodeEditor/initMonaco）。
 * - FreeMarker2 语言（tag-bracket.interpolation-dollar，与旧编辑器一致，方括号+${} 都支持）
 * - 变量自动补全（基于 VARIABLE_CATEGORIES，与画布变量面板同源）
 * - 格式化（FTL 语言自带 formatter）
 * - 自定义 freemarkerTheme
 * 确认后返回完整 HTML 源码（含还原后的 FTL），由调用方写回画布。
 */

const props = defineProps<{
  modelValue: boolean
  html: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
  (e: 'apply', html: string): void
}>()

const containerRef = ref<HTMLElement>()
let editor: monaco.editor.IStandaloneCodeEditor | null = null
let completionProvider: monaco.IDisposable | null = null
let resizeObserver: ResizeObserver | null = null
const codeInfo = ref('')

const FTL_LANGUAGE = 'freemarker2.tag-bracket.interpolation-dollar'

function registerTheme() {
  monaco.editor.defineTheme('freemarkerTheme', {
    base: 'vs',
    inherit: true,
    rules: [
      { token: 'keyword.tag', foreground: '7B1FA2', fontStyle: 'bold' },
      { token: 'keyword', foreground: '1565C0' },
      { token: 'delimiter.interpolation', foreground: 'E65100' },
      { token: 'delimiter.tag', foreground: '7B1FA2' },
      { token: 'expression', foreground: 'BF360C' },
      { token: 'variable', foreground: '00695C' },
      { token: 'predefined', foreground: '6A1B9A' },
      { token: 'operator', foreground: 'AD1457' },
      { token: 'string', foreground: '2E7D32' },
      { token: 'comment', foreground: '9E9E9E', fontStyle: 'italic' }
    ],
    colors: {
      'editor.lineHighlightBackground': '#FFF8E1',
      'editor.selectionBackground': '#FFE0B2'
    }
  })
}

/** 变量补全：${ 触发，与旧编辑器一致（列表类型插入 [#list] 模板） */
function registerCompletion() {
  completionProvider = monaco.languages.registerCompletionItemProvider(FTL_LANGUAGE, {
    triggerCharacters: ['$'],
    provideCompletionItems: () => {
      const allVars: Array<{ name: string; type: string; desc: string; exampleValue: string }> = []
      VARIABLE_CATEGORIES.forEach((cat) => cat.variables.forEach((v) => allVars.push(v)))
      const suggestions: monaco.languages.CompletionItem[] = allVars.map((v) => {
        if (v.type === 'List' && !v.name.includes('[]')) {
          return {
            label: v.desc + '  [#list]',
            kind: monaco.languages.CompletionItemKind.Snippet,
            detail: v.type + ' · ' + v.name,
            documentation: { value: '**' + v.desc + '**\n\n`' + v.type + '` · 示例: ' + (v.exampleValue || '-') + '\n\n插入 `[#list]` 循环模板' },
            insertText: '[#list ' + v.name + ' as item]\n  ${1}\n[/#list]',
            insertTextRules: monaco.languages.CompletionItemInsertTextRule.InsertAsSnippet,
            range: new monaco.Range(0, 0, 0, 0),
          }
        }
        return {
          label: v.desc + '    ${' + v.name + '}',
          kind: monaco.languages.CompletionItemKind.Variable,
          detail: v.type,
          documentation: { value: '**' + v.desc + '**\n\n类型: `' + v.type + '`\n\n示例: ' + (v.exampleValue || '-') },
          insertText: '${' + v.name + '}',
          range: new monaco.Range(0, 0, 0, 0),
        }
      })
      return { suggestions }
    },
  })
}

function initEditor() {
  if (!containerRef.value) return
  registerTheme()
  editor = monaco.editor.create(containerRef.value, {
    value: props.html,
    language: FTL_LANGUAGE,
    theme: 'freemarkerTheme',
    automaticLayout: true,
    minimap: { enabled: false },
    fontSize: 13,
    lineNumbers: 'on',
    roundedSelection: false,
    scrollBeyondLastLine: false,
    wordWrap: 'on',
    tabSize: 2,
    folding: true,
    renderWhitespace: 'selection',
  })
  registerCompletion()
  editor.onDidChangeCursorPosition((e) => {
    codeInfo.value = `行 ${e.position.lineNumber}, 列 ${e.position.column}`
  })
}

onMounted(async () => {
  await nextTick()
  initEditor()
  resizeObserver = new ResizeObserver(() => {
    editor?.layout()
    setTimeout(() => editor?.layout(), 50)
  })
  if (containerRef.value) resizeObserver.observe(containerRef.value)
})

watch(() => props.modelValue, (v) => {
  if (v && editor && editor.getValue() !== props.html) {
    editor.setValue(props.html)
  }
  if (v) {
    nextTick(() => editor?.layout())
  }
})

function format() {
  editor?.getAction('editor.action.formatDocument')?.run()
}

function apply() {
  if (!editor) return
  emit('apply', editor.getValue())
  emit('update:modelValue', false)
}

function cancel() { emit('update:modelValue', false) }

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  completionProvider?.dispose()
  editor?.dispose()
  editor = null
})
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    title="源码编辑"
    width="78%"
    top="3vh"
    :append-to-body="true"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div class="ce-toolbar">
      <span class="ce-info">FreeMarker 源码（方括号 + ${} 语法）</span>
      <div class="ce-right">
        <span class="ce-code-info">{{ codeInfo }}</span>
        <el-button size="small" @click="format">格式化</el-button>
      </div>
    </div>
    <div ref="containerRef" class="ce-editor" />
    <p class="ce-hint">
      编辑 FreeMarker 模板源码。确认后写回画布（会重新执行 FTL 保护），保存时再还原。变量补全输入 <code>${'{'}</code> 触发。
    </p>
    <template #footer>
      <el-button @click="cancel">取消</el-button>
      <el-button type="primary" @click="apply">应用</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.ce-toolbar {
  display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px;
}
.ce-info { font-size: 12px; color: #64748b; }
.ce-right { display: flex; align-items: center; gap: 10px; }
.ce-code-info { font-size: 11px; color: #94a3b8; font-family: monospace; }
.ce-editor { height: 62vh; border: 1px solid #e5e7eb; border-radius: 6px; }
.ce-hint { font-size: 11px; color: #94a3b8; margin-top: 8px; }
.ce-hint code { background: #f1f5f9; padding: 1px 4px; border-radius: 3px; }
</style>
