package com.fkw.reportengine.orchestrator;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import reactor.core.publisher.Mono;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrchestratorRegistry {

    private final List<ModuleDataOrchestrator> orchestrators;

    @PostConstruct
    public void init() {
        log.info("[OrchestratorRegistry] 已注册{}个编排器: {}",
                orchestrators.size(),
                orchestrators.stream().map(ModuleDataOrchestrator::getModuleCode).toList());
    }

    public ModuleDataOrchestrator resolve(String moduleCode) {
        var def = defaultOrchestrator();
        return orchestrators.stream()
                .filter(o -> o.supports(moduleCode))
                .findFirst()
                .orElse(def);
    }

    private ModuleDataOrchestrator defaultOrchestrator() {
        return new ModuleDataOrchestrator() {
            @Override
            public String getModuleCode() {
                return "DEFAULT";
            }

            @Override
            public Mono<Map<String, Object>> orchestrate(Map<String, Object> params) {
                log.warn("[OrchestratorRegistry] 使用默认编排器, params={}", params);
                return Mono.just(params);
            }
        };
    }
}
