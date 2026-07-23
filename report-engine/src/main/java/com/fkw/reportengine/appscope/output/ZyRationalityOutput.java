package com.fkw.reportengine.appscope.output;

import java.util.Map;

public record ZyRationalityOutput(
        String overallEvaluation,
        Object rationalityCheck,
        Object batchInfo,
        Object scoreRankAnalysis
) {
    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object obj) {
        if (obj instanceof Map) return (Map<String, Object>) obj;
        return Map.of();
    }

    public String getSubjectMatch() {
        return getString(asMap(rationalityCheck), "subjectMatch");
    }
    public String getTierReasonable() {
        return getString(asMap(rationalityCheck), "tierReasonable");
    }
    public String getLackSafeVolunteer() {
        return getString(asMap(rationalityCheck), "lackSafeVolunteer");
    }
    public String getNoAdjustmentSelected() {
        return getString(asMap(rationalityCheck), "noAdjustmentSelected");
    }
    public String getMajorFocused() {
        return getString(asMap(rationalityCheck), "majorFocused");
    }
    public String getTooConcentratedRegion() {
        return getString(asMap(rationalityCheck), "tooConcentratedRegion");
    }

    private static String getString(Map<String, Object> map, String key) {
        if (map == null) return null;
        Object val = map.get(key);
        return val != null ? val.toString() : null;
    }
}
