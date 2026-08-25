package com.fkw.reportengine.atb.render;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.atb.ComponentDefinitionReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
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
    private final JdbcTemplate jdbcTemplate;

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
     * ATB 基础样式表 — 服务端单一真相（Schema 规范 §七：样式槽位渲染为 class，本表统一消费）。
     * 覆盖：页面容器(750px 移动端口径) / 三槽位 tone·width / V47·V50·V55 全部组件 class / 降级占位。
     * 页面级主题视觉后续经 page.themeId 关联 t_report_theme（P2），本表仅组件级基础样式。
     */
    private static final String ATB_BASE_CSS = """
            .atb-page{max-width:750px;margin:0 auto;padding:16px;background:var(--t-background,#fff);color:var(--t-textPrimary,#1e293b);\\
            font-family:'PingFang SC','Microsoft YaHei','Source Han Sans SC',sans-serif;font-size:14px;line-height:1.6;}
            .atb-page *{box-sizing:border-box;}
            /* ---- 样式槽位（Schema §七，值→class） ---- */
            .atb-width--normal{margin-left:0;margin-right:0;}
            .atb-width--wide{margin-left:-8px;margin-right:-8px;}
            .atb-width--full{margin-left:-16px;margin-right:-16px;}
            .atb-tone--default{border-left-color:var(--t-border,#94a3b8);}
            .atb-tone--primary{border-left-color:var(--t-primary,#2563eb);}
            .atb-tone--warn{border-left-color:var(--t-accent,#d97706);}
            .atb-tone--success{border-left-color:#16a34a;}
            .atb-tone-fill--default{background:var(--t-border,#94a3b8);}
            .atb-tone-fill--primary{background:var(--t-primary,#2563eb);}
            .atb-tone-fill--warn{background:var(--t-accent,#d97706);}
            .atb-tone-fill--success{background:#16a34a;}
            /* ---- 布局 ---- */
            .atb-section{border:1px solid var(--t-border,#e5e9f0);border-left:4px solid var(--t-primary,#2563eb);border-radius:10px;\\
            padding:12px 14px;margin:14px 0;background:var(--t-surface,#fff);}
            .atb-section__title{margin:0 0 10px;font-size:16px;font-weight:600;color:var(--t-primary,#1f3d7a);}
            .atb-section__body{display:block;}
            .atb-grid-2col{display:grid;grid-template-columns:1fr 1fr;gap:12px;}
            /* ---- 基础 ---- */
            .atb-text{margin:8px 0;color:var(--t-textPrimary,#334155);text-align:justify;}
            .atb-heading{margin:14px 0 8px;color:var(--t-textPrimary,#1a1a2e);font-weight:600;}
            .atb-image{max-width:100%;height:auto;border-radius:8px;display:block;margin:8px 0;}
            .atb-divider{border:none;border-top:1px solid var(--t-border,#e2e8f0);margin:14px 0;}
            .atb-spacer--sm{height:8px;}.atb-spacer--md{height:20px;}.atb-spacer--lg{height:40px;}
            /* ---- 卡片与数据 ---- */
            .atb-card{border:1px solid var(--t-border,#e5e9f0);border-left:4px solid var(--t-border,#94a3b8);border-radius:10px;\\
            padding:12px 14px;margin:12px 0;background:var(--t-surface,#fff);}
            .atb-card--agent{background:var(--t-background,#f8fafc);}
            .atb-card__title{margin:0 0 8px;font-size:15px;font-weight:600;color:var(--t-primary,#1f3d7a);}
            .atb-card__body{color:var(--t-textPrimary,#334155);}
            .atb-kv{display:grid;grid-template-columns:auto 1fr;gap:4px 12px;margin:0;}
            .atb-kv dt,.atb-kv__key{color:var(--t-border,#64748b);font-weight:500;}
            .atb-kv dd,.atb-kv__val{margin:0;color:var(--t-textPrimary,#1e293b);}
            .atb-table{width:100%;border-collapse:collapse;margin:8px 0;}
            .atb-table th{background:var(--t-background,#f1f5f9);font-weight:600;text-align:left;}
            .atb-table th,.atb-table td{padding:7px 10px;border-bottom:1px solid var(--t-border,#e2e8f0);font-size:13px;}
            .atb-list{margin:4px 0;padding-left:20px;color:var(--t-textPrimary,#334155);}
            .atb-list li{margin:3px 0;}
            .atb-check-row{display:flex;gap:10px;padding:6px 0;border-bottom:1px dashed var(--t-border,#eef1f6);}
            .atb-check-key{color:var(--t-border,#64748b);min-width:5.5em;}
            .atb-check-val{color:var(--t-textPrimary,#1e293b);flex:1;}
            .atb-grade{font-size:20px;font-weight:700;color:var(--t-accent,#b45309);margin:6px 0;}
            .atb-conclusion{margin:8px 0;}
            .atb-conclusion b{color:var(--t-primary,#1f3d7a);margin-right:6px;}
            .atb-tip{background:var(--t-background,#eff6ff);border-radius:6px;padding:6px 10px;margin:6px 0;color:var(--t-primary,#3b6fd4);}
            .atb-rec{border:1px solid var(--t-border,#e5e9f0);border-radius:8px;padding:10px 12px;margin:8px 0;background:var(--t-surface,#fff);}
            .atb-rec b{display:inline-block;color:#fff;border-radius:5px;padding:1px 8px;font-size:12px;margin-right:8px;}
            .atb-rec--rush b{background:#ef4444;}
            .atb-rec--steady b{background:var(--t-primary,#2563eb);}
            .atb-rec--safety b{background:#22c55e;}
            .atb-rec__school{font-weight:600;}
            .atb-rec__rate{float:right;color:var(--t-border,#64748b);font-size:13px;}
            .atb-rec__comment{clear:both;color:var(--t-border,#64748b);font-size:13px;margin-top:4px;}
            /* ---- V55 结构族/业务族 ---- */
            .atb-header{background:linear-gradient(135deg,var(--t-primary,#1f3d7a),var(--t-primaryLight,#2a4d92));color:#fff;\\
            border-radius:12px;padding:18px 20px;margin-bottom:14px;}
            .atb-header__title{font-size:20px;font-weight:700;letter-spacing:2px;margin:0;}
            .atb-header__sub{font-size:12px;color:#b9c8e8;margin-top:6px;letter-spacing:1px;}
            .atb-footer{text-align:center;color:var(--t-border,#9ca3af);font-size:11px;\\
            border-top:1px solid var(--t-border,#eef1f6);padding-top:12px;margin-top:26px;}
            .atb-insight{border:1px solid var(--t-border,#e5e9f0);border-radius:8px;padding:10px 12px;margin:8px 0;}
            .atb-insight__head{display:flex;align-items:baseline;gap:8px;flex-wrap:wrap;}
            .atb-insight__head b{color:var(--t-primary,#2563eb);font-size:12px;}
            .atb-insight__name{font-weight:600;color:var(--t-primary,#1f3d7a);}
            .atb-insight__reason{color:var(--t-border,#64748b);font-size:12px;}
            .atb-insight__line{margin:5px 0 0 0;padding:5px 10px;background:var(--t-background,#f8fafc);\\
            border-left:3px solid var(--t-primary,#2563eb);border-radius:0 6px 6px 0;color:var(--t-textPrimary,#475569);font-size:13px;}
            .atb-bar-row{margin:10px 0;}
            .atb-bar-row__head{display:flex;justify-content:space-between;font-size:13px;margin-bottom:3px;}
            .atb-bar-row__name{color:var(--t-textPrimary,#334155);}
            .atb-bar-row__pct{color:var(--t-primary,#2563eb);font-weight:600;}
            .atb-bar-row__track{background:var(--t-background,#f1f3f7);border-radius:6px;height:12px;overflow:hidden;}
            .atb-bar-row__fill{height:100%;border-radius:6px;}
            .atb-job-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px;}
            .atb-job-card{border:1px solid var(--t-border,#e5e9f0);border-radius:10px;padding:10px 12px;background:var(--t-surface,#fff);}
            .atb-job-card__name{font-weight:600;color:var(--t-primary,#1f3d7a);}
            .atb-job-card__salary{color:#16a34a;font-size:13px;margin:3px 0;}
            .atb-job-card__tags .atb-tag{display:inline-block;background:var(--t-background,#eef2ff);color:var(--t-primary,#4a6fd4);\\
            border-radius:4px;padding:1px 7px;font-size:11px;margin:2px 4px 2px 0;}
            /* ---- 图表（svg_line_chart v1.1 多序列图例） ---- */
            .atb-chart__svg{display:block;margin:8px 0;}
            .atb-chart__legend{display:flex;flex-wrap:wrap;gap:8px 16px;margin:6px 0 2px;font-size:12px;color:var(--t-textPrimary,#475569);}
            .atb-chart__legend-item{display:inline-flex;align-items:center;gap:5px;}
            .atb-chart__legend-dot{width:10px;height:10px;border-radius:50%;display:inline-block;}
            /* ---- 院校金字塔（pyramid_chart） ---- */
            .atb-pyramid{display:flex;flex-direction:column;align-items:center;gap:2px;margin:8px 0;}
            .atb-pyramid__level{display:flex;align-items:center;gap:8px;border:1px solid var(--t-border,#e5e9f0);border-radius:6px;\\
            padding:7px 10px;background:var(--t-surface,#fff);box-sizing:border-box;}
            .atb-pyramid__level.target{border-left:4px solid #2563eb;background:#eff6ff;}
            .atb-pyramid__level.current{border-left:4px solid #d97706;background:#fffbeb;}
            .atb-pyramid__level.safe{border-left:4px solid #16a34a;background:#f0fdf4;}
            .atb-pyramid__badge{flex:0 0 auto;min-width:28px;text-align:center;font-size:11px;font-weight:700;\\
            color:var(--t-primary,#1f3d7a);background:var(--t-background,#f1f5f9);border-radius:4px;padding:2px 5px;}
            .atb-pyramid__body{flex:1;}
            .atb-pyramid__name{font-weight:600;font-size:13px;color:var(--t-textPrimary,#1e293b);}
            .atb-pyramid__mark{display:inline-block;font-size:10px;font-weight:600;border-radius:3px;padding:0 5px;margin-left:6px;vertical-align:1px;}
            .atb-pyramid__mark.target{color:#2563eb;background:#dbeafe;}
            .atb-pyramid__mark.current{color:#d97706;background:#fef3c7;}
            .atb-pyramid__mark.safe{color:#16a34a;background:#dcfce7;}
            .atb-pyramid__schools,.atb-pyramid__job{font-size:11px;color:var(--t-textSecondary,#64748b);}
            /* ---- 降级/错误占位（§9.3） ---- */
            .atb-degraded{border:1px dashed var(--t-border,#cbd5e1);border-radius:8px;padding:18px;\\
            text-align:center;color:var(--t-border,#94a3b8);background:var(--t-background,#f8fafc);margin:10px 0;}
            .atb-render-error{border:1px solid #fecaca;background:#fef2f2;color:#b91c1c;\\
            border-radius:8px;padding:10px 12px;margin:10px 0;font-size:13px;}
            """;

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
        String themeVars = "";
        try {
            JsonNode root = MAPPER.readTree(contentTree);
            body = renderChildren(root.path("children"), ctx, details);
            themeVars = resolveThemeVars(root.path("props").path("themeId").asText(null));
        } catch (Exception e) {
            log.warn("[BuilderRender] 模板树解析失败: {}", e.getMessage());
            body = "";
            // 整页树非法：装配失败但不出 500（调用方按 11201 语义处理，components 携带错误）
            details.add(new ComponentDetail(null, null, "FAIL", "模板树 JSON 解析失败: " + e.getMessage()));
        }
        // 完整文档 + 主题 CSS 变量 + 内联基础样式（服务端单一真相：预览 iframe srcdoc / 后续用户端渲染 / PDF 同源）
        String html = "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"/>"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"/>"
                + "<style>" + themeVars + ATB_BASE_CSS + "</style></head>"
                + "<body><div class=\"atb-page\">" + body + "</div></body></html>";
        return new RenderResult(html, details, System.currentTimeMillis() - start);
    }

    /**
     * 解析页面级主题：树根 page.props.themeId（数字或编码）→ t_report_theme.css_variables → CSS 变量声明。
     * 无 themeId 或主题不存在/停用 → 空串（使用 ATB 基础样式默认色）。
     * Schema 规范 §七：页面级视觉走 t_report_theme，树根 page.themeId 关联。
     */
    private String resolveThemeVars(String themeRef) {
        if (themeRef == null || themeRef.isBlank()) return "";
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT css_variables FROM t_report_theme WHERE (id = ? OR theme_code = ?) AND is_active = 1 LIMIT 1",
                    resolveThemeId(themeRef), themeRef);
            if (rows.isEmpty()) return "";
            String cssVars = String.valueOf(rows.get(0).get("css_variables"));
            JsonNode vars = MAPPER.readTree(cssVars);
            StringBuilder sb = new StringBuilder(":root{");
            vars.fields().forEachRemaining(f -> sb.append("--t-").append(f.getKey()).append(':')
                    .append(f.getValue().asText()).append(';'));
            sb.append('}');
            return sb.toString();
        } catch (Exception e) {
            log.warn("[BuilderRender] 主题解析失败 themeId={}: {}", themeRef, e.getMessage());
            return "";
        }
    }

    /** themeRef 若是纯数字则当 id，否则当 theme_code */
    private Object resolveThemeId(String themeRef) {
        try {
            return Long.parseLong(themeRef.trim());
        } catch (NumberFormatException e) {
            return themeRef;
        }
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
