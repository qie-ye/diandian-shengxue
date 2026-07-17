package com.fkw.reportengine.appscope.output;

import java.util.List;

/**
 * 报告结构化输出 — 只包含 report-engine Agent 生成的部分
 *
 * data-asset 提供的数据（①②③⑤⑥）直接从 dataContext 渲染，不经过 Agent。
 */
public record ReportOutput(
        // ④ 专业方向建议（Agent生成）
        MajorSuggestions majorSuggestions,

        // ⑦ 家长行动指南（Agent生成）
        String parentGuide,

        // ⑧ 下一步行动清单（Agent生成）
        List<ActionItem> actionPlan,

        // 省份规则提醒（Agent基于ProvinceRuleService数据生成）
        String provincialNote,

        String dataIntegrity
) {
    public record MajorSuggestions(
            String matchAnalysis,
            List<String> strengthMajors,
            List<String> considerMajors,
            List<String> avoidMajors,
            String employmentOutlook
    ) {}

    public record ActionItem(
            String phase,
            String task
    ) {}
}
