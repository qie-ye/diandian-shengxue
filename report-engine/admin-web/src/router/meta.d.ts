import 'vue-router'

// 扩展 Vue Router 的 RouteMeta 类型，使 meta.title/group/nav 类型安全
// （设计 v1.3 红线 2：meta 是导航唯一数据源）
declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    group?: 'prod' | 'ops' | 'observe' | 'tools' | 'system'
    nav?: boolean
    keepAlive?: boolean
    iframe?: string
    /** 导航角标：'reportPending' = 报告中心待处理红点 */
    badge?: string
  }
}
