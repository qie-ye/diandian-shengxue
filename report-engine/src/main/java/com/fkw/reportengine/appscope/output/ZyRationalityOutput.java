package com.fkw.reportengine.appscope.output;

import java.util.List;

public record ZyRationalityOutput(
        String overallEvaluation,
        RationalityCheck rationalityCheck,
        BatchInfo batchInfo,
        ScoreRankAnalysis scoreRankAnalysis
) {
    public record RationalityCheck(
            String subjectMatch,
            String tierReasonable,
            String lackSafeVolunteer,
            String noAdjustmentSelected,
            String majorFocused,
            String tooConcentratedRegion,
            String detail
    ) {}

    public record BatchInfo(
            String suggestion
    ) {}

    public record ScoreRankAnalysis(
            String levelEvaluation,
            String defeatedRate
    ) {}
}
