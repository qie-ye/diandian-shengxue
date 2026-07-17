# 点点升学·报告模板引擎 — 多角色深度代码审查报告

> **审查日期**: 2026-07-13 | **审查范围**: 全量代码(76 Java + 6 SQL + 7 YML + 5前端) | **风险等级**: 🔴高/🟡中/🟢低

---

## 一、架构师视角

### 🔴 高风险 (架构缺陷)

| # | 问题 | 位置 | 影响 | 修复建议 |
|---|------|------|------|---------|
| A-01 | **任务状态存储在内存`ConcurrentHashMap`**，应用重启后所有任务状态丢失，用户无法查询之前提交的报告生成任务 | `ReportGenerationService:62` | 用户提交报告后若服务重启，任务状态变为"查不到"，体验极差 | 迁移到Redis Hash + 数据库`t_report_generation_log`持久化，设置7天过期 |
| A-02 | **线程池无优雅关闭** — `generateExecutor`用`new ThreadPoolExecutor(...)`直接创建，无`@PreDestroy`关闭方法，应用重启时正在执行的任务被强制中断，可能导致能量豆已扣但报告未生成 | `ReportGenerationService:55-59` | 任务中断→能量豆扣了没报告→用户投诉 | 添加`@PreDestroy shutdown()`，等待60秒让正在执行的任务完成 |
| A-03 | **`PdfGenerator.registerChineseFont`每次生成PDF都重新创建`File`对象和注册字体**，高频调用时产生大量IO | `PdfGenerator:100-115` | 生成100份报告=200次文件IO操作，性能下降 | 改为`@PostConstruct`一次性注册，将字体对象缓存为成员变量 |
| A-04 | **`DateTimeFormatter.ofPattern`每次调用创建新实例** — `BuiltinFunctionAdapter`中两次调用创建新的formatter | `BuiltinFunctionAdapter:66,70` | 高并发时产生大量临时对象，增加GC压力 | 提取为`static final DateTimeFormatter`常量 |
| A-05 | **缺少熔断器(Circuit Breaker)** — `DataAssetClient`/`EnergyBeanClient`失败时只有降级，无熔断保护，故障服务会持续被调用 | `client/`包下两个Client | 故障服务持续接收请求→级联故障→雪崩 | 引入Resilience4j或Sentinel，配置熔断规则 |

```java
// A-01 修复示意: 任务状态迁移到Redis
@PreDestroy
public void shutdown() {
    generateExecutor.shutdown();
    try {
        if (!generateExecutor.awaitTermination(60, TimeUnit.SECONDS)) {
            generateExecutor.shutdownNow();
        }
    } catch (InterruptedException e) {
        generateExecutor.shutdownNow();
        Thread.currentThread().interrupt();
    }
}

// A-04 修复示意: static final常量
private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
```

### 🟡 中风险 (设计债务)

| # | 问题 | 位置 | 影响 |
|---|------|------|------|
| A-06 | **模板无版本历史** — 只能回滚到上一版，无法查看/恢复到任意历史版本 | `ReportTemplate`实体 | 运营误操作后无法精确恢复 |
| A-07 | **`taskStore`内存Map无过期清理** — 成功/失败的任务状态永久驻留内存，长期运行OOM | `ReportGenerationService:62` | 每天1000次生成=365天后36万条脏数据 |
| A-08 | **`FileStorageService.isHealthy()`每次调用`listBuckets()`** — 健康检查变成压力测试 | `FileStorageService` | 频繁健康检查压垮MinIO |
| A-09 | **`ReportGenerationService.generatePdf`存在简化实现注释** — 渲染流程未完整连接`TemplateRenderer` | `ReportGenerationService:215-246` | 生成的是原始HTML而非渲染后的HTML |
| A-10 | **前端编辑器5个文件2348行无压缩打包** — 生产环境直接传输未压缩的JS/CSS | `static/editor/` | 首屏加载慢，用户体验差 |

---

## 二、测试工程师视角

### 🔴 高风险 (质量缺口)

| # | 问题 | 现状 | 期望 |
|---|------|------|------|
| T-01 | **单元测试覆盖率不足** — 6个测试类仅覆盖4个组件，86个Java类中大量未测试 | 6个测试类，约50个@Test | 至少20个测试类，核心Service全部覆盖 |
| T-02 | **无集成测试** — 端到端流程(提交→渲染→PDF→上传)未验证 | 0个集成测试 | 至少5个集成测试覆盖完整链路 |
| T-03 | **无并发测试** — 三级缓存互斥锁、灰度路由、能量豆扣费在高并发下的正确性未验证 | 0个并发测试 | JMH或JUnit并发测试覆盖关键路径 |
| T-04 | **`TemplateService.findByCode().orElse(null)`后直接返回，调用方可能NPE** | `TemplateService:472` | 应改为`orElseThrow()`或调用处做空检查 |

### 🟡 中风险

