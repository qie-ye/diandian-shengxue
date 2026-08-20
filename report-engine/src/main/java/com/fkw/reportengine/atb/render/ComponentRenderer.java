package com.fkw.reportengine.atb.render;

/**
 * 组件渲染器接口 — RendererRegistry 按 rendererKey 解析（注册模式，拍板 #3：全工程 ≤5 个实现）。
 *
 * <p>实现注意：
 * <ul>
 *   <li>Spring Bean 名 = rendererKey（如 "freemarker" / "svg_chart"），对齐 AgentRegistry 模式；</li>
 *   <li>渲染器禁止 if(componentCode) 业务分支（红线 §三.1）；</li>
 *   <li>抛异常 = 单组件失败，由装配器按降级语义处理（不中断整页）。</li>
 * </ul>
 */
public interface ComponentRenderer {

    /** rendererKey（与组件定义 payload.rendererKey 一致） */
    String rendererKey();

    /**
     * 渲染单个组件。
     *
     * @param node 组件实例（含 props/style/dataSource/预渲染 children）
     * @param data DataBinder 解析后的数据（可 null = 降级语义由实现处理）
     * @param ctx 渲染上下文（一般不直接用；容器/图表类可按需读取）
     * @param componentTemplate 组件定义中的渲染资产（freemarker 片段；扩展轨可忽略）
     * @return 渲染 HTML 片段
     */
    String render(ComponentInstance node, Object data, RenderContext ctx, String componentTemplate);
}
