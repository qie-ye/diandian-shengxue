package com.fkw.reportengine.datasource;

import com.fkw.common.DataAssetException;
import com.fkw.reportengine.client.DataAssetClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.Collections;
import java.util.Map;

/**
 * REMOTE数据源适配器
 * 
 * 通过HTTP调用data-asset服务获取远程数据。
 * 使用WebClient响应式调用，返回Mono<Map>避免阻塞Netty线程。
 * 
 * 约定: 始终将结果包裹在 resultKey 下返回单键 Map，与 SqlLocalAdapter/BuiltinFunctionAdapter 一致。
 * 
 * 超时配置: connect=5s, read=10s（application.yml）
 * 降级策略: 超时/失败 → 返回空Map → 模板用 ?? 判断缺失
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RemoteHttpAdapter implements DataSourceAdapter {

    private final DataAssetClient dataAssetClient;

    @Override
    public String getType() {
        return "REMOTE";
    }

    @Override
    public int getPriority() {
        return 80;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Mono<Map<String, Object>> fetch(Map<String, Object> config, Map<String, Object> params) {
        String dataView = (String) config.get("dataView");
        String resultKey = (String) config.getOrDefault("resultKey", "data");
        
        if (dataView == null || dataView.isEmpty()) {
            log.error("[REMOTE] dataView为空, config={}", config);
            return Mono.just(Collections.singletonMap(resultKey, (Object) Collections.emptyMap()));
        }

        return dataAssetClient.executeRemoteQuery(dataView, params)
            .map(result -> {
                if (result == null || result.isEmpty()) {
                    log.warn("[REMOTE] 查询返回空: dataView={}", dataView);
                    return Collections.singletonMap(resultKey, (Object) Collections.emptyMap());
                }
                log.debug("[REMOTE] 查询成功: dataView={}", dataView);
                return Collections.singletonMap(resultKey, (Object) result);
            })
            .onErrorResume(e -> {
                log.warn("[REMOTE] data-asset调用失败(已降级): dataView={}, error={}", dataView, e.getMessage());
                return Mono.just(Collections.singletonMap(resultKey, (Object) Collections.emptyMap()));
            });
    }
}
