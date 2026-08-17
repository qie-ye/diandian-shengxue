import { defineStore } from 'pinia'
import { countPendingReviews, countPendingInterventions } from '@/api/report'

/**
 * 报告中心待处理计数（导航红点 + tab 角标共享）。
 * 统一拉取「待审核报告数」+「待处理干预数」，App.vue 与 ReportRecordsView.vue 共用，
 * 30s 轮询保持角标新鲜。
 */
export const useReportPendingStore = defineStore('reportPending', {
  state: () => ({
    reviewCount: 0,
    interventionCount: 0,
    timer: null as number | null,
    loaded: false,
  }),
  getters: {
    /** 是否存在待处理消息（导航红点依据） */
    hasPending: (s) => s.reviewCount > 0 || s.interventionCount > 0,
    /** 待处理总数 */
    total: (s) => s.reviewCount + s.interventionCount,
  },
  actions: {
    async refresh() {
      try {
        const [r, i] = await Promise.all([
          countPendingReviews(),
          countPendingInterventions(),
        ])
        this.reviewCount = r.count
        this.interventionCount = i.count
        this.loaded = true
      } catch {
        this.loaded = true
      }
    },
    startPolling(intervalMs = 30_000) {
      if (this.timer) return
      this.refresh()
      this.timer = window.setInterval(() => this.refresh(), intervalMs)
    },
    stopPolling() {
      if (this.timer) {
        window.clearInterval(this.timer)
        this.timer = null
      }
    },
  },
})
