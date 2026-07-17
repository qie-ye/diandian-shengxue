package com.fkw.reportengine.appscope.output;

import java.util.List;

/**
 * 升学规划的结构化输出
 */
public record AiPlanOutput(
        String goal,
        List<MonthPlan> months,
        String riskWarning,
        String confidence,
        List<String> dataSources,
        List<String> emptyFields
) {
    public record MonthPlan(
            String month,
            String task,
            double targetScore,
            List<String> actions
    ) {}
}
