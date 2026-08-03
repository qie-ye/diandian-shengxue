package com.fkw.reportengine.variable;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * FreeMarker AST 变量提取器
 *
 * 从模板HTML中解析出所有变量引用，支持：
 * - 简单变量: ${name}, ${name!"default"}
 * - 对象属性: ${student.name}, ${student.schoolName!"-"}
 * - 列表元素: ${scores[0].examType}, ${scores?size}
 * - 循环变量: <#list scores as s>${s.examType}</#list>
 * - 条件变量: <#if student??>${student.name}</#if>
 * - 内置变量: ${.now}, ${.now?string("yyyy")}
 * - 嵌套多层: ${recommendList[0].uniName!"-"}
 *
 * 提取策略:
 *   1. 正则提取所有 ${...} 表达式
 *   2. 提取 <#list xxx as var> 循环变量
 *   3. 提取 <#if xxx??> 存在的变量
 *   4. 过滤内置变量 (.now, .locale 等)
 *   5. 去重并按根变量分组
 */
@Slf4j
@Component
public class VariableContractExtractor {

    /** 提取 ${...} 变量引用 (支持!默认值) */
    private static final Pattern VARIABLE_PATTERN = Pattern.compile(
        "\\$\\{([^}]+?)\\}"
    );

    /** 提取 <#list ... as ...> 循环定义（兼容方括号语法 [#list]） */
    private static final Pattern LIST_PATTERN = Pattern.compile(
        "[<\\[]#list\\s+(\\w+(?:\\.\\w+)?)\\s+as\\s+(\\w+)",
        Pattern.CASE_INSENSITIVE
    );

    /** 提取 <#if xxx??> 存在检查（兼容方括号语法 [#if]） */
    private static final Pattern IF_EXISTS_PATTERN = Pattern.compile(
        "[<\\[]#if\\s+(\\w+(?:\\.\\w+)?)\\?\\?",
        Pattern.CASE_INSENSITIVE
    );

    /** 提取 <#assign xxx = ...> 赋值（兼容方括号语法 [#assign]） */
    private static final Pattern ASSIGN_PATTERN = Pattern.compile(
        "[<\\[]#assign\\s+(\\w+)\\s*=",
        Pattern.CASE_INSENSITIVE
    );

    /** FreeMarker内置变量 (排除) */
    private static final Set<String> BUILTIN_VARS = Set.of(
        ".now", ".locale", ".lang", ".version",
        ".current_template_name", ".template_name",
        ".error", ".output_encoding", ".url_escaping_charset",
        "gt", "gte", "lt", "lte", "eq", "ne", "as", "in"
    );

    /**
     * 从模板HTML中提取所有变量契约
     *
     * @param templateHtml FreeMarker模板HTML源码
     * @return 变量契约列表（按根变量分组，去重）
     */
    public List<VariableContract> extract(String templateHtml) {
        if (templateHtml == null || templateHtml.isEmpty()) {
            return List.of();
        }

        long start = System.currentTimeMillis();
        Map<String, VariableContract> variables = new LinkedHashMap<>();

        // Step 1: 提取循环变量定义 (list ... as var)
        Map<String, String> loopVars = extractLoopVariables(templateHtml);

        // Step 2: 提取所有 ${...} 变量引用
        extractDollarVariables(templateHtml, variables, loopVars);

        // Step 3: 提取 <#if xxx??> 存在检查变量
        extractExistenceChecks(templateHtml, variables);

        // Step 4: 提取 <#assign> 赋值变量 (标记为非必需)
        extractAssignments(templateHtml, variables);

        List<VariableContract> result = new ArrayList<>(variables.values());

        long cost = System.currentTimeMillis() - start;
        log.info("[VariableContractExtractor] 提取完成: {} 个变量, cost={}ms",
            result.size(), cost);

        return result;
    }

    /**
     * 提取循环变量定义 <#list scores as s>
     * 返回: 循环变量名 → 源集合名
     */
    private Map<String, String> extractLoopVariables(String html) {
        Map<String, String> loopVars = new HashMap<>();
        Matcher matcher = LIST_PATTERN.matcher(html);
        while (matcher.find()) {
            String sourceCollection = matcher.group(1);  // scores
            String loopVar = matcher.group(2);            // s
            loopVars.put(loopVar, sourceCollection);
            log.debug("[Extractor] 发现循环变量: {} (源: {})", loopVar, sourceCollection);
        }
        return loopVars;
    }

