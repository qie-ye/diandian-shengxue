<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, watch, nextTick } from 'vue'
import * as monaco from 'monaco-editor'
import { getContextKeys } from '@/api/prompt'

const props = defineProps<{
  modelValue: string
  readonly?: boolean
  height?: string
}>()
const emit = defineEmits<{ (e: 'update:modelValue', v: string): void }>()

const containerRef = ref<HTMLElement>()
let editor: monaco.editor.IStandaloneCodeEditor | null = null
let completionProvider: monaco.IDisposable | null = null
let resizeObserver: ResizeObserver | null = null

/** Monaco 初始化失败/未创建时降级为 textarea（保证可输入） */
const fallback = ref(false)

onMounted(async () => {
  if (!containerRef.value) {
    fallback.value = true
    return
  }

  try {
    // 契约键补全数据（单一契约源，不硬编码）
    const keys = await getContextKeys().catch(() => [])

    editor = monaco.editor.create(containerRef.value, {
      value: props.modelValue,
      language: 'plaintext',
      theme: 'vs',
      automaticLayout: true,
      minimap: { enabled: false },
      fontSize: 13,
      readOnly: !!props.readonly,
      wordWrap: 'on',
      scrollBeyondLastLine: false,
    })

    // 行内提示词编辑语法高亮（简易：${} 高亮）
    monaco.editor.setModelLanguage(editor.getModel()!, 'plaintext')

    // ${ 触发契约键补全
    completionProvider = monaco.languages.registerCompletionItemProvider('plaintext', {
      triggerCharacters: ['{'],
      provideCompletionItems: (model, position) => {
        const word = model.getWordUntilPosition(position)
        const range = {
          startLineNumber: position.lineNumber,
          endLineNumber: position.lineNumber,
          startColumn: word.startColumn,
          endColumn: word.endColumn,
        }
        const suggestions: monaco.languages.CompletionItem[] = keys.map((k) => ({
          label: `${k.key}.`,
          kind: monaco.languages.CompletionItemKind.Field,
          detail: k.desc,
          insertText: `${k.key}.`,
          range,
        }))
        return { suggestions }
      },
    })

    editor.onDidChangeModelContent(() => {
      emit('update:modelValue', editor!.getValue())
    })

    // 兜底：dialog/异步容器尺寸变化时强制 layout（解决弹窗内 Monaco 无法交互/显示错乱）
    await nextTick()
    if (editor) editor.layout()
    resizeObserver = new ResizeObserver(() => {
      if (editor) {
        editor.layout()
        // 部分场景 overlay 层被遮挡：延迟再 layout 一次
        setTimeout(() => editor?.layout(), 50)
      }
    })
    resizeObserver.observe(containerRef.value)
  } catch (e) {
    // Monaco 初始化失败 → 降级 textarea（不阻断输入）
    console.warn('[MonacoEditor] 初始化失败，降级 textarea:', e)
    fallback.value = true
    editor = null
  }
})

watch(
  () => props.modelValue,
  (v) => {
    if (editor && editor.getValue() !== v) {
      editor.setValue(v)
    }
  },
)

watch(
  () => props.readonly,
  (r) => editor?.updateOptions({ readOnly: !!r }),
)

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  completionProvider?.dispose()
  editor?.dispose()
})
</script>

<template>
  <div
    v-if="!fallback"
    ref="containerRef"
    :style="height === '100%' ? { flex: 1, minHeight: '300px', border: '1px solid #e5e7eb', borderRadius: '6px' } : { height: height || '400px', border: '1px solid #e5e7eb', borderRadius: '6px' }"
  />
  <textarea
    v-else
    :value="modelValue"
    :readonly="readonly"
    :style="{ height: height || '400px', width: '100%', border: '1px solid #e5e7eb', borderRadius: '6px', padding: '8px', fontFamily: 'monospace', fontSize: '13px', resize: 'vertical' }"
    placeholder="请输入内容"
    @input="emit('update:modelValue', ($event.target as HTMLTextAreaElement).value)"
  />
</template>
