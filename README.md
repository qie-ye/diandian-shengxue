# 点点升学 · AI 报告模板引擎

> 一次大考之后，10 分钟把"全省坐标"讲清楚 —— 面向 K12 与高考的家庭版升学报告引擎。

**点点升学（点点择校）** 是一套以 **AI 报告生成** 为核心的升学服务平台：用结构化数据 + 大模型 Agent 分析 + 模板渲染引擎，把学生成绩、位次、省控线、院校数据自动加工成一份份可直接打印 / 分享的 PDF 诊断报告 —— 从高一学业定位（D1），到高三志愿填报分析（E1）、志愿 AI 诊断（ZY），再到学情诊断、选科建议、多元升学评估，全部开箱即用。

| 核心事实 | 数值 |
|---|---|
| 报告类型 | D1 学业定位 / E1 志愿填报 / ZY 志愿诊断 / 学情诊断 / 选科 / 多元升学 |
| 代码规模 | report-engine 210+ Java 文件、137 个 Flyway 数据库迁移 |
| AI 框架 | AgentScope Java 2.0.0-GA（DeepSeek / Qwen 多 Provider 网关） |
| PDF 引擎 | 双引擎：OpenHTMLToPDF + Chromium(Playwright)，外置瘦身 177MB |
| 灰度发布 | `hash(userId + templateCode + dimension) % 100` 双维度（VERSION + AGENT） |
| 线上形态 | 微信小程序 + web-admin 管理后台 + app-service 网关（阿里云 ECS） |

---

## 产品截图

报告从「数据 → AI 分析 → 模板渲染 → PDF」全自动生成，下面是几张真实产出的报告页：

| 高一学业定位诊断报告（D1） | 高考志愿填报分析报告（E1） | 志愿 AI 诊断报告（ZY） |
|---|---|---|
| ![D1 封面](docs/screenshots/g1-chromium-clean_p1.png) | ![E1 封面](docs/screenshots/e1-chromium-v99_p1.png) | ![ZY 封面](docs/screenshots/report_78b1227c_p1.png) |

<details>
<summary>展开查看更多报告内页</summary>

| D1 能力分析页 | D1 建议页 | 高一报告打印版 | 志愿分析内页 |
|---|---|---|---|
| ![D1 内页](docs/screenshots/g1-chromium-clean_p3.png) | ![D1 建议](docs/screenshots/g1-chromium-clean_p7.png) | ![高一打印版](docs/screenshots/high1_report_print_p1.png) | ![E1 内页](docs/screenshots/e1-chromium-v99_p4.png) |

</details>

---

## 项目背景与痛点

传统升学规划咨询（机构一对一）成本高、周期长、信息不透明。家庭拿到成绩后最迫切的问题是：

- 这次考试我的孩子到底处在全省什么位置？
- 差距在哪、下一步该练什么？
- 这个分数能冲哪些学校、稳哪些学校、保哪些学校？

本项目的回答是：**把升学顾问的判断逻辑产品化** —— 数据接入（成绩 / 位次 / 省控线 / 招生计划）→ Agent 按规则 + 提示词做分析 → 模板引擎渲染出排版精美的 PDF，10 分钟内交付。

---

## 核心特性

- **报告模板引擎**：FreeMarker 2.3.34 模板 + `StrictUndefined` 严格模式，模板与数据完全解耦，新增报告类型无需改代码
- **数据源适配器（DataSource Adapter）**：
  - `BUILTIN` 内置函数适配器（内置函数计算：位次换算、省控线三年对比、目标优先级）
  - `SQL_LOCAL` 本地 SQL 适配器（仅 SELECT + 表前缀 `t_report_` / `v_report_` + WHERE 告警三道安全关）
  - `REMOTE` 远程 HTTP 适配器（对接 data-asset 数据资产服务：`gradient_assessment` / `strategy_guide` / `probability_estimate` / `major_admission_history` / `score_rank` 等接口）
