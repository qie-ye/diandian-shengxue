import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { apiFetch, apiFetchBlob } from '@/api/http'
import { protectFreeMarker, restoreFreeMarker } from '../lib/fmProtect'
import { splitLeadingFreeMarker } from '../lib/leadingFtl'
import { E1_TEMPLATE_CSS } from '../lib/e1Css'
import { SECTION_BLOCKS } from '../lib/blocks'

/**
 * 模板保存链路（TASK-2 阶段③，迁移自旧编辑器 saveTemplate/doSave/renumberE1Cards）。
 * 职责：
 * - 加载模板：FTL 字符级保护 → 画布 setContent（fmProtect 由本 composable 持有还原映射）
 * - 保存：renumberE1Cards → getHtml → restoreFreeMarker → CSS 内联 → section 收集 → POST /template/save
 * - 预览：同一套保护/还原逻辑 → 无状态渲染
 */

export interface TemplateInfo {
  id: number
  templateCode: string
  templateName: string
  version?: string
  status?: number
}

export function useTemplateSave() {
  const dirty = ref(false)
  const saving = ref(false)
  const fmMap = ref<string[]>([])
  /** Leading FreeMarker 指令区（TASK-11）：不进 GrapesJS，导出时原样拼回 */
  const leadingFtl = ref('')

  function markDirty() { dirty.value = true }

  /**
   * 加载模板源码并保护 FTL，返回还原映射供后续 getProtectedHtml 使用。
   * @param editor GrapesJS 实例（含 setComponents/setStyle/getHtml/getCss/getWrapper）
   */
  function loadIntoEditor(editor: any, htmlContent: string, cssContent: string): void {
    if (!editor) return
    const parts = splitLeadingFreeMarker(htmlContent || '')
    leadingFtl.value = parts.leadingFtl
    const protectedHtml = protectFreeMarker(parts.html)
    fmMap.value = protectedHtml.map
    editor.setComponents(protectedHtml.html)
    editor.setStyle(cssContent || '')
  }

  /**
   * 移动卡片后按画布顺序重新编号 E1 卡片标题（迁移 renumberE1Cards）。
   */
  function renumberE1Cards(editor: any): void {
    if (!editor) return
    const comps = editor.getWrapper().find('[data-section-type]')
    let num = 0
    comps.forEach((comp: any) => {
      const typeCode = comp.getAttributes()['data-section-type']
      if (!typeCode || !typeCode.startsWith('e1_')) return
      if (typeCode === 'e1_header' || typeCode === 'e1_footer') return
      num++
      comp.find('.sec-name').forEach((el: any) => {
        const children = el.components()
        if (!children || !children.length) return
        const first = children.at(0)
        if (!first) return
        const txt = first.get('content')
        if (typeof txt === 'string' && /^\s*\d+\.\s*/.test(txt)) {
          first.set('content', txt.replace(/^\s*\d+\.\s*/, num + '. '))
        }
      })
    })
  }

  /** 收集画布 Section 信息（迁移 doSave 的 section 收集） */
  function collectSections(editor: any): any[] {
    if (!editor) return []
    const sections: any[] = []
    const components = editor.getWrapper().find('[data-section-type]')
    components.forEach((comp: any, idx: number) => {
      const attrs = comp.getAttributes()
      const typeCode = attrs['data-section-type']
      const block = SECTION_BLOCKS.find((b: any) => b.typeCode === typeCode)
      const dsConfig = attrs['data-source-config']
      sections.push({
        sectionCode: typeCode + '_' + idx,
        sectionName: block?.label || typeCode,
        typeCode: typeCode,
        minLevel: parseInt(attrs['min-level'] || attrs['data-min-level'] || '1'),
        renderOrder: idx,
        aiGenerated: (typeCode.startsWith('ai_') || typeCode.startsWith('e1_')) ? 1 : 0,
        aiWeight: (block?.content as any)?.attributes?.['data-ai-weight'] || 0,
        dataSource: dsConfig ? JSON.parse(dsConfig) : block?.dataSource,
        freemarker: block?.freemarker || '',
      })
    })
    return sections
  }

  /** 导出画布 → 完整 HTML（Leading FTL 原样拼回 + 保护还原 + CSS 内联） */
  function exportFullHtml(editor: any): { fullHtml: string; css: string } {
    renumberE1Cards(editor)
    const rawHtml = editor.getHtml()
    const restored = restoreFreeMarker(rawHtml, fmMap.value)
    // TASK-11：Leading FreeMarker 指令区在导出时拼回（Preview / Save 共用本出口）
    const html = [leadingFtl.value, restored].filter(Boolean).join('\n')
    const css = editor.getCss()
    const fullHtml = `<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><style>${E1_TEMPLATE_CSS}
${css}</style></head>${html}</html>`
    return { fullHtml, css }
  }

  /** 保存模板 */
  async function save(editor: any, info: TemplateInfo, agentConfig: string | null): Promise<boolean> {
    if (!editor || !info.id) { ElMessage.warning('模板尚未加载'); return false }
    saving.value = true
    try {
      const { fullHtml, css } = exportFullHtml(editor)
      const body = {
        id: info.id,
        templateCode: info.templateCode,
        templateName: info.templateName,
        htmlContent: fullHtml,
        cssContent: css,
        agentConfig: agentConfig || null,
      }
      await apiFetch('/api/admin/template/save', { method: 'POST', body })
      dirty.value = false
      ElMessage.success('模板已保存')
      return true
    } catch (e: any) {
      ElMessage.error(e?.message || '保存失败')
      return false
    } finally {
      saving.value = false
    }
  }

  /** 预览（无状态渲染，含 agent mock 注入，复用 TASK-1 后端机制） */
  async function preview(editor: any, info: TemplateInfo | null, agentConfig: string | null): Promise<string | null> {
    if (!editor) return null
    const { fullHtml } = exportFullHtml(editor)
    try {
      const body: Record<string, unknown> = { htmlContent: fullHtml, agentConfig: agentConfig || null }
      if (info) body.templateId = info.id
      return await apiFetch<string>('/api/admin/template/preview', { method: 'POST', body })
    } catch (e: any) {
      ElMessage.error(e?.message || '预览失败')
      return null
    }
  }

  /**
   * PDF 预览（TASK-PDF-08）：与 preview 同链路，出 application/pdf Blob。
   * @param pdfEngine 可选指定引擎（openhtmltopdf|chromium）；空=后端按模板 pdf_engine 选择
   */
  async function previewPdf(
    editor: any,
    info: TemplateInfo | null,
    agentConfig: string | null,
    pdfEngine?: string,
  ): Promise<Blob | null> {
    if (!editor) return null
    const { fullHtml } = exportFullHtml(editor)
    try {
      const body: Record<string, unknown> = { htmlContent: fullHtml, agentConfig: agentConfig || null }
      if (info) body.templateId = info.id
      if (pdfEngine) body.pdfEngine = pdfEngine
      return await apiFetchBlob('/api/admin/template/preview-pdf', { method: 'POST', body })
    } catch (e: any) {
      ElMessage.error(e?.message || 'PDF 预览失败')
      return null
    }
  }

  /**
   * 从源码写回画布（Monaco 编辑确认后调用）：
   * 完整 HTML → 拆分 Leading FTL → 重新执行 FTL 保护 → setComponents（更新还原映射）。
   */
  function applySourceHtml(editor: any, fullHtml: string): void {
    if (!editor) return
    const parts = splitLeadingFreeMarker(fullHtml || '')
    leadingFtl.value = parts.leadingFtl
    // 提取 body 内容（与旧编辑器一致：Monaco 展示/编辑的是完整文档，画布只用 body 部分）
    const bodyMatch = parts.html.match(/<body>([\s\S]*?)<\/body>/)
    const protectedHtml = protectFreeMarker(bodyMatch ? bodyMatch[1].trim() : parts.html)
    fmMap.value = protectedHtml.map
    editor.setComponents(protectedHtml.html)
    dirty.value = true
  }

  return { dirty, saving, fmMap, leadingFtl, markDirty, loadIntoEditor, save, preview, previewPdf, exportFullHtml, collectSections, applySourceHtml }
}
