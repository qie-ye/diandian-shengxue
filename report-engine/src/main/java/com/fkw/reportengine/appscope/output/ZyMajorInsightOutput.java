package com.fkw.reportengine.appscope.output;

import java.util.List;

public record ZyMajorInsightOutput(
        List<MajorInsight> majorInsights
) {
    public record MajorInsight(
            String majorName,
            String thresholdText,
            String subjectBridgeText,
            String careerPathText,
            String riskCheckText
    ) {}
}
