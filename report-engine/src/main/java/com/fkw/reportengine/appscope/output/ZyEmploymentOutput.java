package com.fkw.reportengine.appscope.output;

public record ZyEmploymentOutput(
        String majorEmploymentAnalysis,
        EmploymentTrend employmentTrend
) {
    public record EmploymentTrend(
            String overallTrend
    ) {}
}