| # | 问题 | 说明 |
|---|------|------|
| T-05 | **`DataSourceAdapterRegistry.findRegistration().orElse(null)`返回null后无检查** | 调用方`resolve()`返回null可能导致NPE |
| T-06 | **Mock测试居多，真实依赖测试少** — 能量豆/MinIO/AI都用Mock | 应补充Contract Test或TestContainer测试 |
| T-07 | **缺少性能基准测试** — PDF生成8s/15s的性能预算无自动化验证 | 建议添加JUnit性能测试 |
| T-08 | **缺少混沌测试** — 未验证Redis挂掉/MySQL超时/MinIO不可用的降级路径 | 建议引入Chaos Monkey |

---

## 三、运维工程师视角 (SRE)

### 🔴 高风险 (生产隐患)

| # | 问题 | 影响 | 修复 |
|---|------|------|------|
| SRE-01 | **无优雅停机配置** — Spring Boot默认停机时间30s，线程池任务可能被打断 | 任务中断+数据不一致 | `spring.lifecycle.timeout-per-shutdown-phase=60s` |
| SRE-02 | **日志无结构化JSON格式** — 虽然MDC有traceId，但日志仍是文本格式 | ELK无法高效解析检索 | 添加`logstash-logback-encoder`输出JSON |
| SRE-03 | **JVM参数只在Dockerfile配置** — 本地开发用默认GC，与生产行为不一致 | 本地无法复现生产GC问题 | 统一`JAVA_TOOL_OPTIONS`或`application.yml`配置 |
| SRE-04 | **健康检查缺少下游依赖检查** — `/actuator/health`只检查DB和Redis，不检查MinIO/data-asset | MinIO挂了健康检查仍UP，流量继续打入 | 添加`MinioHealthIndicator`和`DataAssetHealthIndicator` |

### 🟡 中风险

| # | 问题 | 说明 |
|---|------|------|
| SRE-05 | **缺少请求超时配置** — Controller层无全局超时控制 | 慢请求长期占用线程池 |
| SRE-06 | **缺少请求限流** — 无RateLimiter/Sentinel，单用户可无限请求 | 可能导致资源耗尽 |
| SRE-07 | **日志级别无动态调整** — 生产环境只能重启改日志级别 | 排查问题效率低，需要JMX或Actuator接口 |
| SRE-08 | **缺少数据库连接池监控** — HikariCP的metrics未暴露到Prometheus | 连接池耗尽无法及时发现 |

---

## 四、产品经理视角

### 🔴 功能缺失 (影响交付)

| # | 需求 | 现状 | 优先级 |
|---|------|------|:------:|
| PM-01 | **报告生成失败无用户通知** — 任务FAILED后用户只在查状态时发现，无推送/短信/站内信 | 无通知机制 | 🔴 P0 |
| PM-02 | **无报告过期自动清理** — PDF文件和任务记录永久存储，存储成本持续上升 | 无TTL清理 | 🟡 P1 |
| PM-03 | **无模板使用统计** — 无法知道哪个模板最受欢迎、生成成功率如何 | 无统计表 | 🟡 P1 |
| PM-04 | **无批量生成能力** — 班主任需要为全班50人各生成一份报告，需提交50次 | 只能单条提交 | 🟡 P1 |
| PM-05 | **模板版本无历史记录** — 无法对比v1和v2的差异，无法恢复到任意版本 | 只能回滚上一版 | 🟡 P1 |

### 🟢 体验优化

| # | 建议 | 说明 |
|---|------|------|
| PM-06 | 生成进度WebSocket实时推送 | 前端轮询→WebSocket主动推送progressPercent |
| PM-07 | 报告生成队列可视化 | 运营后台显示当前队列长度/等待时间 |
| PM-08 | 模板A/B测试数据支持 | 记录用户看到的是version_gray的哪一侧，评估效果 |

---

## 五、前端开发视角

### 🔴 阻塞问题

| # | 问题 | 位置 | 影响 |
|---|------|------|------|
| FE-01 | **编辑器HTML无CSRF防护** — `index.html`直接引用CDN资源，可能引入恶意脚本 | `editor/index.html` | XSS攻击面 |
| FE-02 | **无API错误统一处理示例** — 前端不知道后端返回的错误码如何处理 | 文档缺失 | 每个接口都要自己处理错误 |
| FE-03 | **API无跨域(CORS)配置** — 编辑器页面调用API可能被浏览器拦截 | 无`@CrossOrigin`或CORS配置 | 本地开发时跨域失败 |

### 🟡 建议优化

| # | 问题 | 建议 |
|---|------|------|
| FE-04 | 编辑器5个文件2348行无压缩 | 引入Vite/Webpack打包压缩，生产环境只输出1个JS+1个CSS |
| FE-05 | 缺少WebSocket实时进度推送 | 后端`taskStore`变更时通过WebSocket推送前端 |
| FE-06 | 编辑器CDN资源无SRI校验 | 添加`integrity`属性防止CDN投毒 |
| FE-07 | 缺少移动端适配 | 编辑器目前只支持桌面端，手机端无法操作 |

