import { defineStore } from 'pinia'

/**
 * 列表数据缓存（避免每次进页面重复拉取）。
 * - 模板列表 / 提示词列表 共用
 * - TTL 默认 30s，超时自动失效重拉
 * - 显式失效（保存/发布后调用）
 */
const TTL = 30 * 1000

interface CacheEntry<T> {
  data: T
  at: number
}

export const useListCacheStore = defineStore('listCache', {
  state: () => ({
    templateList: null as CacheEntry<any> | null,
    promptList: null as CacheEntry<any> | null,
  }),
  getters: {
    templateValid: (s) => !!s.templateList && Date.now() - s.templateList.at < TTL,
    promptValid: (s) => !!s.promptList && Date.now() - s.promptList.at < TTL,
  },
  actions: {
    setTemplateList(data: any) {
      this.templateList = { data, at: Date.now() }
    },
    setPromptList(data: any) {
      this.promptList = { data, at: Date.now() }
    },
    invalidateTemplate() {
      this.templateList = null
    },
    invalidatePrompt() {
      this.promptList = null
    },
  },
})
