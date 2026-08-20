package com.fkw.reportengine.atb.render;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JsonNode → Java Map/List/值 递归转换（freemarker 数据模型桥）。
 *
 * <p>JsonNode 直接进 freemarker 时按 bean 反射遍历字段名（如 "fieldNames"），语义不可控；
 * 统一转 Map/List 保证片段内 {@code ${props.title}} 稳定取值。
 */
public final class JsonToMapConverter {

    private JsonToMapConverter() {}

    public static Map<String, Object> convert(JsonNode node) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (node == null || !node.isObject()) {
            return out;
        }
        node.fields().forEachRemaining(e -> out.put(e.getKey(), toJava(e.getValue())));
        return out;
    }

    /** 单值转换入口（DataBinder static 值用） */
    public static Object toJavaValue(JsonNode node) {
        return toJava(node);
    }

    private static Object toJava(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isObject()) {
            return convert(node);
        }
        if (node.isArray()) {
            List<Object> list = new ArrayList<>();
            for (JsonNode item : node) {
                list.add(toJava(item));
            }
            return list;
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        if (node.isInt()) {
            return node.intValue();
        }
        if (node.isLong()) {
            return node.longValue();
        }
        if (node.isFloatingPointNumber()) {
            return node.doubleValue();
        }
        return node.asText();
    }
}
