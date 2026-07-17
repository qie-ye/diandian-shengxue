# 点点升学 · 报告模板引擎

> **版本**: MVP v1.0 | **文件**: 64个 | **已完成**: 约75%核心功能

---

## 项目结构

```
diandian-parent/                          # 64个文件
├── pom.xml                                # Maven父POM (Spring Boot 3.2.0, Java 21)
├── docker-compose.observability.yml       # Prometheus + Grafana 一键启动
├── README.md                              # 本文档
│
├── diandian-common/                       # 共享模块 (Phase 0)
│   ├── pom.xml
│   └── src/main/java/com/fkw/common/
│       ├── ApiResponse.java               # 统一响应结构 (code=0成功)
│       ├── ApiException.java              # 基础业务异常
│       ├── ErrorCode.java                 # 5位错误码枚举 (13个错误码)
│       ├── TraceIdFilter.java             # 链路追踪Filter (X-Trace-Id)
│       ├── GlobalExceptionHandler.java    # 全局异常处理器 (7种异常)
│       ├── TemplateNotFoundException.java # 10101
│       ├── VariableMissingException.java  # 10201
│       ├── DataSourceExecuteException.java # 10503
│       ├── DataAssetException.java        # 10801
│       └── AiCheckFailedException.java    # 10601
│
├── report-engine/                         # 报告引擎服务 (Port: 8082)
│   ├── pom.xml                            # 已集成: actuator/prometheus/tracing/aop
│   ├── src/main/java/com/fkw/reportengine/
│   │   ├── ReportEngineApplication.java   # Spring Boot启动类
│   │   │
│   │   ├── config/
│   │   │   ├── ReportProperties.java      # 配置属性 (@Validated)
│   │   │   └── WebClientConfig.java       # WebClient响应式配置
│   │   │
│   │   ├── entity/
│   │   │   ├── ReportTemplate.java        # 模板主表 (15个字段+灰度)
│   │   │   ├── TemplateSection.java       # 模板章节表 (多级渲染)
│   │   │   └── SectionType.java           # Section类型预定义库 (6种)
│   │   │
│   │   ├── repository/
│   │   │   ├── TemplateRepository.java    # 模板CRUD + 分页查询
│   │   │   └── SectionRepository.java     # 章节CRUD
│   │   │
│   │   ├── datasource/                    # 数据源适配器 (核心)
│   │   │   ├── DataSourceAdapter.java     # 适配器接口
│   │   │   ├── DataSourceAdapterRegistry.java  # Registry模式 (优先级+Fallback链)
│   │   │   ├── SqlSecurityValidator.java  # SQL三关安全校验
│   │   │   ├── BuiltinFunctionAdapter.java    # BUILTIN (getCurrentDate/demoStudent/demoScores)
│   │   │   ├── SqlLocalAdapter.java       # SQL_LOCAL (预编译+命名参数)
│   │   │   └── RemoteHttpAdapter.java     # REMOTE (WebClient响应式+降级)
│   │   │
│   │   ├── client/
│   │   │   └── DataAssetClient.java       # data-asset WebClient (5个接口)
│   │   │
│   │   ├── render/
│   │   │   ├── TemplateRenderer.java      # FreeMarker (StrictUndefined+SAFER_RESOLVER)
│   │   │   └── PdfGenerator.java          # OpenHTMLToPDF (中文字体+fastMode)
│   │   │
│   │   ├── metrics/                       # 可观测性
│   │   │   ├── ReportMetrics.java         # 12个自定义业务指标
│   │   │   ├── MetricsAspect.java         # AOP自动埋点 (API+Service+异常)
│   │   │   └── TemplateEngineHealthIndicator.java  # 健康检查 (DB+模板+FreeMarker)
│   │   │
│   │   ├── service/
│   │   │   ├── TemplateService.java       # 模板管理 (CRUD+三级缓存+灰度发布)
│   │   │   └── ReportGenerationService.java   # 报告生成编排 (异步+幂等+降级)
│   │   │
│   │   └── controller/
│   │       ├── TemplateAdminController.java   # /api/admin/template/* (7接口)
│   │       └── ReportUserController.java      # /api/report/* (4接口)
│   │
│   ├── src/main/resources/
│   │   ├── application.yml                # 配置 (monolith/microservice + actuator/prometheus)
│   │   ├── logback-spring.xml             # 双模式日志 (彩色文本/JSON结构化)
│   │   ├── grafana-dashboard.json         # Grafana仪表板 (11面板)
│   │   ├── db/migration/common/           # Flyway迁移脚本
│   │   │   ├── V1__init_template.sql      # 模板表+章节表+Section类型表
│   │   │   ├── V2__init_report_log.sql    # 生成日志+埋点事件表
│   │   │   ├── V3__init_theme.sql         # 主题表+5套主题种子数据
│   │   │   ├── V4__init_section_type.sql  # 6种Section Type预定义+种子
│   │   │   ├── V5__init_price.sql         # 级别价格表+种子
│   │   │   └── R__seed.sql               # 演示模板(demo_test)种子
│   │   ├── workspace/
│   │   │   └── AGENTS.md                  # Agent运行时7层约束
│   │   └── static/editor/                 # GrapesJS可视化编辑器
│   │       ├── index.html                 # 编辑器主页面 (三栏布局+4个Modal)
│   │       ├── editor.css                 # 完整样式 (暗色主题+CSS变量)
│   │       ├── editor-blocks.js           # 8种升学规划专用组件
│   │       ├── editor-variables.js        # 50+模板变量 (6大分类)
│   │       └── editor-main.js             # 核心逻辑 (GrapesJS+Monaco+拖拽+API)
│   │
│   └── src/test/java/com/fkw/reportengine/
│       ├── datasource/
│       │   ├── SqlSecurityValidatorTest.java      # 15用例 (全通过)
│       │   └── DataSourceAdapterRegistryTest.java # 6用例 (全通过)
│       ├── render/
│       │   └── TemplateRendererTest.java          # 8用例 (全通过)
│       └── service/
│           └── GrayReleaseTest.java               # 7用例 (全通过)
│
└── observability/                         # Prometheus + Grafana 配置
    ├── prometheus.yml                     # 采集配置 (report-engine)
    ├── rules/report-engine-alerts.yml     # 10条告警规则
    └── grafana/provisioning/
        ├── datasources/prometheus.yml     # 自动注册Prometheus数据源
        └── dashboards/dashboard.yml       # 自动加载Dashboard
```

