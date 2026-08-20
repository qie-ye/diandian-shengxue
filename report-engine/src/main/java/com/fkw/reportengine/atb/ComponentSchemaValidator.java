package com.fkw.reportengine.atb;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * propsSchema / dataSchema / styleSchema 方言校验器 — 受限 JSON Schema 子集（Schema 规范 §五）。
 *
 * <p>禁止：$ref / $defs / $schema / $id / allOf / anyOf / oneOf / not / if-then-else / dependencies /
 * 自定义 format；嵌套深度 &gt; 3；方言外关键字。
 * <p>允许的关键字（§5.1）：type / title / description / default / required / enum / enumNames /
 * items / properties / min / max / minLength / maxLength / pattern / format(仅 date|color)。
 * <p>组件草稿保存时另调 {@link #validateTemplate}（freemarker 片段安全扫描）。
 */
public class ComponentSchemaValidator {

    /** 方言允许的关键字白名单 */
    private static final Set<String> ALLOWED_KEYWORDS = Set.of(
            "type", "title", "description", "default", "required", "enum", "enumNames",
            "items", "properties", "min", "max", "minLength", "maxLength", "pattern", "format");

    /** 禁止的关键字（出现即硬错误） */
    private static final Set<String> BANNED_KEYWORDS = Set.of(
            "$ref", "$defs", "$schema", "$id", "allOf", "anyOf", "oneOf", "not",
            "if", "then", "else", "dependencies", "exclusiveMinimum", "exclusiveMaximum",
            "multipleOf", "minItems", "maxItems", "uniqueItems", "const");

    /** format 仅允许 date / color（§5.2） */
    private static final Set<String> ALLOWED_FORMATS = Set.of("date", "color");

    /** 嵌套深度上限（§5.2） */
    static final int MAX_DEPTH = 3;

    /** 允许的 type 值 */
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "object", "array", "string", "number", "boolean", "enum", "null");

    /** freemarker 片段禁用指令/内建（§9.1 安全扫描） */
    private static final List<String> TEMPLATE_BANNED = List.of(
            "<#include", "<#import", "?api", "?new");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 校验入口 */
    public AtbValidation validate(String schemaJson, String fieldName) {
        List<AtbValidation.Issue> issues = new ArrayList<>();
        JsonNode root;
        try {
            root = MAPPER.readTree(schemaJson);
        } catch (Exception e) {
            return AtbValidation.of(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null,
                    fieldName, "SCHEMA_JSON_INVALID", "Schema JSON 解析失败: " + e.getMessage()));
        }
        walk(root, fieldName, 0, issues);
        return new AtbValidation(issues);
    }

    private void walk(JsonNode node, String path, int depth, List<AtbValidation.Issue> issues) {
        if (depth > MAX_DEPTH) {
            issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null, path,
                    "SCHEMA_DEPTH_EXCEEDED", "嵌套深度超过 " + MAX_DEPTH + " 层"));
            return;
        }
        if (node == null || !node.isObject()) {
            return;
        }
        java.util.Iterator<String> fields = node.fieldNames();
        while (fields.hasNext()) {
            String key = fields.next();
            if (BANNED_KEYWORDS.contains(key)) {
                issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null, path,
                        "SCHEMA_KEYWORD_BANNED", "禁止使用方言外关键字: " + key));
            } else if (!ALLOWED_KEYWORDS.contains(key)) {
                issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null, path,
                        "SCHEMA_KEYWORD_UNKNOWN", "未知关键字: " + key));
            }
            JsonNode child = node.get(key);
            if ("format".equals(key) && child != null && child.isTextual()
                    && !ALLOWED_FORMATS.contains(child.asText())) {
                issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null, path,
                        "SCHEMA_FORMAT_BANNED", "format 仅允许 date/color: " + child.asText()));
            }
            if ("type".equals(key) && child != null && child.isTextual()
                    && !ALLOWED_TYPES.contains(child.asText())) {
                issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null, path,
                        "SCHEMA_TYPE_INVALID", "非法 type 值: " + child.asText()));
            }
            if ("properties".equals(key) && child != null) {
                if (depth + 1 > MAX_DEPTH) {
                    issues.add(new AtbValidation.Issue(AtbValidation.Level.HARD, null, null, path,
                            "SCHEMA_DEPTH_EXCEEDED", "嵌套深度超过 " + MAX_DEPTH + " 层"));
                    continue;
                }
                child.fields().forEachRemaining(e -> walk(e.getValue(),
                        path + "." + e.getKey(), depth + 1, issues));
            }
            if ("items".equals(key) && child != null && child.isObject()) {
                walk(child, path + "[]", depth + 1, issues);
            }
        }
    }

    /**
     * freemarker 片段安全扫描（§9.1）：include/import/?api/?new 出现即硬错误。
     *
     * @return 通过返回 null；否则返回错误 Issue
     */
    public AtbValidation.Issue validateTemplate(String template) {
        if (template == null || template.isBlank()) {
            return new AtbValidation.Issue(AtbValidation.Level.HARD, null, null,
                    "template", "TEMPLATE_MISSING", "rendererKey=freemarker 时 template 片段必填");
        }
        for (String banned : TEMPLATE_BANNED) {
            if (template.contains(banned)) {
                return new AtbValidation.Issue(AtbValidation.Level.HARD, null, null,
                        "template", "TEMPLATE_UNSAFE_DIRECTIVE", "片段包含禁用指令: " + banned);
            }
        }
        return null;
    }
}
