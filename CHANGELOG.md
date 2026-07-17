# Changelog - 点点升学 · 报告模板引擎

> 格式遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.0.0/)

---

## [1.0.0-SNAPSHOT] - 2026-07-10

### Added

#### Phase 0 - 基础设施
- Maven多模块项目骨架 (parent + diandian-common + report-engine)
- Flyway数据库迁移 (V1~V5 + 种子数据)
- AGENTS.md 7层开发约束文档
- 统一API响应 (ApiResponse<T> + 5位错误码)
- 链路追踪 (X-Trace-Id + MDC)
- Dockerfile (eclipse-temurin:21-jre-alpine + 中文字体)
- docker-compose.dev.yml (MySQL + Redis + MinIO)

#### Phase 1 W1 - 模板管理
- 模板CRUD (ReportTemplate + TemplateSection)
- 三级缓存 (L1 Caffeine / L2 Redis / L3 MySQL)
- 灰度发布 (version_gray + agent_gray双维度)
- 灰度白名单 (Redis Set + 动态增删)
- SQL安全校验 (仅SELECT + t_report_/v_report_前缀 + WHERE告警)
- 数据源适配器Registry (BUILTIN / SQL_LOCAL / REMOTE + Fallback链)

#### Phase 1 W2 - 渲染生成
- FreeMarker安全渲染 (StrictUndefined + SAFER_RESOLVER)
- PDF生成 (OpenHTMLToPDF + SimSun字体)
- 多级渲染 (minLevel <= userLevel)
- OWASP HTML Sanitizer (标签/URL/事件过滤)
- 主题系统 (5套主题 + CSS变量注入)

#### Phase 2 W1 - 编辑器与监控
- GrapesJS拖拽编辑器 (8种组件 + 50+变量)
- Monaco编辑器 FreeMarker语法高亮
- Prometheus + Grafana (12 Metrics + 10告警规则)
- AOP自动埋点 (MetricsAspect)
- 审计日志 (异步 + 5种埋点)
- 3线程池 (audit + generate + pdf)

#### AgentScope 2.0 GA
- 7个Provider并发管道
- 9层Hook链 (40~600优先级)
- 5个@Tool工具 (queryTable/view/byId/list/stat)
- ReAct调度器 (maxIters=10)
- WebFlux Bridge (3端点非阻塞)
- Health Probe (7Provider + session<50)

#### P0补充项
- 变量契约AST提取 (提取 + 类型推断 + 交叉校验 + 保存触发)
- MinIO文件上传 (CDN URL + 4级降级)
- 能量豆校验 (余额查询 + 预扣 + 确认/回滚)
- Redis分布式缓存L2/L3 (序列化 + 互斥锁防击穿)
- data-asset版本校验 (Accept-Version + apiVersion比对)

#### 优化项 (本次)
- SpringDoc OpenAPI (Swagger UI)
- application-dev.yml 开发配置
- 完善SQL种子数据

### Changed
- caffeine包名拼写修正 (ben-mancf -> benmanes.caffeine)
- application.yml补充MinIO/energyBean/apiVersion配置

### Fixed
- caffeine包名拼写错误 (两处pom.xml)
- application.yml缺失配置项

---

## [0.1.0] - 2026-07-01

### Added
- 项目初始化
- 技术方案评审通过