---

## 六、后端开发视角

### 🔴 代码质量

| # | 问题 | 位置 | 风险 |
|---|------|------|------|
| BE-01 | **`findRegistration().orElse(null)`后直接解引用** | `DataSourceAdapterRegistry:140-144` | NPE空指针异常 |
| BE-02 | **`TemplateService.findByCode().orElse(null)`后无空检查** | `TemplateService:472` | NPE空指针异常 |
| BE-03 | **`HookChain.HookState.retryCount++`非原子操作** — 虽然当前单线程但设计意图是多线程 | `HookChain:135` | 并发时重试计数不准 |
| BE-04 | **`FileStorageService.isHealthy()`每次`listBuckets()`** | `FileStorageService` | 健康检查变压力测试 |
| BE-05 | **`EnergyBeanClient`超时无重试策略** — 只有单次超时，网络抖动就失败 | `EnergyBeanClient:49` | 能量豆服务偶发超时导致生成失败 |

### 🟡 代码规范

| # | 问题 | 说明 |
|---|------|------|
| BE-06 | `@Transactional`方法数量偏少 | 只有5个方法加事务，其他写操作（如`saveSections`）应补充 |
| BE-07 | `ReportGenerationService`有6处"简化实现"注释 | 生产代码不应长期存在简化实现 |
| BE-08 | `ProviderFactory.initProviders()`用`synchronized` | 建议用`ReentrantLock`或`volatile+double-check` |
| BE-09 | `AgentScopeConfig`的`maxContextTokens`等敏感配置打印到日志 | 配置信息泄露风险 |
| BE-10 | `TemplateAdminController.preview()`直接返回原始HTML未渲染 | 预览功能实际不可用 |

---

## 七、修复优先级矩阵

| 优先级 | 编号 | 角色 | 工作量 | 影响 |
|:------:|------|------|:------:|------|
| **P0** | A-01 | 架构 | 2天 | 任务状态重启丢失 |
| **P0** | A-02 | 架构 | 0.5天 | 线程池资源泄漏 |
| **P0** | SRE-04 | 运维 | 1天 | 健康检查不检查MinIO |
| **P0** | PM-01 | 产品 | 2天 | 失败无用户通知 |
| **P0** | BE-01 | 后端 | 0.5天 | NPE空指针 |
| **P0** | BE-02 | 后端 | 0.5天 | NPE空指针 |
| **P1** | A-03 | 架构 | 0.5天 | PDF字体重复注册 |
| **P1** | A-04 | 架构 | 0.5天 | DateTimeFormatter重复创建 |
| **P1** | A-05 | 架构 | 2天 | 无熔断器 |
| **P1** | A-07 | 架构 | 0.5天 | taskStore内存泄漏 |
| **P1** | T-01 | 测试 | 3天 | 测试覆盖不足 |
| **P1** | SRE-01 | 运维 | 0.5天 | 无优雅停机 |
| **P1** | SRE-02 | 运维 | 1天 | 日志非JSON |
| **P1** | FE-03 | 前端 | 0.5天 | 无CORS配置 |
| **P2** | A-06 | 架构 | 2天 | 模板版本历史 |
| **P2** | A-08 | 架构 | 0.5天 | 健康检查开销 |
| **P2** | A-09 | 架构 | 1天 | 渲染流程不完整 |
| **P2** | A-10 | 架构 | 2天 | 前端未打包 |
| **P2** | T-02 | 测试 | 3天 | 无集成测试 |
| **P2** | PM-02~05 | 产品 | 各1-3天 | 功能缺失 |

---

## 八、总体评估

| 维度 | 评分 | 说明 |
|------|:----:|------|
| 功能完整性 | 85/100 | P0核心功能完整，部分边缘功能缺失 |
| 代码质量 | 75/100 | 整体良好，但存在NPE风险、内存泄漏、资源未关闭等问题 |
| 测试覆盖 | 55/100 | 单元测试不足，无集成/并发/性能测试 |
| 运维就绪 | 60/100 | 监控完善但缺少优雅停机、JSON日志、熔断器 |
| 安全合规 | 75/100 | SQL安全、XSS防护到位，但缺少CSRF、CORS、敏感信息保护 |
| 架构扩展性 | 70/100 | 模块划分清晰，但存在内存存储、无MQ、无熔断等扩展瓶颈 |

**综合评分: 70/100 — 可用但需修复P0问题后方可上线**

### 上线前必须完成的P0项 (共6项，约6.5天)

1. **A-01** 任务状态迁移到Redis (2天)
2. **A-02** 线程池优雅关闭 (0.5天)
3. **SRE-04** 补充MinIO/data-asset健康检查 (1天)
4. **PM-01** 报告生成失败通知机制 (2天)
5. **BE-01** 修复`orElse(null)`NPE风险 (0.5天)
6. **BE-02** 修复`orElse(null)`NPE风险 (0.5天)
