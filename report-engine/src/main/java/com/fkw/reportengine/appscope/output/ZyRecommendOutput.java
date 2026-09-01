package com.fkw.reportengine.appscope.output;

import java.util.List;

public record ZyRecommendOutput(
        List<AdmissionTrend> admissionTrendList,
        RecommendedVolunteer recommendedVolunteer,
        RecommendationSet recommendationSet,
        ConclusionAdvice conclusionAdvice,
        String grade,
        List<TitledText> conclusions,
        List<TitledText> tips,
        List<AbandonedReason> abandonedReasons
) {
    public record AdmissionTrend(
            String universityName,
            Object rankTrends,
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

    public record RecommendationSet(
            RecommendedVolunteer rush,
            RecommendedVolunteer steady,
            RecommendedVolunteer safety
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

    public record TitledText(
            String title,
            String text
    ) {}

    /** V0 第三刀：专家权衡后舍弃的候选校及理由（至少 2 所） */
    public record AbandonedReason(
            String universityName,
            String reason
    ) {}
}
