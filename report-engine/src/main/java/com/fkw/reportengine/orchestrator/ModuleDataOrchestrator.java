package com.fkw.reportengine.orchestrator;

import reactor.core.publisher.Mono;

import java.util.Map;

public interface ModuleDataOrchestrator {

    String getModuleCode();

    Mono<Map<String, Object>> orchestrate(Map<String, Object> params);

    default boolean supports(String moduleCode) {
        return getModuleCode().equalsIgnoreCase(moduleCode);
    }
}