---

## 已完成清单 (✅)

### Phase 0 - 工程骨架
| 项 | 状态 | 文件 |
|----|------|------|
| Maven多模块骨架 | ✅ | 3个pom.xml |
| 共享模块 (10个类) | ✅ | ApiResponse/ErrorCode/6种异常/TraceIdFilter/全局异常 |
| Flyway迁移脚本 | ✅ | V1~V5 + R__seed (6个SQL) |
| AGENTS.md运行时约束 | ✅ | 7层约束文件 |

### Phase 1 W1 - 核心基础设施
| 项 | 状态 | 说明 |
|----|------|------|
| JPA实体 | ✅ | ReportTemplate/TemplateSection/SectionType |
| Repository | ✅ | TemplateRepository/SectionRepository |
| 配置属性 | ✅ | ReportProperties (@Validated启动校验) |
| SQL安全校验 | ✅ | 三关校验 (仅SELECT+表前缀+WHERE告警)，15个测试用例 |
| 数据源适配器 | ✅ | 接口+Registry+BUILTIN+SQL_LOCAL+REMOTE |
| WebClient配置 | ✅ | 响应式，适配AgentScope |
| DataAssetClient | ✅ | 5个接口 (executeQuery/chongWenBao/scores/provinceLine/university) |

### Phase 1 W2 - 渲染与生成
| 项 | 状态 | 说明 |
|----|------|------|
| FreeMarker渲染 | ✅ | StrictUndefined+SAFER_RESOLVER+RETHROW_HANDLER，8个测试用例 |
| PDF生成 | ✅ | OpenHTMLToPDF+fastMode+中文字体注册+HTML包装 |
| 模板管理Service | ✅ | CRUD+三级缓存(L1 Caffeine)+灰度发布 |
| 管理后台API | ✅ | 7接口 (list/detail/save/publish/rollback/offline/preview) |
| 用户端API | ✅ | 4接口 (generate/status/pdf/rating) |
| 报告生成编排 | ✅ | 异步线程池+幂等(5s)+降级链 |

