package com.fkw.reportengine.appscope.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class ResultCollector {

    private final Map<String, Object> results = new ConcurrentHashMap<>();

    public void collect(String toolName, Object result) {
        results.put(toolName, result);
        log.debug("[ResultCollector] collected: tool={}, type={}",
            toolName, result != null ? result.getClass().getSimpleName() : "null");
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> mergeToDataMap() {
        Map<String, Object> dataMap = new ConcurrentHashMap<>();

        results.forEach((toolName, result) -> {
            String varName = mapToolToVariable(toolName);
            dataMap.put(varName, result);
        });

        log.debug("[ResultCollector] merged: {} tools -> {} vars",
            results.size(), dataMap.size());

        return dataMap;
    }

    private String mapToolToVariable(String toolName) {
        return switch (toolName) {
            case "query_student_profile" -> "student";
            case "query_score_history" -> "scores";
            case "query_aspiration_list" -> "aspirationList";
            case "query_admission_data" -> "admissionData";
            case "query_chong_wen_bao" -> "recommendList";
            default -> toolName;
        };
    }

    public void clear() {
        results.clear();
    }

    public Map<String, Object> getRawResults() {
        return new ConcurrentHashMap<>(results);
    }

    public static Map<String, Object> emptyResult(String dataType) {
        return Map.of(
            "_empty", true,
            "_source", "tool",
            "_message", dataType + "暂无数据"
        );
    }

    public static <T> List<T> emptyList(String dataType) {
        log.debug("[ResultCollector] {} empty list", dataType);
        return Collections.emptyList();
    }
}
