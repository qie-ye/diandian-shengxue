package com.fkw.reportengine.atb.render;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

/**
 * 组件实例（树节点）的渲染视图 — 从模板树 JSON 节点解出，供渲染器消费。
 *
 * <p>字段语义 = Schema 规范 §8.1：id/componentCode/props/dataSource/style/children。
 * children 为子节点实例（容器组件渲染时按序拼接，由装配器预渲染注入 {@link #renderedChildren}）。
 */
public class ComponentInstance {

    private final String id;
    private final String componentCode;
    private final JsonNode props;
    private final JsonNode dataSource;
    private final JsonNode style;
    /** 子节点（装配器预渲染后的 HTML，按树序；容器片段以 node.children[i].rendered 消费） */
    private final java.util.List<ComponentInstance> children;
    private final java.util.List<String> renderedChildren;

    public ComponentInstance(String id, String componentCode, JsonNode props, JsonNode dataSource,
                             JsonNode style, java.util.List<ComponentInstance> children,
                             java.util.List<String> renderedChildren) {
        this.id = id;
        this.componentCode = componentCode;
        this.props = props;
        this.dataSource = dataSource;
        this.style = style;
        this.children = children;
        this.renderedChildren = renderedChildren;
    }

    public String getId() {
        return id;
    }

    public String getComponentCode() {
        return componentCode;
    }

    public JsonNode getProps() {
        return props;
    }

    public JsonNode getDataSource() {
        return dataSource;
    }

    public JsonNode getStyle() {
        return style;
    }

    public java.util.List<ComponentInstance> getChildren() {
        return children;
    }

    public java.util.List<String> getRenderedChildren() {
        return renderedChildren;
    }

    /** props 转 Map（freemarker 数据模型用；props 为 null/非对象返回空 Map） */
    public Map<String, Object> propsAsMap() {
        if (props == null || !props.isObject()) {
            return Map.of();
        }
        return com.fkw.reportengine.atb.render.JsonToMapConverter.convert(props);
    }

    /** style 转 Map */
    public Map<String, Object> styleAsMap() {
        if (style == null || !style.isObject()) {
            return Map.of();
        }
        return com.fkw.reportengine.atb.render.JsonToMapConverter.convert(style);
    }
}