- **AI Agent 分析层**（AgentScope Java 2.0.0-GA）：
  - 通用 Agent（`GenericPromptAgent`）+ 专用编排器（`GenericAgentOrchestrator` / `ZyDiagnosisOrchestrator`）
  - 4 个业务 Agent 配置：`dysx`（多元升学）/ `sxpg`（升学评估）/ `xkpt`（选科）/ `xqzd`（学情诊断）+ 志愿诊断链路（合理性诊断 / 就业市场分析 / 专业洞察 / 推荐总结 3-Agent 协作）
  - 角色编排：D1 报告三 Agent 并行（数据分析 + AG-02 班主任建议 + AG-04 结论撰写），`AG-01` 分段注入映射落库
  - **防幻觉三层设计**：结构化输出 `call(OutputClass)` + 数据先行（先查数据再让模型分析）+ `FormatCheck` 格式校验（失败重试 1 次 → 兜底 `fallback_text`）
  - 4 层 Middleware 注册顺序固定：`FormatCheck → IncrementalFix → TokenMetric → BizEvent`
  - Token 预算：单报告 < 8,000 token，每用户每日 < 50,000
- **PDF 双引擎**：OpenHTMLToPDF（轻量）+ Chromium Playwright（复杂图表），driver-bundle 外置瘦身 371MB → 177MB
- **灰度发布**：按 `userId + templateCode` 哈希双维度灰度（模板版本 VERSION + AI Agent），平滑上线、随时回滚
- **可观测性**：AOP 埋点 + 12 个业务指标 + Prometheus + Grafana 仪表盘（grafana-dashboard.json 开箱即用）
- **任务可靠性**：卡死任务定时清扫（DB + Redis 双写）、5 秒幂等（同一 taskId 返回同一结果）、异步回调不阻塞
- **管理后台 web-admin**：Vue3 + Element Plus + Monaco Editor（提示词 / 模板在线编辑）+ ECharts（数据可视化）+ vuedraggable（组件编排）

---

## 报告体系

| 模板 | 类型 | 面向人群 | 核心内容 |
|---|---|---|---|
| `shengxue_G1` | D1 学业定位诊断 | 高一 | 全省坐标、能力雷达图、科目均衡性、AG-02 班主任建议、AG-04 结论 |
| `gaokao_e1` | E1 志愿填报分析 | 高三 | 冲稳保梯度、省控线三年对比、院校 / 专业推荐、就业薪酬披露 |
| 志愿诊断（ZY） | 志愿 AI 诊断 | 高三 | 志愿合理性诊断、就业市场分析、专业洞察、推荐总结 |
| 学情诊断（D1） | 学情诊断 | 各年级 | 学习画像、金字塔模型、目标优先级 |
| 选科（XK） | 选科建议 | 高一 | 选科组合评估、专业方向映射 |
| 多元升学（DS） | 多元升学评估 | 各年级 | 综合评价 / 强基等多元路径评估 |

---

## 技术栈

| 层次 | 选型 |
|---|---|
| 语言 / 框架 | Java 21 · Spring Boot 4.1.0 |
| 存储 | MySQL 8.0 + Flyway（137 个迁移）· Redis 7 · MinIO（对象存储）· Caffeine 3.2.4（本地缓存） |
| AI | AgentScope Java 2.0.0-GA · DeepSeek / Qwen（DashScope）多 Provider |
| 模板 / PDF | FreeMarker 2.3.34 · OpenHTMLToPDF · Chromium (Playwright) |
| 前端 | Vue 3 + Vite 8 + Element Plus 2.14 + Monaco Editor + ECharts + Pinia |
| 运维 | Docker Compose · Grafana + Prometheus · Nginx（`/app-api/report/*` 网关路由） |

---

## 系统架构

```mermaid
flowchart LR
    subgraph 客户端
        A[微信小程序] -->|/api/report/*| B[app-service<br/>:8083 网关]
        C[web-admin 管理后台] -->|/api/admin/*| B
    end
    B --> D[report-engine<br/>:8081 核心引擎]
    D --> E[(MySQL fkw_ava<br/>+ Flyway V1–V137)]
    D --> F[(Redis 7)]
    D --> G[(MinIO<br/>报告 PDF 存储)]
    D -->|DataSourceAdapter| H[data-asset 数据资产<br/>:8082 SQL/HTTP 接口]
    D -->|AgentScope Java| I[DeepSeek / Qwen<br/>多 Provider 网关]
    D -->|FreeMarker + PDF| J[OpenHTMLToPDF /<br/>Chromium Playwright]
    G -->|下载 PDF| A
```

**报告生成主链路**：小程序/后台下单 → app-service 校验鉴权 → report-engine 幂等受理（5s 返回同一 taskId）→ 数据装配（SQL_LOCAL + REMOTE 数据源）→ Agent 并行分析（防幻觉三层）→ FreeMarker 渲染 HTML → Chromium/OpenHTMLToPDF 出 PDF → 上传 MinIO → 回调小程序 → `uni.openDocument()` 打开。

