# 待讨论事项 — 报告模板引擎

> 日期: 2026-07-16 | 状态: 技术侧已准备好，等产品确认后继续

---

## 1. 小程序接口字段

当前 `POST /api/report/generate` 请求体：

```json
{
  "templateCode": "E1",
  "studentId": 12345,
  "userId": 1,
  "province": "广东",
  "batch": "本科批",
  "subjectType": "物理",
  "level": 2
}
```

**需要确认**：除了以上字段，是否需要传入以下数据：

| 字段 | 用途 | 谁提供 |
|------|------|--------|
| `scores` | 历次考试成绩（总分/单科） | 小程序 |
| `rank` | 省排名 | data-asset 计算 |
| `universities` | 冲稳保推荐院校列表 | data-asset 算法 |
| `aspirationList` | 用户自拟志愿方案 | 小程序 |
| `policies` | 院校录取政策 | data-asset |
| `admissionData` | 院校历史录取数据 | data-asset |

或：report-engine 通过 AgentScope @Tool 从 data-asset API 实时查询？

---

## 2. 志愿梯度评估（第3章）

**场景**：用户在小程序提交了自己排的志愿方案（院校A→B→C→D）。

**需要确认**：
- 这个评估是 report-engine Agent 分析（冲稳保比例/志愿间距/滑档风险）？
- 还是 data-asset 已经做了，我们只展示结论？

---

## 3. 录取概率预估（第6章）

**需要确认**：
- 概率数值（如"华中科大 30%"）是 data-asset 计算好传过来，我们只做格式化？
- 还是 report-engine Agent 基于历史录取数据和当前排名自己推算？

---

## 4. 专业方向建议（第4章）

**需要确认**：
- 选科匹配度分析由谁做？
- 就业前景数据从哪里来？
- 是 Agent 基于传入的学科成绩 + 选科组合做自由分析，还是有结构化的参考数据？

---

## 5. 省份规则数据来源

当前方案：`ProvinceRuleService` 从 `gk_aspiration_rule` / `zsgk_batch` 直接查数据库，注入 Agent 的 sysPrompt。

**需要确认**：
- 这个方案是否可行？
- 还是省份规则应该由小程序/data-asset 作为参数传入？
- 数据库表结构/data 准确性由谁维护？

---

## 6. 8个章节的 AI Prompt

当前 V4 seed 数据的 `default_prompt` 是通用版。需要按业务需求重写。

**需要确认**：
- 谁负责提供最终的 Prompt 文案？
- Prompt 由运营在管理后台编辑，还是开发直接写入种子数据？

---

## 7. 模板和 Section Type 对应关系

当前 6 种 Section Type：`ai_advice` / `ai_analysis` / `ai_summary` / `ai_plan` / `data_table` / `static_text`

8 个章节暂定映射：

| 章节 | Section Type | 说明 |
|------|:---:|------|
| 成绩定位分析 | ai_analysis | Agent 分析 |
| 冲稳保院校推荐 | ai_advice | Agent 生成推荐理由 |
| 志愿梯度评估 | ai_advice | 待确认 |
| 专业方向建议 | ai_analysis | 待确认 |
| 填报策略指导 | ai_summary | 等待确认 |
| 录取概率预估 | ai_analysis | 待确认 |
| 家长行动指南 | static_text | 静态文案 |
| 下一步行动清单 | ai_plan | Agent 规划 |

---

## 当前可推进的事项（不依赖以上确认）

- [x] AgentScope 2.0 + DeepSeek 集成
- [x] 批次感知路由（本科/专科/提前批/军检/通用）
- [x] 省份规则动态加载（ProvinceRuleService 从 DB）
- [x] 结构化输出 ReportOutput Record
- [x] 防幻觉三层设计
- [x] 端到端验证（demo_ai 模板 + 结构化输出 → 格式化 HTML 报告）
- [x] HTML 在线展示流程（htmlPreview）
- [ ] 全国省份扩展（广东验证通过后）
- [ ] 小程序联调

---

## 8. 数据来源分类（已解决）

> 2026-07-16 澄清：report-engine 不自行查询学生数据，数据分类如下：

| 类别 | 来源 | Agent 处理 |
|------|------|-----------|
| 学生信息/成绩/排名/推荐院校/志愿表 | 小程序 + data-asset → dataContext | **直接使用** |
| 招生规则/省控线/院校层次/批次信息 | DB（ProvinceRuleService 注入 sysPrompt） | **被动接收** |
| 院校详情补充 | UniversityTools 查 DB | **按需查询** |

## 9. HTML → PDF 方案（已确定）

> 2026-07-16 确定：保持 OpenHTMLToPDF，原因：
> - 报告 HTML 结构简单（标题/表格/文本），CSS2 够用
> - 零部署依赖，Docker 只加字体
> - 并发友好（线程池内执行）
> - 如果将来需要复杂 CSS3 → 升级到 Puppeteer（跳过 wkhtmltopdf）

## 10. 报告输出流程（已确定）

```
AgentScope call(msgs, ReportOutput.class)  ← 结构化输出
  → JSON 解析为 Map                         ← ReportGenerationService.parseAiJson()
  → FreeMarker 解析 ${ai.scoreAnalysis}     ← 结构化渲染
  → HTML 在线展示                            ← htmlPreview
  → 用户点下载 → PDF                         ← PdfGenerator.generate(html)
```

## 11. 数据服务模块（待启动）

> data-asset 开发尚未开始，后续需要对接：
> - 冲稳保算法接口
> - 院校录取数据查询接口
> - 省排名换算接口
