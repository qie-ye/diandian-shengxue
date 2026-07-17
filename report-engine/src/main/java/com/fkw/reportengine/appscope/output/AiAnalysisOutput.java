package com.fkw.reportengine.appscope.output;

import java.util.List;

/**
 * 学情分析的结构化输出
 */
public record AiAnalysisOutput(
        String overview,
        List<SubjectAnalysis> subjects,
        String trend,
        String confidence,
        List<String> dataSources,
        List<String> emptyFields
) {
    public record SubjectAnalysis(
            String name,
            double score,
            double vsGradeAvg,
            String level
    ) {}
}
