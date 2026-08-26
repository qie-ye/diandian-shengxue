package com.fkw.reportengine.atb.render;

import com.fkw.reportengine.atb.ComponentPath;
import com.fkw.reportengine.appscope.orchestrator.GenericAgentOrchestrator;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * dataSource 解析器（Schema 规范 §6.2 + 多源绑定）。
 *
 * <ul>
 *   <li>static → value 原值；</li>
 *   <li>context → ctx.data 按路径取值；</li>
 *   <li>agent → ctx.ai[agentCode] 后按 path 取值（path 空 = 整包）；</li>
 *   <li><b>merge（T5-3 多源绑定）</b> → 依次解析 {@code sources[]}（各子源可为 static/context/agent），
 *       深合并为单一 Map 供组件读取——实现"硬数据（ctx.data）+ 角色文案（ai[AG-0x]）组合读"，
 *       支持 {@code mergeMode}: deep（递归深合并，默认）/ override（后源整键覆盖）。</li>
 * </ul>
 * <p>路径断裂/类型不符返回 null —— 由渲染器按降级语义处理（MARKER 占位 / 空）。
 * <p>降级标记识别：编排器（GenericAgentOrchestrator）fallback=MARKER 时写
 * {@code ai[outputKey]=DEGRADED_MARKER}——本解析器将其视为数据缺失返回 null，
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
        return resolveSource(ds, ctx);
    }

    /** 解析单个 dataSource 节点（顶层或 merge 子源共用） */
    private static Object resolveSource(JsonNode ds, RenderContext ctx) {
        String type = ds.path("type").asText("");
        return switch (type) {
            case "static" -> ds.has("value") ? JsonToMapConverter.toJavaValue(ds.path("value")) : null;
            case "context" -> ComponentPath.resolve(ctx.data(), ds.path("path").asText(""));
            case "agent" -> resolveAgent(ds, ctx);
            case "merge" -> resolveMerge(ds, ctx);
            default -> null;
        };
    }

    /** agent 绑定：ctx.ai[agentCode] 按 path 取值（path 空 = 整包；降级标记 = null） */
    private static Object resolveAgent(JsonNode ds, RenderContext ctx) {
        String agentCode = ds.path("agentCode").asText("");
        Object output = ctx.ai().get(agentCode);
        if (output == null) {
            return null;
        }
        if (GenericAgentOrchestrator.DEGRADED_MARKER.equals(output)) {
            return null;
        }
        String path = ds.path("path").asText("");
        return (path == null || path.isBlank()) ? output : ComponentPath.resolve(output, path);
    }

    /** merge 绑定：依次解析 sources[] 并合并（deep 深合并 / override 整键覆盖） */
    @SuppressWarnings("unchecked")
    private static Object resolveMerge(JsonNode ds, RenderContext ctx) {
        JsonNode sources = ds.path("sources");
        if (!sources.isArray() || sources.isEmpty()) {
            return null;
        }
        String mode = ds.path("mergeMode").asText("deep");
        Map<String, Object> merged = new LinkedHashMap<>();
        for (JsonNode s : sources) {
            if (s == null || !s.isObject()) {
                continue;
            }
            Object v = resolveSource(s, ctx);
            if (v instanceof Map<?, ?> map) {
                Map<String, Object> src = (Map<String, Object>) map;
                if ("override".equals(mode)) {
                    merged.putAll(src); // 整键覆盖
                } else {
                    mergeDeep(merged, src); // 递归深合并
                }
            } else if (v != null) {
                // 非 Map 子源（如 context 标量）：以独立键承载，避免覆盖
                merged.put("__value", v);
            }
        }
        return merged.isEmpty() ? null : merged;
    }

    /** 递归深合并：source 键覆盖 target 同键；同键均为 Map 时递归合并 */
    @SuppressWarnings("unchecked")
    private static void mergeDeep(Map<String, Object> target, Map<String, Object> source) {
        for (Map.Entry<String, Object> e : source.entrySet()) {
            String key = e.getKey();
            Object sv = e.getValue();
            Object tv = target.get(key);
            if (tv instanceof Map<?, ?> && sv instanceof Map<?, ?>) {
                Map<String, Object> tm = (Map<String, Object>) tv;
                Map<String, Object> sm = (Map<String, Object>) sv;
                // 预深合并（递归）+ 保留顺序：先递归子合并，缺失键在后补
                Map<String, Object> child = new LinkedHashMap<>(sm);
                for (Map.Entry<String, Object> ce : child.entrySet()) {
                    if (tm.containsKey(ce.getKey())
                            && tm.get(ce.getKey()) instanceof Map<?, ?>
                            && ce.getValue() instanceof Map<?, ?>) {
                        child.put(ce.getKey(), mergeTwo(tm.get(ce.getKey()), ce.getValue()));
                    }
                }
                tm.putAll(child);
            } else {
                target.put(key, sv);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Object mergeTwo(Object a, Object b) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (a instanceof Map<?, ?> am) m.putAll((Map<String, Object>) am);
        if (b instanceof Map<?, ?> bm) mergeDeep(m, (Map<String, Object>) bm);
        return m;
    }
}
