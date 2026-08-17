<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, nextTick } from 'vue'
import grapesCSS from '@/vendor/grapes.min.css?url'
import grapesJS from '@/vendor/grapes.min.js?url'
import blocksBasicJS from '@/vendor/grapesjs-blocks-basic.min.js?url'
import { SECTION_BLOCKS, BASIC_BLOCKS } from '../lib/blocks'
import { VARIABLE_CATEGORIES, getVariableSyntax, transformVarPlaceholders, VAR_LABEL_MAP } from '../lib/variables'

/**
 * GrapesJS 画布封装（TASK-2 阶段②）。
 * - 加载 vendor 的 GrapesJS 到全局，初始化画布
 * - 注册 dd-section / dd-var-tag / dd-fm-token 组件行为
 * - 中文化 UI 标签、A4 默认设备
 * - 通过 defineExpose 暴露 editor / getFullHtml / setContent 等，供保存/预览/面板使用
 */

declare global {
  interface Window { grapesjs: any; grapesjsBlocksBasic: any }
}

const emit = defineEmits<{
  (e: 'dirty'): void
  (e: 'ready', editor: any): void
  (e: 'select', component: any): void
}>()

const containerRef = ref<HTMLElement>()
const loading = ref(true)
const errorMsg = ref('')

let editor: any = null

/** 加载外部 vendor 脚本（?url 引用，需动态注入） */
function loadScript(src: string): Promise<void> {
  return new Promise((resolve, reject) => {
    const s = document.createElement('script')
    s.src = src
    s.onload = () => resolve()
    s.onerror = () => reject(new Error('加载失败: ' + src))
    document.head.appendChild(s)
  })
}

/** 中文化 GrapesJS 内置 UI 标签（与旧编辑器一致） */
function i18nZh() {
  if (!editor?.I18n?.addMessages) return
  editor.I18n.addMessages({
    zh: {
      styleManager: {
        properties: {
          'font-family': '字体', 'font-size': '字号', 'font-weight': '字重', 'color': '文字颜色',
          'text-align': '对齐方式', 'line-height': '行高', 'letter-spacing': '字间距',
          'background-color': '背景色', 'background-image': '背景图', 'background-size': '背景尺寸',
          'background-repeat': '背景重复', 'border': '边框', 'border-width': '边框宽度',
          'border-style': '边框样式', 'border-color': '边框颜色', 'border-radius': '圆角',
          'box-shadow': '阴影', 'padding': '内边距', 'padding-top': '上内边距',
          'padding-right': '右内边距', 'padding-bottom': '下内边距', 'padding-left': '左内边距',
          'margin': '外边距', 'margin-top': '上外边距', 'margin-right': '右外边距',
          'margin-bottom': '下外边距', 'margin-left': '左外边距', 'width': '宽度', 'height': '高度',
          'max-width': '最大宽度', 'min-height': '最小高度', 'display': '显示方式', 'position': '定位',
          'top': '顶部', 'right': '右侧', 'bottom': '底部', 'left': '左侧', 'float': '浮动',
          'clear': '清除浮动', 'overflow': '溢出', 'opacity': '透明度', 'z-index': '层级',
          'cursor': '光标', 'transition': '过渡', 'transform': '变换', 'text-decoration': '文字装饰',
          'text-transform': '文字转换', 'white-space': '空白处理', 'word-break': '断词',
          'vertical-align': '垂直对齐'
        },
        sectors: { general: '常规', layout: '布局', typography: '版式', decorations: '装饰', extra: '扩展', flex: '盒子模型', dimension: '尺寸' }
      },
      traitManager: { empty: '请先选择一个组件', label: '组件设置' },
      selectorManager: { label: '类名', emptyState: '- 状态 -' },
      panels: { buttons: { titles: { preview: '预览', fullscreen: '全屏', 'sw-visibility': '查看组件', 'export-template': '查看代码', 'open-sm': '样式管理器', 'open-tm': '设置', 'open-layers': '图层管理器', 'open-blocks': '区块' } } },
      deviceManager: { device: '设备', devices: { desktop: '桌面', tablet: '平板', mobilePortrait: '手机' } },
      domComponents: { names: { text: '文字', image: '图片', video: '视频', link: '链接', map: '地图', table: '表格', row: '行', cell: '单元格' } }
    }
  })
}

