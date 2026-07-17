package com.fkw.reportengine.appscope.output;

import java.util.List;

/**
 * 报告摘要的结构化输出
 */
public record AiSummaryOutput(
        List<String> points,
        double overallScore,
        String confidence,
        List<String> dataSources,
        List<String> emptyFields
) {}