### Phase 1 W3-W5 - 测试
| 项 | 状态 | 用例数 |
|----|------|--------|
| SQL安全校验测试 | ✅ | 15 |
| 适配器注册测试 | ✅ | 6 |
| FreeMarker渲染测试 | ✅ | 8 |
| 灰度路由测试 | ✅ | 7 |
| **合计** | **✅ 30/30** | **全部通过** |

### Phase 2 W1 - GrapesJS编辑器
| 项 | 状态 | 说明 |
|----|------|------|
| 编辑器页面 | ✅ | Topbar+三栏布局(组件/章节/变量/图层 + 样式/属性/数据源) |
| GrapesJS初始化 | ✅ | A4画布+基础块+自定义组件 |
| Monaco Editor | ✅ | FreeMarker语法高亮 (关键字/变量/指令彩色) |
| 8种升学组件 | ✅ | 页头/页脚/学生信息卡/成绩表格/推荐院校表/AI建议/AI分析/AI政策 |
| 50+变量面板 | ✅ | 6大分类拖拽插入 |
| 数据源配置面板 | ✅ | 选中组件后右侧配置BUILTIN/SQL_LOCAL/REMOTE/AI |
| 保存/预览/发布 | ✅ | 完整生命周期+灰度滑块 |
| 快捷键 | ✅ | Ctrl+S保存/Ctrl+P预览/ESC关闭 |

### Phase 2 W1 - 可观测性
| 项 | 状态 | 说明 |
|----|------|------|
| 业务指标 | ✅ | 12个Metrics (Counter/Timer/Gauge/DistributionSummary) |
| AOP自动埋点 | ✅ | Controller API + Service慢调用 + 异常计数 |
| 健康检查 | ✅ | DB连接+模板数量+FreeMarker状态 |
| 双模式日志 | ✅ | 开发彩色文本 / 生产JSON结构化(ELK) |
| Grafana Dashboard | ✅ | 11面板 (QPS/成功率/耗时P50P95P99/AI Token/缓存/JVM/慢调用Top10) |
| 告警规则 | ✅ | 10条规则 (服务下线/高失败率/慢生成/AI失败/数据源失败/低缓存命中率) |
| Docker Compose | ✅ | Prometheus + Grafana 一键启动 |

---

### AgentScope 2.0 GA 集成 (已完成 ✅)

| Task | 内容 | 文件 |
|------|------|------|
| **Task 1** `appscope/core` | 7个Provider并发管道 + Fallback链 | ProviderFactory / ConcurrentInferencePipeline / RuntimeContextFactory / AgentScopeConfig |
| **Task 2** `appscope/hook` | 9层Hook链: Context→PreRender→Security→Format→Fact→Fallback→IncrementalFix→Token→Biz | HookChain + 9个Hook实现 |
| **Task 3** `appscope/tools` | 5个@Tool: query_student_profile / query_score_history / query_aspiration_list / query_admission_data / query_chong_wen_bao + ResultCollector | DataQueryTools / ResultCollector |
| **Task 4** `appscope/ops` | ReAct调度器(maxIters=5) + Redis状态标记 + Token预算控制 | ReportGenerationDispatcher |
| **Task 5** `appscope/bridge` | 3个WebFlux端点 + 3个Probe(health/metrics/info) | AgentScopeBridge / AgentScopeProbe / AgentScopeProbeImpl |

**Provider矩阵 (7个):**
```
DeepSeek × 2: deepseek-chat(推理) / deepseek-chat-parallel(并行)
Qwen × 4:     qwen-max(长程) / qwen-plus×2(并行候选) / qwen-turbo(修正)
Fallback链:   deepseek-chat → deepseek-parallel → qwen-max → qwen-plus(2x) → qwen-turbo
```

