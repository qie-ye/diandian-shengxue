package com.fkw.reportengine.atb.render;

import com.fkw.reportengine.atb.ComponentPath;
import com.fkw.reportengine.appscope.orchestrator.GenericAgentOrchestrator;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * dataSource 三态解析器（Schema 规范 §6.2）。
 *
 * <ul>
 *   <li>static → value 原值；</li>
 *   <li>context → ctx.data 按路径取值；</li>
 *   <li>agent → ctx.ai[agentCode] 后按 path 取值（path 空 = 整包）。</li>
 * </ul>
 * <p>路径断裂/类型不符返回 null —— 由渲染器按降级语义处理（MARKER 占位 / 空）。
 * <p>降级标记识别：编排器（GenericAgentOrchestrator）fallback=MARKER 时写
 * {@code ai[outputKey]=DEGRADED_MARKER}（C01 端到端约定）——本解析器将其视为数据缺失返回 null，
 * 渲染层据此输出"该板块暂未生成"占位（对齐编排器降级语义，模板不感知标记字符串）。
 */
public final class DataBinder {

    private DataBinder() {}

    /**
     * 解析节点数据。
     *
     * @param node 组件实例（dataSource 节点）
     * @param ctx 渲染上下文
     * @return 解析后的数据；无 dataSource / 断裂 / 降级标记 = null
     */
    public static Object resolve(ComponentInstance node, RenderContext ctx) {
        JsonNode ds = node.getDataSource();
        if (ds == null || !ds.isObject()) {
            return null;
        }
        String type = ds.path("type").asText("");
        return switch (type) {
            case "static" -> ds.has("value") ? JsonToMapConverter.toJavaValue(ds.path("value")) : null;
            case "context" -> ComponentPath.resolve(ctx.data(), ds.path("path").asText(""));
            case "agent" -> {
                String agentCode = ds.path("agentCode").asText("");
                Object output = ctx.ai().get(agentCode);
                if (output == null) {
                    yield null;
                }
                // 编排器降级标记 → 视为数据缺失（C01 端到端语义闭环）
                if (GenericAgentOrchestrator.DEGRADED_MARKER.equals(output)) {
                    yield null;
                }
                String path = ds.path("path").asText("");
                yield (path == null || path.isBlank()) ? output : ComponentPath.resolve(output, path);
            }
            default -> null;
        };
    }
}