    /**
     * 提取所有 ${...} 变量引用
     */
    private void extractDollarVariables(String html, Map<String, VariableContract> variables,
                                        Map<String, String> loopVars) {
        Matcher matcher = VARIABLE_PATTERN.matcher(html);
        while (matcher.find()) {
            String rawExpr = matcher.group(1).trim();

            // 解析表达式: 变量名 + 默认值 + 内置函数
            ParsedExpr parsed = parseExpression(rawExpr);

            // 跳过FreeMarker内置变量
            if (BUILTIN_VARS.contains(parsed.varName) || parsed.varName.startsWith(".")) {
                continue;
            }

            // 判断是否是循环变量引用 (如 s.examType 对应 scores)
            String rootVar = getRootVariable(parsed.varName);
            boolean isLoopRef = loopVars.containsKey(rootVar);
            String sourceCollection = isLoopRef ? loopVars.get(rootVar) : null;

            // 构建契约键 (去重用)
            String contractKey = normalizeVariableName(parsed.varName);

            VariableContract contract = VariableContract.builder()
                .name(parsed.varName)
                .fullPath(parsed.varName)
                .type(inferType(parsed, isLoopRef))
                .source(isLoopRef ? "LOOP_VAR" : "UNKNOWN")
                .required(parsed.defaultValue == null)
                .nullable(parsed.defaultValue != null)
                .defaultValue(parsed.defaultValue)
                .description(inferDescription(parsed.varName, sourceCollection))
                .declaredIn(isLoopRef ? "list" : "body")
                .loopVariable(isLoopRef)
                .parentVariable(getParentVariable(parsed.varName))
                .build();

            // 已存在则合并 (required取更严格的)
            VariableContract existing = variables.get(contractKey);
            if (existing == null || (existing.isNullable() && contract.isRequired())) {
                variables.put(contractKey, contract);
            }
        }
    }

    /**
     * 提取 <#if xxx??> 存在检查
     */
    private void extractExistenceChecks(String html, Map<String, VariableContract> variables) {
        Matcher matcher = IF_EXISTS_PATTERN.matcher(html);
        while (matcher.find()) {
            String varName = matcher.group(1);
            String key = normalizeVariableName(varName);

            VariableContract existing = variables.get(key);
            if (existing != null) {
                existing.setNullable(true);  // 有??检查说明可能为空
            } else {
                variables.put(key, VariableContract.builder()
                    .name(varName)
                    .fullPath(varName)
                    .type("Object")
                    .source("UNKNOWN")
                    .required(false)
                    .nullable(true)
                    .description(inferDescription(varName, null))
                    .declaredIn("condition")
                    .build());
            }
        }
    }

    /**
     * 提取 <#assign> 赋值 (这些变量有默认值，标记为非必需)
     */
    private void extractAssignments(String html, Map<String, VariableContract> variables) {
        Matcher matcher = ASSIGN_PATTERN.matcher(html);
        while (matcher.find()) {
            String varName = matcher.group(1);
            String key = normalizeVariableName(varName);

            if (!variables.containsKey(key)) {
                variables.put(key, VariableContract.builder()
                    .name(varName)
                    .fullPath(varName)
                    .type("Object")
                    .source("BUILTIN")
                    .required(false)
                    .nullable(true)
                    .description("赋值变量: " + varName)
                    .declaredIn("assign")
                    .build());
            }
        }
    }

    // ========== 解析辅助方法 ==========

    /**
     * 解析 ${...} 内部表达式
     * 示例: "student.name!"-"" → varName=student.name, defaultValue="-"
     */
    private ParsedExpr parseExpression(String expr) {
        ParsedExpr result = new ParsedExpr();

        // 提取默认值 ( !"xxx" 或 !'xxx' 或 !xxx )
        int defaultIdx = findDefaultOperator(expr);
        if (defaultIdx >= 0) {
            result.defaultValue = extractDefaultValue(expr.substring(defaultIdx + 1));
            expr = expr.substring(0, defaultIdx).trim();
        }

        // 去除内置函数调用 (?size, ?string, ?join, ?lower_case 等)
        int funcIdx = expr.indexOf('?');
        if (funcIdx >= 0) {
            result.functions = expr.substring(funcIdx);
            expr = expr.substring(0, funcIdx).trim();
        }

        // 去除比较运算符 (== 等是表达式的一部分，保留变量)
        result.varName = expr.trim();
        return result;
    }

    /**
     * 找到 ! 默认操作符的位置 (不在字符串内部的)
     */
    private int findDefaultOperator(String expr) {
        boolean inString = false;
        char stringChar = 0;
        for (int i = 0; i < expr.length() - 1; i++) {
            char c = expr.charAt(i);
            if (isQuoteAt(c, expr, i) && toggleStringState(c, inString, stringChar)) {
                inString = !inString;
                stringChar = inString ? c : 0;
            }
            if (!inString && c == '!') {
                return i;
            }
        }
        return -1;
    }

