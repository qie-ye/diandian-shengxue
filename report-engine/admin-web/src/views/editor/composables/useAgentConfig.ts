import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { apiFetch } from '@/api/http'

/**
 * Agent 编排加载/保存（TASK-2 阶段③）。
 * 复用 C1-修正 的专用接口：只更新 agent_config，不触碰 html/status/version。
 */

export function useAgentConfig() {
  const agentConfig = ref('')
  const savingAgent = ref(false)
  const drawerVisible = ref(false)

  /** 加载模板 agent_config（prefetched 非空时复用已拉取的 detail 响应，避免重复请求） */
  async function load(templateId: number | null, prefetched?: string): Promise<void> {
    if (templateId == null) { agentConfig.value = ''; return }
    if (prefetched !== undefined) { agentConfig.value = prefetched || ''; return }
    try {
      const detail = await apiFetch<any>(`/api/admin/template/${templateId}`)
      agentConfig.value = detail?.agentConfig || ''
    } catch {
      agentConfig.value = ''
    }
  }

  /** 保存编排（专用接口，只写 agent_config） */
  async function save(templateId: number | null): Promise<boolean> {
    if (templateId == null) return false
    savingAgent.value = true
    try {
      await apiFetch(`/api/admin/template/${templateId}/agent-config`, {
        method: 'POST',
        body: { agentConfig: agentConfig.value },
      })
      ElMessage.success('Agent 编排已保存')
      drawerVisible.value = false
      return true
    } catch (e: any) {
      ElMessage.error(e?.message || '保存失败')
      return false
    } finally {
      savingAgent.value = false
    }
  }

  return { agentConfig, savingAgent, drawerVisible, load, save }
}