**9层Hook链:**
```
ContextAssembly(10) → PreRenderValidation(20) → SecurityPreCheck(30) → FormatCheck(40)
→ FactCheck(50) → Fallback(60) → IncrementalFix(70) → TokenMetric(80) → BizEvent(90)
```

---

## 待实现清单 (⚠️ P0/P1 全部完成 ✅)

### ✅ 最近完成

| # | 项 | 状态 | 说明 |
|---|----|:----:|------|
| 1 | **变量契约AST提取** | ✅ | VariableContractExtractor + TypeInferencer + Validator + Service，模板保存自动触发 |
| 2 | **MinIO文件上传** | ✅ | FileStorageService: 上传PDF→MinIO→CDN URL，四级降级链(L1成功→L2重试→L3 fallback→L4 null) |
| 3 | **能量豆校验** | ✅ | EnergyBeanService: 余额查询→预扣→确认/回滚，app-service不可用时降级通过 |
| 4 | **Redis分布式缓存(L2/L3)** | ✅ | L2 Redis + Jackson序列化 + SET NX EX互斥锁防击穿 + 双重检查 |
| 5 | **data-asset版本校验** | ✅ | Accept-Version请求头 + 响应metadata.apiVersion校验 + 不匹配WARN日志 |

### 🟢 P2 - 优化项 (Phase 3)

| # | 项 | 缺失内容 | 影响 | 预估工时 |
|---|----|---------|------|----------|
| 6 | **消息队列削峰** | Phase 3引入MQ做报告生成异步队列 | 高峰期可能丢请求 | 3天 |
| 7 | **分布式缓存集群** | Redis Cluster + 缓存预热 + 批量失效 | 大规模部署缓存可靠性 | 2天 |
| 8 | **ES日志聚合** | ELK Stack收集JSON日志，Kibana检索 | 生产环境日志检索不便 | 2天 |
| 9 | **接口限流熔断** | 基于Sentinel的API限流+REMOTE调用熔断 | 大流量下服务稳定性 | 1天 |

---

## 架构决策 (已拍板)

| 决策 | 选型 | 理由 |
|------|------|------|
| HTTP客户端 | WebClient (响应式) | AgentScope基于Reactor，避免阻塞Netty线程 |
| 灰度双维度 | 不同hash seed | version和agent_gray独立计算，灵活调整 |
| data-asset版本 | apiVersion字段 | 接口契约版本化，不匹配时WARN |
| 老代码复用 | 只读流程/样式 | 提取领域知识到新系统，不引实现 |
| 编辑器 | GrapesJS | 拖拽编辑+Monaco语法高亮+8种升学组件 |
| 可观测性 | Prometheus+Grafana+AOP埋点 | 12业务指标+自动API埋点+10条告警 |

## 降级路径

```
正常: 数据完整 → 渲染成功 → PDF输出
  L1: 数据部分缺失 → 标注"暂无数据" → 继续渲染
  L2: REMOTE超时 → 返回空列表 → 标注"数据暂不可用"
  L3: 渲染失败 → 返回错误码10902
  L4: PDF生成失败 → 返回HTML供浏览器查看
全局: 所有依赖不可用 → 返回错误码 + "报告生成暂时不可用"
```

## API 调用示例

### Swagger UI
```
http://localhost:8082/swagger-ui.html
```

### 模板管理接口

