package com.fkw.reportengine.atb.render;

import com.fkw.reportengine.render.TemplateRenderer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通用轨渲染器 — freemarker 片段渲染（默认轨，配置驱动，新增组件零发版）。
 *
 * <p>片段上下文（Schema 规范 §9.1）：{@code props} / {@code data} / {@code node} / {@code style}。
 * <p>片段模板名 = nodeId 前缀（{@code atb_<nodeId>_<hash>}）防 MruCacheStorage 缓存污染
 * （stateless_preview 先例：同名不同源会命中旧模板）。
 * <p>安全：复用 {@link TemplateRenderer} FreeMarker 安全配置（SAFER_RESOLVER / 禁 API / RETHROW）；
 * 危险指令由 ComponentSchemaValidator 保存时静态扫描拦截。
 */
@Slf4j
@Component("freemarker")
@RequiredArgsConstructor
public class FreemarkerComponentRenderer implements ComponentRenderer {

    private final TemplateRenderer templateRenderer;

    @Override
    public String rendererKey() {
        return "freemarker";
    }

    @Override
    public String render(ComponentInstance node, Object data, RenderContext ctx, String componentTemplate) {
        if (componentTemplate == null || componentTemplate.isBlank()) {
            throw new IllegalStateException("rendererKey=freemarker 但组件定义缺少 template 片段: " + node.getComponentCode());
        }
        Map<String, Object> model = buildModel(node, data, ctx);
        String templateName = uniqueName(node);
        try {
            return templateRenderer.render(templateName, componentTemplate, model);
        } catch (Exception e) {
            throw new RuntimeException("片段渲染失败: component=" + node.getComponentCode()
                    + ", nodeId=" + node.getId() + ", error=" + e.getMessage(), e);
        }
    }

    /**
     * 片段数据模型：props/data/style/node/ctx（node 含 id/componentCode/children[].rendered）。
     * <p>{@code ctx} = 渲染上下文 data（硬数据：scoreRank/scoreWeightResult 等，AtbDataAssembler 装配），
     * 供组件模板"硬数据优先 → data(AI) 兜底 → 暂无"（对齐旧域 V73 范式；不产数铁律）。
     */
    private Map<String, Object> buildModel(ComponentInstance node, Object data, RenderContext ctx) {
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("props", node.propsAsMap());
        model.put("data", data);
        model.put("style", node.styleAsMap());
        model.put("node", nodeModel(node));
        model.put("ctx", ctx != null ? ctx.data() : Map.of());
        return model;
    }

    /** node 模型：容器片段以 node.children 循环取 child.rendered */
    private Map<String, Object> nodeModel(ComponentInstance node) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", node.getId());
        m.put("componentCode", node.getComponentCode());
        List<Map<String, Object>> children = new ArrayList<>();
        List<String> rendered = node.getRenderedChildren();
        List<ComponentInstance> instances = node.getChildren();
        int n = Math.max(rendered == null ? 0 : rendered.size(), instances == null ? 0 : instances.size());
        for (int i = 0; i < n; i++) {
            Map<String, Object> c = new LinkedHashMap<>();
            ComponentInstance ci = (instances != null && i < instances.size()) ? instances.get(i) : null;
            c.put("id", ci != null ? ci.getId() : null);
            c.put("componentCode", ci != null ? ci.getComponentCode() : null);
            c.put("rendered", rendered != null && i < rendered.size() ? rendered.get(i) : "");
            children.add(c);
        }
        m.put("children", children);
        return m;
    }

    /** 唯一片段名：nodeId + 源码 hash —— 同 nodeId 换组件版本时绕开缓存 */
    private String uniqueName(ComponentInstance node) {
        return "atb_" + node.getId() + "_" + Integer.toHexString(System.identityHashCode(node));
    }
}
