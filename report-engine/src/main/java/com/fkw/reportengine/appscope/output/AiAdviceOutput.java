package com.fkw.reportengine.appscope.output;

import java.util.List;

/**
 * AI升学建议的结构化输出 — 防幻觉第一层(生成约束)
 *
 * AgentScope call(msgs, AiAdviceOutput.class, ctx) 自动注入JSON Schema约束，
 * 从token层面杜绝格式错误。
 */
public record AiAdviceOutput(
        String content,
        List<RecommendedUniversity> universities,
        String keyTakeaway,
        String confidence,
        List<String> dataSources,
        List<String> emptyFields
) {
    public record RecommendedUniversity(
            String name,
            String tier,
            double probability,
            String source
    ) {}
}