```bash
# 1. 模板列表分页查询
curl "http://localhost:8082/api/admin/template/list?page=0&size=10&category=GAOKAO"
# 返回: {"code":0,"data":{"content":[...],"totalElements":1}}

# 2. 模板详情
curl "http://localhost:8082/api/admin/template/1"
# 返回: {"code":0,"data":{"id":1,"templateCode":"gaokao_v1","name":"高考报告模板"}}

# 3. 保存模板
curl -X POST "http://localhost:8082/api/admin/template/save" \
  -H "Content-Type: application/json" \
  -d '{
    "templateCode": "my_template",
    "name": "我的模板",
    "category": "GAOKAO",
    "htmlContent": "<h1>${student.name!\"-\"}</h1>",
    "status": 0,
    "dataSourceConfig": "{}"
  }'

# 4. 发布模板(灰度)
curl -X POST "http://localhost:8082/api/admin/template/publish" \
  -H "Content-Type: application/json" \
  -d '{"templateId":1,"versionGrayPercent":50,"agentGrayPercent":0}'

# 5. 变量契约分析
curl "http://localhost:8082/api/admin/template/1/variables"
# 返回: {"code":0,"data":{"status":"PASS","totalVariables":5,"variableGroups":[...]}}

# 6. 变量契约校验(不保存)
curl -X POST "http://localhost:8082/api/admin/template/validate-variables" \
  -H "Content-Type: application/json" \
  -d '{
    "templateCode": "test",
    "templateHtml": "<h1>${student.name}</h1><#list scores as s>${s.score}</#list>",
    "dataSourceConfig": "{}"
  }'
```

### 报告生成接口

```bash
# 7. 提交生成任务
curl -X POST "http://localhost:8082/api/report/generate" \
  -H "Content-Type: application/json" \
  -H "X-User-Id: 100" \
  -d '{
    "templateCode": "gaokao_v1",
    "studentId": 20001,
    "level": 2,
    "province": "北京",
    "subjectType": "物理+化学+生物"
  }'
# 返回: {"code":0,"data":{"taskId":"abc123","status":"PENDING"}}

# 8. 查询任务状态
curl "http://localhost:8082/api/report/status/abc123"
# 返回: {"code":0,"data":{"taskId":"abc123","status":"SUCCESS","pdfUrl":"..."}}

# 9. 提交评分
curl -X POST "http://localhost:8082/api/report/rate" \
  -H "Content-Type: application/json" \
  -d '{"taskId":"abc123","rating":5}'
```

### 健康检查

```bash
# Actuator Health
curl http://localhost:8082/actuator/health
# 返回: {"status":"UP","components":{"db":{"status":"UP"},"redis":{"status":"UP"}}}

# Prometheus Metrics
curl http://localhost:8082/actuator/prometheus | grep report_generate

# Grafana Dashboard
open http://localhost:3000/d/report-engine  # admin/admin
```

---

## 开发环境启动

```bash
# 1. 编译
cd diandian-parent
mvn clean install -DskipTests

# 2. 启动依赖服务 (MySQL + Redis + MinIO)
docker compose -f docker-compose.dev.yml up -d

# 3. 启动可观测性 (Prometheus + Grafana)
docker compose -f docker-compose.observability.yml up -d

# 4. 启动应用 (开发模式: 模板热更新 + SQL打印)
mvn -pl report-engine spring-boot:run -Dspring-boot.run.profiles=dev

# 5. 验证
curl http://localhost:8082/actuator/health
curl http://localhost:8082/api/admin/template/list

# 6. 打开编辑器
open http://localhost:8082/editor/index.html

# 7. 打开监控
open http://localhost:9090    # Prometheus
open http://localhost:3000    # Grafana (admin/admin)
open http://localhost:9001    # MinIO Console
```

## 指标速查

```
# 业务指标
report_generate_total              Counter   生成请求总数
report_generate_success            Counter   生成成功
report_generate_failed             Counter   生成失败
report_generate_duration           Timer     生成耗时 (50ms~30s SLA)
report_ai_token_used               Counter   AI Token消耗
report_ai_check_failed             Counter   AI校验失败
report_cache_hit / miss            Counter   缓存命中/未命中
report_active_generations          Gauge     活跃生成数
report_pdf_size                    Summary   PDF大小 (KB)
report_datasource_remote_fail      Counter   REMOTE失败
report_template_loaded             Counter   模板加载

# 自动埋点 (AOP)
report_api_calls{api,status}       Counter   API调用
report_api_duration{api}           Timer     API耗时
report_service_slow_calls          Timer     慢调用(>100ms)
report_exceptions_total{type}      Counter   异常

# JVM内置
jvm_memory_used/max_bytes          Gauge     堆内存
tomcat_sessions_active_current     Gauge     活跃Session
http_server_requests_seconds       Timer     HTTP请求耗时
```