    private boolean isQuoteAt(char c, String expr, int i) {
        return (c == '"' || c == '\'') && (i == 0 || expr.charAt(i - 1) != '\\');
    }

    private boolean toggleStringState(char c, boolean inString, char stringChar) {
        return !inString || c == stringChar;
    }

    /**
     * 提取默认值字符串
     */
    private String extractDefaultValue(String s) {
        s = s.trim();
        if ((s.startsWith("\"") && s.endsWith("\"")) ||
            (s.startsWith("'") && s.endsWith("'"))) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }

    // ========== 类型推断 ==========

    /**
     * 根据表达式上下文推断类型
     */
    private String inferType(ParsedExpr parsed, boolean isLoopRef) {
        String varName = parsed.varName;
        String funcs = parsed.functions;

        // 根据内置函数推断
        if (funcs != null) {
            if (funcs.contains("?size")) return "Integer";
            if (funcs.contains("?string")) return "String";
            if (funcs.contains("?join")) return "String";
            if (funcs.contains("?number")) return "Integer";
            if (funcs.contains("?int")) return "Integer";
            if (funcs.contains("?double")) return "Double";
            if (funcs.contains("?date") || funcs.contains("?time") || funcs.contains("?datetime")) return "Date";
        }

        // 根据变量名特征推断
        String lower = varName.toLowerCase();
        if (lower.contains("score") || lower.contains("rank") || lower.contains("num") ||
            lower.contains("count") || lower.contains("total") || lower.endsWith("id")) {
            return "Integer";
        }
        if (lower.contains("rate") || lower.contains("percent") || lower.contains("probability")) {
            return "Double";
        }
        if (lower.contains("date") || lower.contains("time") || lower.contains("year")) {
            return "Date";
        }

        // 循环变量通常是List元素
        if (isLoopRef) return "Object";

        // 有索引访问的是List
        if (varName.contains("[")) return "List";

        // 默认
        return "String";
    }

    /**
     * 根据变量名推断描述
     */
    private String inferDescription(String varName, String sourceCollection) {
        Map<String, String> descMap = Map.ofEntries(
            Map.entry("student.name", "学生姓名"),
            Map.entry("student.schoolName", "学校名称"),
            Map.entry("student.province", "省份"),
            Map.entry("student.grade", "年级"),
            Map.entry("student.subjectCombination", "选科组合"),
            Map.entry("student.totalScore", "总分"),
            Map.entry("student.rank", "位次排名"),
            Map.entry("scores", "成绩列表"),
            Map.entry("recommendList", "推荐院校列表"),
            Map.entry("aspirationList", "志愿列表"),
            Map.entry("reportTitle", "报告标题"),
            Map.entry("generateDate", "生成日期"),
            Map.entry("aiAdvice", "AI升学建议"),
            Map.entry("aiAnalysis", "AI数据分析"),
            Map.entry("aiPolicy", "AI政策解读")
        );

        String desc = descMap.get(varName);
        if (desc != null) return desc;

        // 尝试匹配父变量
        String parent = getParentVariable(varName);
        if (parent != null && descMap.containsKey(parent)) {
            return descMap.get(parent) + "属性: " + getPropertyName(varName);
        }

        // 循环变量
        if (sourceCollection != null) {
            return sourceCollection + "列表项属性: " + getPropertyName(varName);
        }

        return "变量: " + varName;
    }

    // ========== 工具方法 ==========

    private String getRootVariable(String varName) {
        if (varName == null) return null;
        int dotIdx = varName.indexOf('.');
        int bracketIdx = varName.indexOf('[');
        int end = Math.min(
            dotIdx >= 0 ? dotIdx : Integer.MAX_VALUE,
            bracketIdx >= 0 ? bracketIdx : Integer.MAX_VALUE
        );
        return end == Integer.MAX_VALUE ? varName : varName.substring(0, end);
    }

    private String getParentVariable(String varName) {
        if (varName == null || !varName.contains(".")) return null;
        return varName.substring(0, varName.lastIndexOf('.'));
    }

    private String getPropertyName(String varName) {
        if (varName == null || !varName.contains(".")) return varName;
        return varName.substring(varName.lastIndexOf('.') + 1);
    }

    /**
     * 标准化变量名用于去重
     */
    private String normalizeVariableName(String varName) {
        // 去除索引: scores[0].examType → scores[].examType
        return varName.replaceAll("\\[\\d+\\]", "[]");
    }

    /**
     * FreeMarker表达式解析结果
     */
    private static class ParsedExpr {
        /** 变量名（如 student.name） */
        String varName;
        /** 默认值（如 "-"、"0"） */
        String defaultValue;
        /** 内置函数调用（如 ?size, ?string("yyyy-MM-dd")） */
        String functions;
    }
}
