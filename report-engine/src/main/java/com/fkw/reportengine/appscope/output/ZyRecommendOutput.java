package com.fkw.reportengine.appscope.output;

import java.util.List;

public record ZyRecommendOutput(
        List<AdmissionTrend> admissionTrendList,
        RecommendedVolunteer recommendedVolunteer,
        ConclusionAdvice conclusionAdvice
) {
    public record AdmissionTrend(
            String universityName,
            List<RankTrend> rankTrends,
            String analysis
    ) {}

    public record RankTrend(
            int year,
            double rank
    ) {}

    public record RecommendedVolunteer(
            String volunteerCode,
            String universityName,
            String majorName,
            double admissionRate,
            String comment
    ) {}

    public record ConclusionAdvice(
            String overallSummary,
            Object suggestions
    ) {
        public String getSuggestionsText() {
            if (suggestions == null) return null;
            if (suggestions instanceof String s) return s;
            if (suggestions instanceof List<?> list) {
                return String.join("；", list.stream().map(Object::toString).toList());
            }
            return suggestions.toString();
        }
    }
}