/** 注册 Section 组件行为（data-section-type，含 traits 下拉） */
function registerComponentBehaviors() {
  editor.DomComponents.addType('dd-section', {
    isComponent: (el: any) => el.hasAttribute && el.hasAttribute('data-section-type'),
    model: {
      defaults: {
        traits: [
          {
            type: 'select', name: 'section-type', label: '章节类型',
            options: [
              { value: 'static_header', name: '页头' },
              { value: 'static_footer', name: '页脚' },
              { value: 'data_table', name: '数据表格' },
              { value: 'ai_advice', name: 'AI升学建议' },
              { value: 'ai_analysis', name: 'AI数据分析' },
              { value: 'ai_policy', name: 'AI政策解读' },
              { value: 'e1_header', name: 'E1·报告头' },
              { value: 'e1_footer', name: 'E1·报告脚注' },
              { value: 'e1_rationality_text', name: 'E1·合理性解读(卡1)' },
              { value: 'e1_rationality_check', name: 'E1·6项检查(卡2)' },
              { value: 'e1_score_rank', name: 'E1·位次解读(卡3)' },
              { value: 'e1_batch_info', name: 'E1·批次解读(卡4)' },
              { value: 'e1_major_insight', name: 'E1·专业解读(卡5)' },
              { value: 'e1_salary_chart', name: 'E1·薪酬趋势(卡6)' },
              { value: 'e1_employment_chart', name: 'E1·就业趋势(卡7)' },
              { value: 'e1_industry_bar', name: 'E1·行业分布(卡8)' },
              { value: 'e1_job_grid', name: 'E1·适合职位(卡9)' },
              { value: 'e1_recommendation', name: 'E1·冲稳保(卡10)' },
              { value: 'e1_conclusion', name: 'E1·总结建议(卡11)' }
            ]
          },
          { type: 'number', name: 'min-level', label: '最低可见等级', min: 1, max: 4, step: 1, value: 1 },
          { type: 'text', name: 'data-source', label: '数据源配置', placeholder: '{"type":"BUILTIN","function":"xxx"}' },
          { type: 'checkbox', name: 'ai-generated', label: 'AI生成内容' },
          { type: 'number', name: 'ai-weight', label: 'AI权重(0-1)', min: 0, max: 1, step: 0.05, value: 0 }
        ]
      }
    }
  })

  // 变量占位符组件：画布显示中文标签，导出时还原为 FreeMarker
  editor.DomComponents.addType('dd-var-tag', {
    isComponent: (el: any) => {
      if (el.nodeType !== 1) return false
      if (el.classList && el.classList.contains('dd-var-tag')) return true
      if (el.hasAttribute && el.hasAttribute('data-dd-var')) return true
      return false
    },
    model: {
      defaults: { textable: 0, droppable: false, classes: ['dd-var-tag'] },
      toHTML: function (this: any): string {
        const varName = this.getAttributes()['data-dd-var']
        const varType = this.getAttributes()['data-dd-type'] || 'String'
        if (!varName) { return this._defaultToHTML() }
        const fm = getVariableSyntax(varName, varType)
        const tag = this.get('tagName') || 'span'
        const styleObj = this.get('style') || {}
        const styleParts: string[] = []
        for (const k in styleObj) {
          if (styleObj.hasOwnProperty(k)) {
            styleParts.push(k.replace(/([A-Z])/g, '-$1').toLowerCase() + ':' + styleObj[k])
          }
        }
        const styleStr = styleParts.join(';')
        const classes = this.get('classes') || []
        let classNames: string[] = []
        if (Array.isArray(classes)) { classNames = classes }
        else if (classes.models) { classNames = classes.models.map((m: any) => (m.get('name') || '').replace(/^\./, '')) }
        const cls = classNames.filter((c) => c && c !== 'dd-var-tag').join(' ')
        return '<' + tag + ' class="dd-var-tag' + (cls ? ' ' + cls : '') + '"' +
          ' data-dd-var="' + varName + '"' +
          ' data-dd-type="' + varType + '"' +
          (styleStr ? ' style="' + styleStr + '"' : '') + '>' + fm + '</' + tag + '>'
      },
      _defaultToHTML: function (this: any): string {
        const comps = this.components()
        const inner = comps.map((c: any) => c.toHTML()).join('')
        return '<' + (this.get('tagName') || 'span') + '>' + inner + '</' + (this.get('tagName') || 'span') + '>'
      }
    },
    view: {
      onRender: function (this: any) {
        const model = this.model
        const varName = model.getAttributes()['data-dd-var']
        if (!varName) return
        const label = VAR_LABEL_MAP[varName] || varName
        if (label && this.el.textContent !== label) {
          this.el.textContent = label
        }
      }
    }
  })

  // FreeMarker 占位 token（protectFreeMarker 生成 <span data-fm="N">）：
  // 不可拖动/不可复制，防止 token 位置错乱 / 重复还原
  editor.DomComponents.addType('dd-fm-token', {
    isComponent: (el: any) => el.nodeType === 1 && el.hasAttribute && el.hasAttribute('data-fm'),
    model: {
      defaults: { draggable: false, copyable: false, removable: true, droppable: false }
    },
    view: {
      onRender: function (this: any) {
        const el = this.el
        el.style.display = 'inline-block'
        el.style.padding = '0 4px'
        el.style.background = '#eef2ff'
        el.style.border = '1px dashed #a3b8ff'
        el.style.borderRadius = '3px'
        el.style.fontSize = '11px'
        el.style.lineHeight = '1.5'
        el.style.color = '#4a6fd4'
        el.style.cursor = 'default'
        if (!el.textContent) el.textContent = 'FTL'
      }
    }
  })
}

