package com.fkw.reportengine.atb.render;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.atb.ComponentDefinitionReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ATB 渲染装配服务 — Component Tree → 整页 HTML + components 明细（API 设计 §3.3）。
 *
 * <p>装配语义：
 * <ul>
 *   <li>自底向上：children 先渲染，父容器片段消费 renderedChildren（树序拼接）；</li>
 *   <li>逐组件降级：data 缺失/渲染异常 → 单组件输出占位或空，记入 components 明细，
 *       <b>不中断整页</b>（对齐旧 preview "RENDER_ERROR 不 500" 先例）；</li>
 *   <li>组件定义缺失/未注册渲染器 → 错误占位 + 明细（保存校验已拦，此处防御性兜底）。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BuilderRenderService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ComponentDefinitionReader definitionReader;
    private final RendererRegistry rendererRegistry;

    /** 整页渲染结果 */
    public record RenderResult(String html, List<ComponentDetail> components, long elapsedMs) {}

    /** 单组件明细（API 3.3 components 元素） */
    public record ComponentDetail(String nodeId, String componentCode, String status, String error) {}

    /** MARKER 降级占位（对齐 AgentResult.DEGRADED 语义） */
    private static final String MARKER_PLACEHOLDER =
            "<div class=\"atb-degraded\">该板块暂未生成</div>";

    /** 单组件错误占位（渲染异常兜底） */
    private static final String ERROR_PLACEHOLDER_TEMPLATE =
            "<div class=\"atb-render-error\">组件渲染失败（%s）</div>";

    /**
     * 渲染整页。
     *
     * @param contentTree Component Tree JSON（page 根）
     * @param ctx 渲染上下文（data + ai）
     */
    public RenderResult render(String contentTree, RenderContext ctx) {
        long start = System.currentTimeMillis();
        List<ComponentDetail> details = new ArrayList<>();
        String body;
        try {
            JsonNode root = MAPPER.readTree(contentTree);
            body = renderChildren(root.path("children"), ctx, details);
        } catch (Exception e) {
            log.warn("[BuilderRender] 模板树解析失败: {}", e.getMessage());
            body = "";
            // 整页树非法：装配失败但不出 500（调用方按 11201 语义处理，components 携带错误）
            details.add(new ComponentDetail(null, null, "FAIL", "模板树 JSON 解析失败: " + e.getMessage()));
        }
        String html = "<div class=\"atb-page\">" + body + "</div>";
        return new RenderResult(html, details, System.currentTimeMillis() - start);
    }

    /** 渲染 children 数组 → 拼接 HTML */
    private String renderChildren(JsonNode children, RenderContext ctx, List<ComponentDetail> details) {
        StringBuilder out = new StringBuilder();
        if (children != null && children.isArray()) {
            for (JsonNode child : children) {
                if (child != null && !child.isNull()) {
                    out.append(renderNode(child, ctx, details));
                }
            }
        }
        return out.toString();
    }

    /** 渲染单个节点（含子树） */
    private String renderNode(JsonNode node, RenderContext ctx, List<ComponentDetail> details) {
        String nodeId = node.path("id").asText(null);
        String code = node.path("componentCode").asText(null);

        // 1. 取组件定义（未发布/不存在 → 错误占位）
        String payload = definitionReader.findPublishedPayload(code);
        if (payload == null) {
            details.add(new ComponentDetail(nodeId, code, "FAIL", "组件不存在或未发布"));
            return errorPlaceholder(code);
        }
        JsonNode def;
        try {
            def = MAPPER.readTree(payload);
        } catch (Exception e) {
            details.add(new ComponentDetail(nodeId, code, "FAIL", "组件 payload 解析失败"));
            return errorPlaceholder(code);
        }

        // 2. 渲染器解析（rendererKey 未注册 → 错误占位）
        String rendererKey = def.path("rendererKey").asText("freemarker");
        ComponentRenderer renderer;
        try {
            renderer = rendererRegistry.required(rendererKey);
        } catch (Exception e) {
            details.add(new ComponentDetail(nodeId, code, "FAIL", e.getMessage()));
            return errorPlaceholder(code);
        }

        // 3. 子树先渲染（自底向上）
        List<ComponentInstance> childInstances = new ArrayList<>();
        List<String> renderedChildren = new ArrayList<>();
        JsonNode children = node.path("children");
        if (children.isArray()) {
            for (JsonNode child : children) {
                if (child == null || child.isNull()) {
                    continue;
                }
                renderedChildren.add(renderNode(child, ctx, details));
                childInstances.add(toInstance(child, null, null));
            }
        }

        // 4. 实例化 + 数据解析
        ComponentInstance instance = toInstance(node, childInstances, renderedChildren);
        Object data = DataBinder.resolve(instance, ctx);

        // 5. 渲染（含降级）
        try {
            if (data == null && hasDataSource(instance)) {
                // 数据缺失 + 有绑定 → MARKER 降级（对齐 AgentResult.DEGRADED；无绑定的纯静态组件 data=null 合法）
                String html = renderWithDegradation(renderer, instance, data, ctx, def, details);
                return html;
            }
            return renderWithDegradation(renderer, instance, data, ctx, def, details);
        } catch (Exception e) {
            details.add(new ComponentDetail(nodeId, code, "FAIL", e.getMessage()));
            log.warn("[BuilderRender] 组件渲染失败: component={}, nodeId={}, error={}", code, nodeId, e.getMessage());
            return errorPlaceholder(code);
        }
    }

    /** 渲染 + MARKER 降级判定 */
    private String renderWithDegradation(ComponentRenderer renderer, ComponentInstance instance, Object data,
                                         RenderContext ctx, JsonNode def, List<ComponentDetail> details) {
        String nodeId = instance.getId();
        String code = instance.getComponentCode();
        if (data == null && hasDataSource(instance)) {
            details.add(new ComponentDetail(nodeId, code, "DEGRADED", "数据缺失，渲染降级占位"));
            return MARKER_PLACEHOLDER;
        }
        try {
            String html = renderer.render(instance, data, ctx, def.path("template").isMissingNode()
                    ? null : def.path("template").asText());
            details.add(new ComponentDetail(nodeId, code, "OK", null));
            return html;
        } catch (Exception e) {
            // 渲染器异常 → 单组件失败（不中断整页）
            details.add(new ComponentDetail(nodeId, code, "FAIL", e.getMessage()));
            log.warn("[BuilderRender] 组件渲染异常: component={}, nodeId={}, error={}", code, nodeId, e.getMessage());
            return errorPlaceholder(code);
        }
    }

    /** JsonNode → ComponentInstance（children 参数仅用于父级装配，子实例细节不重复解析） */
    private ComponentInstance toInstance(JsonNode node, List<ComponentInstance> children,
                                         List<String> renderedChildren) {
        return new ComponentInstance(
                node.path("id").asText(null),
                node.path("componentCode").asText(null),
                node.path("props").isObject() ? node.path("props") : null,
                node.path("dataSource").isObject() ? node.path("dataSource") : null,
                node.path("style").isObject() ? node.path("style") : null,
                children,
                renderedChildren);
    }

    private boolean hasDataSource(ComponentInstance instance) {
        return instance.getDataSource() != null && instance.getDataSource().isObject();
    }

    private String errorPlaceholder(String code) {
        return String.format(ERROR_PLACEHOLDER_TEMPLATE, code == null ? "unknown" : code);
    }

    /** 便捷入口：默认上下文（空 data/ai）渲染——树结构预览用 */
    public RenderResult render(String contentTree) {
        return render(contentTree, new RenderContext(Map.of(), Map.of()));
    }
}
