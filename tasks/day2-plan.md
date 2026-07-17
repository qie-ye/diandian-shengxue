# 报告模板引擎 · 第二天讨论与改进计划

> 日期: 2026-07-16 | 状态: 技术验证完成，待业务确认后细化

---

## 一、已完成（技术侧）

| 模块 | 内容 | 验证 |
|------|------|:--:|
| AgentScope 2.0 | ReActAgent + DeepSeek API | ✅ 真实调用成功 |
| 结构化输出 | `call(msgs, ReportOutput.class)` → JSON Schema 约束 | ✅ key 名稳定 |
| FreeMarker 渲染 | JSON→Map→结构化 HTML | ✅ 8章节报告生成 |
| 批次路由 | 本科批/专科批/提前批/军检 独立 Agent | ✅ sysPrompt 定制 |
| 省份规则 | ProvinceRuleService 查 DB 注入 sysPrompt | ✅ 广东数据验证 |
| 院校查询 | UniversityTools @Tool 查院校层次 | ✅ DB 查询可用 |
| 并发 | ReActAgent 单例 + RuntimeContext 隔离 | ✅ 10并发测试通过 |
| 防幻觉 | 结构化输出 + 数据先行 + JSON 校验 | ✅ 三层就绪 |

---

## 二、数据责任划分（待确认）

```
┌─────────────────────────────────────────────────────┐
│ data-asset / 小程序 提供（report-engine 直接渲染）    │
│  ① 成绩定位: 排名、院校层次                           │
│  ② 冲稳保推荐: 院校列表+概率+理由                      │
│  ③ 志愿梯度评估: 比例/间距/滑档/改进                   │
│  ⑤ 填报策略: 原则+误区+省份规则                        │
│  ⑥ 录取概率预估: 三层概率+风险+措施                     │
├─────────────────────────────────────────────────────┤
│ report-engine Agent 生成                            │
│  ④ 专业方向建议: 选科匹配+就业前景                     │
│  ⑦ 家长行动指南: 协助要点+避免事项                     │
│  ⑧ 下一步行动清单: 出分前/后/填报前                     │
└─────────────────────────────────────────────────────┘
```

**测试阶段**：data-asset 未就绪时，用 BUILTIN demo 数据（`demoRecommendList`/`demoGradient`/`demoStrategy`/`demoProbability`）模拟。

---

## 三、待确认事项（明天讨论）

| # | 问题 | 优先级 |
|---|------|:--:|
| 1 | POST 接口字段——`GenerateRequest` 需不需要加 `recommendList`/`gradientAssessment`/`strategyGuide`/`probabilityEstimate` 字段？还是 report-engine 通过 API 调 data-asset 获取？ | **高** |
| 2 | data-asset 接口契约和时间线——什么时候能联调？ | **高** |
| 3 | 8 个章节的 Prompt 谁写最终版——运营通过管理后台编辑，还是开发写入 V4 seed 数据？ | **中** |
| 4 | Section Type 映射——当前的 6 种 Type 够不够？要不要新增？ | **中** |
| 5 | 知识库建设——网络搜索方案具体怎么做？测试阶段先接搜索 API，后期建知识库替代？ | **中** |
| 6 | 报告 HTML 样式——谁提供最终版设计稿？ | 低 |

---

## 四、当前模板渲染流程

```
POST /api/report/generate
  body: { templateCode, studentId, province, batch, subjectType, level
          [+ recommendList, gradientAssessment, strategyGuide, probabilityEstimate] }
    │
    ├── TemplateService.load() → 三级缓存
    ├── DataSourceAdapter.fetch() → dataContext {student, scores, recommendList, ...}
    ├── FreeMarker 渲染基础 HTML（data-asset 提供的章①②③⑤⑥）
    ├── AgentScopeBridge → AgentScope ReActAgent → 生成章④⑦⑧
    ├── parseAiJson() → ai 对象注入 dataContext
    ├── FreeMarker 二次渲染 → 完整 HTML（含 AI 内容）
    └── htmlPreview 返回前端 ✓ / 用户下载 → PDF ⚠待修
```

---

## 五、明天改进计划

### 5.1 模板完善
- [ ] data-asset 章节数据从 `dataContext` 正确映射到模板变量
- [ ] 测试所有 8 个章节的渲染效果
- [ ] 调整 HTML 样式（当前 CSS 为临时版本）

### 5.2 Agent Prompt 精调
- [ ] 确认 ④⑦⑧ 的输出质量标准
- [ ] 根据标准调整 sysPrompt 细节
- [ ] 验证多轮生成的输出一致性

### 5.3 PDF 生成修复
- [ ] 排查 OpenHTMLToPDF 字体加载问题
- [ ] 确认 `simsun.ttc` 在 JAR 内可读
- [ ] 实现下载接口 `POST /api/report/pdf/{taskId}`

### 5.4 数据源对接
- [ ] 整理 data-asset 需要的接口清单
- [ ] 确定 `GenerateRequest` 最终字段
- [ ] 更新 BUILTIN demo 数据为真实格式

### 5.5 知识库/搜索方案
- [ ] 评估测试阶段接入网络搜索的方案
- [ ] 规划知识库建设路径

---

## 六、待办清单

```
□ 1. 确认 data-asset 接口字段与时间线
□ 2. 确定 GenerateRequest 最终字段（加 recommendList/gradientAssessment/strategyGuide/probabilityEstimate）
□ 3. 确定 ④⑦⑧ 的 Prompt 最终版（谁写）
□ 4. 确定 Section Type 是否够用
□ 5. 确定测试阶段搜索方案
□ 6. 修复 PDF 生成（字体加载）
□ 7. 精调 Agent Prompt 提升内容质量
□ 8. 完善模板 HTML 样式
□ 9. 补充集成测试（完整 8 章节渲染）
```
