package com.fkw.reportengine.orchestrator;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import reactor.core.publisher.Mono;

/**
 * 编排器注册中心
 *
 * 自动发现所有 ModuleDataOrchestrator 实现，按 moduleCode 路由到对应的编排器。
 * 无匹配时使用默认编排器（直接透传参数）。
 *
 * 注册模式: Spring自动注入所有 ModuleDataOrchestrator Bean
 * 路由逻辑: supports() 匹配 → 第一个匹配的编排器
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrchestratorRegistry {

    /** 所有已注册的模块编排器（Spring自动注入） */
    private final List<ModuleDataOrchestrator> orchestrators;

    /**
     * 启动时打印已注册的编排器列表
     */
    @PostConstruct
    public void init() {
        log.info("[OrchestratorRegistry] 已注册{}个编排器: {}",
                orchestrators.size(),
                orchestrators.stream().map(ModuleDataOrchestrator::getModuleCode).toList());
    }

    /**
     * 根据模块编码解析对应的编排器
     *
     * @param moduleCode 模块编码（如"GAOKAO"、"ZHONGKAO"）
     * @return 匹配的编排器，无匹配时返回默认编排器
     */
    public ModuleDataOrchestrator resolve(String moduleCode) {
        var def = defaultOrchestrator();
        return orchestrators.stream()
                .filter(o -> o.supports(moduleCode))
                .findFirst()
                .orElse(def);
    }

    /**
     * 默认编排器：直接透传参数，不做任何数据处理
     */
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
