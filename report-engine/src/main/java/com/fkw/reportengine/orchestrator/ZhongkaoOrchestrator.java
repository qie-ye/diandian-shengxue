package com.fkw.reportengine.orchestrator;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
public class ZhongkaoOrchestrator implements ModuleDataOrchestrator {

    private static final String MODULE_CODE = "ZHONGKAO";

    @Override
    public String getModuleCode() {
        return MODULE_CODE;
    }

    @Override
    public Mono<Map<String, Object>> orchestrate(Map<String, Object> params) {
        log.info("[ZhongkaoOrchestrator] 中考编排器(存根), params keys={}", params.keySet());
        Map<String, Object> result = new HashMap<>(params);
        result.put("moduleCode", MODULE_CODE);
        return Mono.just(result);
    }
}