/** 注册自定义块（E1 Section 块变量占位符化 + 基础布局块） */
function registerCustomBlocks() {
  const bm = editor.BlockManager
  BASIC_BLOCKS.forEach((block: any) => {
    bm.add(block.id, {
      label: block.label, category: block.category, media: block.media, content: block.content, activate: true
    })
  })
  SECTION_BLOCKS.forEach((block: any) => {
    const content = transformVarPlaceholders(JSON.parse(JSON.stringify(block.content)))
    bm.add(block.id, {
      label: block.label, category: block.category, media: block.icon, content, activate: true
    })
  })
}

/** 拦截变量拖放 → 插入 dd-var-tag（画布显示中文标签，导出还原 FreeMarker） */
function bindCanvasDragData() {
  editor.on('canvas:dragdata', (dataTransfer: any, result: any) => {
    const varName = dataTransfer && dataTransfer.getData ? dataTransfer.getData('variable') : null
    if (!varName) return
    let varDef: any = null
    VARIABLE_CATEGORIES.forEach(function (cat) {
      cat.variables.forEach(function (v) { if (v.name === varName) varDef = v })
    })
    const varType = varDef ? varDef.type : 'String'
    const label = VAR_LABEL_MAP[varName] || varName
    result.content = {
      tagName: 'span',
      type: 'dd-var-tag',
      classes: ['dd-var-tag'],
      content: label,
      attributes: {
        'data-dd-var': varName,
        'data-dd-type': varType,
        title: label + ' · ' + varName
      }
    }
  })
}

async function init() {
  loading.value = true
  errorMsg.value = ''
  try {
    await loadScript(grapesJS)
    await loadScript(blocksBasicJS)
    await nextTick()

    if (!containerRef.value || !window.grapesjs) {
      throw new Error('GrapesJS 初始化失败')
    }

    editor = window.grapesjs.init({
      container: containerRef.value,
      height: '100%',
      width: 'auto',
      storageManager: false,
      assetManager: { assets: [], upload: false },
      canvas: { styles: [] },
      deviceManager: {
        devices: [
          { name: 'A4纸张', width: '794px', height: '6000px' },
          { name: '手机', width: '375px' },
          { name: '平板', width: '768px' }
        ]
      },
      selectorManager: { componentFirst: true },
      styleManager: {
        sectors: [
          { name: '排版', open: true, buildProps: ['font-family', 'font-size', 'font-weight', 'color', 'text-align', 'line-height', 'letter-spacing'] },
          { name: '背景', open: false, buildProps: ['background-color', 'background-image', 'background-size', 'background-repeat'] },
          { name: '边框', open: false, buildProps: ['border', 'border-radius', 'box-shadow'] },
          { name: '间距', open: false, buildProps: ['padding', 'margin'] }
        ],
        appendTo: '#gjs-styles-panel'
      },
      traitManager: { appendTo: '#gjs-traits-panel' },
      blockManager: { appendTo: '#gjs-blocks-panel', blocks: [] },
      panels: { defaults: [] },
      plugins: ['gjs-blocks-basic'],
      pluginsOpts: { 'gjs-blocks-basic': { flexGrid: true, stylePrefix: 'gjs-', blocks: [] } }
    })

    i18nZh()
    editor.DeviceManager.select('A4纸张')
    registerCustomBlocks()
    registerComponentBehaviors()
    bindCanvasDragData()

    editor.on('change:changesCount', () => emit('dirty'))
    editor.on('component:update', () => emit('dirty'))
    editor.on('component:add', () => emit('dirty'))
    editor.on('component:remove', () => emit('dirty'))
    editor.on('component:selected', (c: any) => emit('select', c))
    editor.on('component:deselected', () => emit('select', null))

    emit('ready', editor)
  } catch (e: any) {
    errorMsg.value = e?.message || '编辑器初始化失败'
  } finally {
    loading.value = false
  }
}

/** 设置画布内容（带 FreeMarker 保护由外部调用方处理） */
function setContent(html: string, css: string) {
  if (!editor) return
  editor.setComponents(html)
  editor.setStyle(css)
}

/** 导出当前画布 HTML / CSS */
function getFullHtml(): { html: string; css: string } {
  if (!editor) return { html: '', css: '' }
  return { html: editor.getHtml(), css: editor.getCss() }
}

onMounted(init)
onBeforeUnmount(() => {
  editor?.destroy()
})

defineExpose({ setContent, getFullHtml, getEditor: () => editor })
</script>

<template>
  <div class="gjs-wrap">
    <link rel="stylesheet" :href="grapesCSS" />
    <div v-if="loading" class="gjs-loading">编辑器加载中...</div>
    <div v-else-if="errorMsg" class="gjs-error">{{ errorMsg }}</div>
    <div v-show="!loading && !errorMsg" ref="containerRef" class="gjs-container" />
  </div>
</template>

<style scoped>
.gjs-wrap { height: 100%; display: flex; flex-direction: column; min-height: 0; }
.gjs-loading, .gjs-error {
  display: flex; flex: 1; align-items: center; justify-content: center; color: #94a3b8; font-size: 13px;
}
.gjs-error { color: #ef4444; }
.gjs-container { flex: 1; min-height: 0; }
</style>
