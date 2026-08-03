package com.fkw.reportengine.orchestrator;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * 中考模块数据编排器（存根）
 *
 * 中考模块暂未实现完整的数据编排逻辑，目前仅透传参数。
 * 后续需接入中考相关数据源（成绩/学校/录取线等）。
 *
 * TODO: 实现中考数据源编排
 */
@Slf4j
@Component
public class ZhongkaoOrchestrator implements ModuleDataOrchestrator {

    /** 模块编码 */
    private static final String MODULE_CODE = "ZHONGKAO";

    @Override
    public String getModuleCode() {
        return MODULE_CODE;
    }

    /**
     * 中考数据编排（存根实现）
     *
     * 当前仅透传参数，未执行实际数据获取。
     *
     * @param params 请求参数
     * @return 透传后的参数Mono（附加 moduleCode）
     */
    @Override
    public Mono<Map<String, Object>> orchestrate(Map<String, Object> params) {
        log.info("[ZhongkaoOrchestrator] 中考编排器(存根), params keys={}", params.keySet());
        Map<String, Object> result = new HashMap<>(params);
        result.put("moduleCode", MODULE_CODE);
        return Mono.just(result);
    }
}
