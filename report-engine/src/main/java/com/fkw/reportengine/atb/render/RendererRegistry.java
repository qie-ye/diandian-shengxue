package com.fkw.reportengine.atb.render;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 渲染器注册表 — rendererKey → ComponentRenderer（对齐 AgentRegistry 模式）。
 *
 * <p>配额红线（拍板 #3）：全工程专用渲染器 ≤5（freemarker 通用轨不计入配额，扩展轨计）。
 * 注册数超限启动即失败，防扩展轨膨胀回 if-else 老路。
 */
@Slf4j
@Component
public class RendererRegistry {

    /** 扩展轨渲染器配额上限（freemarker 不算；svg_chart 等 Java Renderer 算） */
    static final int MAX_EXTENSION_RENDERERS = 5;

    private final Map<String, ComponentRenderer> renderers = new ConcurrentHashMap<>();

    @Autowired
    public RendererRegistry(List<ComponentRenderer> rendererBeans) {
        for (ComponentRenderer r : rendererBeans) {
            String key = r.rendererKey();
            if (key == null || key.isBlank()) {
                log.warn("[RendererRegistry] 渲染器缺少 rendererKey: {}", r.getClass().getSimpleName());
                continue;
            }
            ComponentRenderer prev = renderers.put(key, r);
            if (prev != null) {
                throw new IllegalStateException("rendererKey 重复注册: " + key
                        + " (" + prev.getClass().getSimpleName() + " vs " + r.getClass().getSimpleName() + ")");
            }
        }
        // 扩展轨配额检查：rendererKey != freemarker 的实现数
        long extensionCount = renderers.keySet().stream().filter(k -> !"freemarker".equals(k)).count();
        if (extensionCount > MAX_EXTENSION_RENDERERS) {
            throw new IllegalStateException("扩展轨渲染器超过配额 " + MAX_EXTENSION_RENDERERS
                    + "（当前 " + extensionCount + "），超配额需平台版本评审（Schema 规范拍板 #3）");
        }
        log.info("[RendererRegistry] 注册 {} 个渲染器（扩展轨 {}）: {}", renderers.size(), extensionCount, renderers.keySet());
    }

    /** 按 rendererKey 取渲染器；不存在抛明确异常 */
    public ComponentRenderer required(String rendererKey) {
        ComponentRenderer r = renderers.get(rendererKey);
        if (r == null) {
            throw new IllegalStateException("渲染器未注册: " + rendererKey
                    + "（请检查组件定义 renderer_key 与 RendererRegistry Bean 名）");
        }
        return r;
    }

    public boolean exists(String rendererKey) {
        return renderers.containsKey(rendererKey);
    }

    public int size() {
        return renderers.size();
    }
}