---

## 工程亮点

1. **SQL 安全三关**：仅 SELECT + 表前缀白名单（`t_report_` / `v_report_`）+ 缺少 WHERE 条件告警，防止模板注入
2. **防幻觉三层**：结构化输出约束 + 数据先行 + 格式校验重试，AI 结果不可靠时自动降级到 `fallback_text` 兜底
3. **双维度灰度**：`hash(userId + templateCode + dimension) % 100`，模板版本和 AI Agent 分别灰度，可精确回滚
4. **模板迭代快**：提示词 v13 逐科差异化，根治"九科同质化"；模板 / 组件 / 提示词全部数据库驱动，管理后台在线编辑
5. **可审计**：AOP 埋点 + 12 业务指标 + 链路追踪 `X-Trace-Id`，Grafana 仪表盘一键导入
6. **降级优先**：失败可降级（fallback）、异步不阻塞、卡死任务自动清扫（DB + Redis 双写兜底）

---

## 项目结构

```
点点择校（方案）/
├── diandian-parent/          # 后端主工程（Spring Boot 多模块）
│   ├── report-engine/        # 核心引擎：模板 / 数据源 / Agent / 渲染 / PDF
│   │   ├── admin-web/        # 管理后台前端构建产物（Vue3 + Element Plus）
│   │   └── src/main/java/com/fkw/
│   │       ├── datasource/   # 数据源适配器（BUILTIN / SQL_LOCAL / REMOTE）
│   │       ├── agent/        # AgentScope 集成、编排器、Prompt 目录
│   │       ├── appscope/     # Agent 配置、提示词目录、输出模型
│   │       ├── render/       # FreeMarker 渲染 + PDF 生成
│   │       ├── admin/        # 管理后台 API（模板 / 组件 / 提示词 / 专家包 / 审核）
│   │       ├── report/       # 用户端报告 API（生成 / 状态 / 进度）
│   │       └── metrics/      # 12 个业务指标 + AOP 埋点
│   ├── web-admin/            # 管理后台前端源码（Vue3 + Vite + Element Plus）
│   ├── docker-compose.dev.yml
│   └── 文档归档/             # 01 总体规划 … 10 示例演示报告（含真实报告 PDF）
└── README.md
```

---

## 快速开始（本地开发）

前置：JDK 21 · Maven · Docker（MySQL 8 / Redis 7 / MinIO）

```bash
# 1. 配置环境变量（敏感信息不入库，拷贝后填写）
cp .env.example .env

# 2. 启动基础设施
docker-compose -f docker-compose.dev.yml up -d

# 3. 构建
mvn clean install -DskipTests

# 4. 单机模式启动（report-engine 一体化）
java -jar report-engine/target/report-engine.jar --spring.profiles.active=monolith

# 5. 验证
curl http://localhost:8081/actuator/health
```

> 注：实际部署为拆分模式 —— nginx `ai.fankewei.cn` → `/app-api/report/*` → app-service(:8083) → report-engine(:8081) → MySQL / data-asset(:8082) / DeepSeek / MinIO(:9000)。

---

## API 示例

**模板管理（管理后台）**

```http
GET  /api/admin/template/list            # 模板列表
GET  /api/admin/template/detail?id=1     # 模板详情（含变量 / 版本）
POST /api/admin/template/save            # 保存模板
POST /api/admin/template/publish         # 发布模板（触发灰度）
GET  /api/admin/template/variables       # 模板变量定义
POST /api/admin/template/validate-variables  # 校验变量

# 统一响应格式
{ "code": 0, "message": "ok", "data": { ... } }
```

**报告生成（用户端）**

```http
POST /api/report/generate    # 提交生成任务
POST /api/report/status      # 查询任务状态（5s 内重复请求幂等返回）
POST /api/report/rate        # 报告满意度评价

# 生成链路：受理 → 数据装配 → AI 分析 → 模板渲染 → PDF → MinIO
```

---

## 运行环境与合规说明

- 报告中的学生数据均为演示 / 脱敏数据；就业薪酬内容按合规要求披露。
- 敏感配置（数据库口令、MinIO 凭证、模型 API Key、内部 Token）只存在于本地 `.env`，仓库不提交。
- 本仓库为私有项目同步，公开内容已过滤内部地址与密钥。

---

## License

Internal / Private. 仅供学习交流，请勿用于商业用途。
