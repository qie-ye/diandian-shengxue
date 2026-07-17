# 报告模板引擎 · AgentScope 2.0 对齐修复计划

> 版本: V2.1 | 日期: 2026-07-16 | 状态: 8章节报告完整生成验证通过

---

## 一、已完成总结

### 1.1 基础设施
- [x] AgentScope 2.0 + DeepSeek API 验证（62KB token/session, maxIters=10）
- [x] Redisson RLock 分布式锁（替代 SET NX, watchdog 自动续期）
- [x] workspace 骨架（10文件: skills/subagents/knowledge/AGENTS.md）
- [x] 密码移除 → `${DB_PASSWORD}` 环境变量
- [x] V4__init_section_type.sql 种子数据对齐（6种Type: ai_advice/analysis/summary/plan/data_table/static_text）

### 1.2 AgentScope 核心集成
- [x] 删除16个假推理文件（HookChain/ConcurrentInference/Probe/Dispatcher/10个Hook）
- [x] `ReActAgent.builder()` 单例 + `RuntimeContext(userId, sessionId)` 会话隔离
- [x] `AgentScopeBridge` 门面层（数据先行注入 + 批次路由 + Agent调度）
- [x] `ReportAgentBuilder`：4个独立Agent实例 + 5种批次路由
- [x] `DataQueryTools` + `UniversityTools` → Toolkit 注册到 Agent
- [x] `ProvinceRuleService`：从 DB 动态加载省份招生规则（广东已验证）

### 1.3 防幻觉三层设计
- [x] 第一层(生成约束): `call(msgs, OutputClass.class)` → 结构化输出
- [x] 第二层(数据注入): 适配器采集 → dataContext → prompt → Agent只引用不编造
- [x] 第三层(事后防线): `validateAiContent()` → JSON校验 + markdown清洗

### 1.4 智能增强
- [x] 4个 Output Record（AiAdvice/AiAnalysis/AiSummary/AiPlan, 含 source/confidence/emptyFields）
- [x] 3个子Agent独立实例（policy/trend/matcher, 各含定制sysPrompt）
- [x] 5种批次路由（本科/专科/提前批/军检提前/通用）
- [x] Skill 加载：3个省 SKILL.md → sysPrompt 注入（兜底）
- [x] ProvinceRuleService：gk_aspiration_rule + zsgk_batch + gk_college_info → 真实数据

### 1.5 架构增强
- [x] `TemplateAutoConfigurator`（运营选Type → 自动填Prompt/Schema/兜底）
- [x] `Redisson RLock`（submitGenerate 分布式锁）
- [x] `ReportAuditService` 接入生成管道
- [x] `GaokaoOrchestrator` 改为 Mono.zip 并行
- [x] 全模块嵌套审查：全部 ≤2层, 方法 ≤80行, 无Lambda嵌套

### 1.6 测试
- [x] 68 tests pass: 集成5用例 + 并发10并发 + 原有测试 + AgentScope验证
- [x] `mvn compile` BUILD SUCCESS

### 1.7 文档
- [x] AGENTS.md（项目根 + workspace）
- [x] 开发对照手册.md §10（Hook→Middleware, 防幻觉三层, 嵌套约束）
- [x] AI开发约束方案.md §三（Hook→Middleware）
- [x] 架构设计文档.md §十（Hook→防幻觉三层）
- [x] AgentScope替换方案.md §6（Hook→Middleware标注）

---

## 二、下一阶段：端到端验证

### 2.1 广东试点验证（P0, 1-2天）

**目标**: 用真实广东数据走完整链路

```
POST /api/report/generate
  body: {
    templateCode: "A1",
    studentId: <真实学生ID>,
    province: "广东",
    batch: "本科批",          ← 小程序传
    subjectType: "物理",
    level: 2
  }
    │
    ▼ 完整链路
  数据采集 → ProvinceRuleService(广东规则+省控线+院校)
          → AgentScopeBridge(数据先行注入)
          → buildByBatch("本科批") → BENKE Agent
          → Agent调用UniversityTools查院校层次
          → 结构化输出 → FreeMarker → OWASP → PDF
```

**验收**:
- [ ] Agent 生成内容引用真实院校层次（如"中山大学(985/211/双一流)"）
- [ ] Agent 引用真实省控线（如"2026年物理类本科线425分"）
- [ ] JSON 格式合法，无 markdown 包裹
- [ ] 报告 PDF 可生成

### 2.2 全国扩展（P1, 1天）

广东模式验证通过后：

- [ ] 检查 `gk_aspiration_rule` 表覆盖省份数
- [ ] 检查 `zsgk_batch` 表数据完整性
- [ ] `ProvinceRuleService` 自动适配所有省份
- [ ] SKILL.md 按需补充省份特有规则

### 2.3 小程序联调（P1, 1-2天）

- [ ] 前端接 `/api/report/generate`（含 batch 字段）
- [ ] 前端轮询 `/api/report/status/{taskId}`
- [ ] 前端下载 `/api/report/pdf/{fileId}`

---

## 三、架构快照

```
小程序 POST generate { templateCode, studentId, province, batch, subjectType, level }
    │
    ▼
ReportUserController
    │
    ▼
ReportGenerationService.submitGenerate()
    ├── Redisson RLock (幂等)
    ├── 能量豆预扣
    └── executeGenerate() → Reactive管道
         │
         ├── DataSourceAdapter (SQL/REMOTE/BUILTIN) → dataContext {
         │      province, batch, subjectType,
         │      student, scores, universities, ...
         │   }
         │
         ├── AgentScopeBridge → 按 batch 路由:
         │      "本科批"       → BENKE Agent
         │      "专科批"       → ZHUANKE Agent
         │      "提前批"       → EARLY Agent (含军检/非军检)
         │      每个Agent = sysPrompt(batch规则+省份规则) + Toolkit(DataQuery+University)
         │   │
         │   ├── 防幻觉1: StructuredOutput
         │   ├── 防幻觉2: dataContext 先行注入
         │   └── 防幻觉3: validateAiContent()
         │
         └── FreeMarker → OWASP → OpenHTMLToPDF → MinIO
```

## 四、延后项（P2）

| # | 内容 | 原因 |
|---|------|------|
| 1 | Middleware (AgentScope 2.0 MiddlewareBase) | API 路径待确认，校验在 Service 层执行 |
| 2 | Skill ClasspathRepository | 当前使用 SkillLoader 手动加载，功能等价 |
| 3 | zsgk_score_rank 一分一段表接入 | 数据库有数据(3624条)，Agent 可通过 UniversityTools 查询 |
| 4 | gk_college_admission/ gk_university_admission 数据接入 | 表为空，待 data-asset 团队填充 |
