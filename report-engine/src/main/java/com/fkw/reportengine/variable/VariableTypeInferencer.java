package com.fkw.reportengine.variable;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 变量类型推断器
 *
 * 基于以下信号综合推断FreeMarker变量的运行时类型:
 * 1. FreeMarker内置函数调用 (?size → Integer, ?string → String 等)
 * 2. 变量命名约定 (score/rank → Integer, rate/percent → Double 等)
 * 3. 上下文信息 (循环变量、索引访问等)
 * 4. 属性路径深度 (student.name → String, student.scores → List)
 *
 * 支持类型: String / Integer / Double / Boolean / List / Map / Object / Date
 */
@Slf4j
@Component
public class VariableTypeInferencer {

    /** 内置函数 → 返回类型映射 */
    private static final Map<String, String> FUNC_TYPE_MAP = Map.ofEntries(
        Map.entry("?size", "Integer"),
        Map.entry("?length", "Integer"),
        Map.entry("?string", "String"),
        Map.entry("?join", "String"),
        Map.entry("?lower_case", "String"),
        Map.entry("?upper_case", "String"),
        Map.entry("?capitalize", "String"),
        Map.entry("?trim", "String"),
        Map.entry("?number", "Integer"),
        Map.entry("?int", "Integer"),
        Map.entry("?double", "Double"),
        Map.entry("?float", "Double"),
        Map.entry("?date", "Date"),
        Map.entry("?time", "Date"),
        Map.entry("?datetime", "Date"),
        Map.entry("?date_if_unknown", "Date"),
        Map.entry("?time_if_unknown", "Date"),
        Map.entry("?datetime_if_unknown", "Date"),
        Map.entry("?iso", "String"),
        Map.entry("?iso_utc", "String"),
        Map.entry("?c", "String"),
        Map.entry("?has_content", "Boolean"),
        Map.entry("?exists", "Boolean"),
        Map.entry("?is_string", "Boolean"),
        Map.entry("?is_number", "Boolean"),
        Map.entry("?is_boolean", "Boolean"),
        Map.entry("?is_sequence", "Boolean"),
        Map.entry("?is_hash", "Boolean"),
        Map.entry("?is_date", "Boolean"),
        Map.entry("?is_method", "Boolean"),
        Map.entry("?is_transform", "Boolean"),
        Map.entry("?is_macro", "Boolean"),
        Map.entry("?is_hash_ex", "Boolean"),
        Map.entry("?is_sequence_ex", "Boolean"),
        Map.entry("?is_directive", "Boolean")
    );

    /** Integer类型命名模式 */
    private static final Set<Pattern> INT_PATTERNS = Set.of(
        Pattern.compile(".*score.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*rank.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*num.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*count.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*total.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*id$", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*index.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*level.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*grade.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*age.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*quantity.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*amount.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*year$", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*month$", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*day$", Pattern.CASE_INSENSITIVE)
    );

    /** Double类型命名模式 */
    private static final Set<Pattern> DOUBLE_PATTERNS = Set.of(
        Pattern.compile(".*rate.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*percent.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*ratio.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*probability.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*average.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*avg.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*gpa.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*fee.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*price.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*latitude.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*longitude.*", Pattern.CASE_INSENSITIVE)
    );

    /** Boolean类型命名模式 */
    private static final Set<Pattern> BOOLEAN_PATTERNS = Set.of(
        Pattern.compile("^is[A-Z].*"),
        Pattern.compile("^has[A-Z].*"),
        Pattern.compile("^can[A-Z].*"),
        Pattern.compile("^should[A-Z].*"),
        Pattern.compile("^will[A-Z].*"),
        Pattern.compile("^need[A-Z].*"),
        Pattern.compile(".*enabled.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*valid.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*flag.*", Pattern.CASE_INSENSITIVE)
    );

    /** Date类型命名模式 */
    private static final Set<Pattern> DATE_PATTERNS = Set.of(
        Pattern.compile(".*date.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*time.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*birth.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*deadline.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*expir.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*create.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*update.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*publish.*", Pattern.CASE_INSENSITIVE)
    );

    /** List类型命名模式 */
    private static final Set<Pattern> LIST_PATTERNS = Set.of(
        Pattern.compile(".*[Ll]ist$"),
        Pattern.compile(".*[Aa]rray$"),
        Pattern.compile(".*[Ss]et$"),
        Pattern.compile(".*[Ss]equence$"),
        Pattern.compile(".*[Cc]ollection$"),
        Pattern.compile(".*[Ii]tems$"),
        Pattern.compile(".*[Ee]ntries$"),
        Pattern.compile(".*[Oo]ptions$"),
        Pattern.compile("scores"),
        Pattern.compile("recommendations"),
        Pattern.compile("aspirations")
    );

    /** Map类型命名模式 */
    private static final Set<Pattern> MAP_PATTERNS = Set.of(
        Pattern.compile(".*[Mm]ap$"),
        Pattern.compile(".*[Dd]ict$"),
        Pattern.compile(".*[Hh]ash$"),
        Pattern.compile(".*config.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*setting.*", Pattern.CASE_INSENSITIVE),
        Pattern.compile(".*param.*", Pattern.CASE_INSENSITIVE)
    );

    /**
     * 综合推断变量类型
     *
     * @param varName 变量名 (如 student.name, scores[0].examType)
     * @param functions FreeMarker函数调用 (如 ?size, ?string("yyyy-MM-dd"))
     * @param isLoopVar 是否为循环变量引用
     * @param hasIndexAccess 是否包含索引访问 (如 scores[0])
     * @return 推断类型
     */
    public String inferType(String varName, String functions, boolean isLoopVar, boolean hasIndexAccess) {
        // 最高优先级: 内置函数决定返回类型
        if (functions != null && !functions.isEmpty()) {
            String funcType = inferFromFunction(functions);
            if (funcType != null) {
                return funcType;
            }
        }

        // 提取属性名 (student.name → name)
        String propertyName = extractPropertyName(varName);
        String rootName = extractRootName(varName);

        // 次高优先级: 索引访问 → List
        if (hasIndexAccess) {
            // scores[0] → List元素, scores[0].name → 继续推断属性
            if (propertyName != null && !propertyName.isEmpty() && !propertyName.equals(varName)) {
                return inferFromNaming(propertyName, isLoopVar);
            }
            return "List";
        }

        // 循环变量通常是List中的元素 → Object
        if (isLoopVar) {
            return "Object";
        }

        // 基于命名约定推断
        String namingType = inferFromNaming(propertyName, false);
        if (namingType != null) {
            return namingType;
        }

        // 兜底: 根据变量长度和结构推断
        if (propertyName.contains(".") || propertyName.contains("[")) {
            return "Object";
        }

        return "String";
    }

    /**
     * 从FreeMarker内置函数推断类型
     */
    private String inferFromFunction(String functions) {
        for (Map.Entry<String, String> entry : FUNC_TYPE_MAP.entrySet()) {
            if (functions.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * 基于命名约定推断类型
     */
    private String inferFromNaming(String name, boolean isLoopVar) {
        if (name == null || name.isEmpty()) {
            return isLoopVar ? "Object" : "String";
        }

        // 按优先级依次检查
        if (matchesAny(name, BOOLEAN_PATTERNS)) return "Boolean";
        if (matchesAny(name, DATE_PATTERNS)) return "Date";
        if (matchesAny(name, INT_PATTERNS)) return "Integer";
        if (matchesAny(name, DOUBLE_PATTERNS)) return "Double";
        if (matchesAny(name, LIST_PATTERNS)) return "List";
        if (matchesAny(name, MAP_PATTERNS)) return "Map";

        return null; // 无法确定，让上层处理
    }

    /**
     * 提取属性名 (student.name → name, scores[0].examType → examType)
     */
    private String extractPropertyName(String varName) {
        if (varName == null) return "";
        int lastDot = varName.lastIndexOf('.');
        if (lastDot >= 0) {
            return varName.substring(lastDot + 1);
        }
        // 处理 scores[0] → scores
        int bracket = varName.indexOf('[');
        if (bracket >= 0) {
            return varName.substring(0, bracket);
        }
        return varName;
    }

    /**
     * 提取根变量名 (student.name → student)
     */
    private String extractRootName(String varName) {
        if (varName == null) return "";
        int dotIdx = varName.indexOf('.');
        int bracketIdx = varName.indexOf('[');
        int end = Math.min(
            dotIdx >= 0 ? dotIdx : Integer.MAX_VALUE,
            bracketIdx >= 0 ? bracketIdx : Integer.MAX_VALUE
        );
        return end == Integer.MAX_VALUE ? varName : varName.substring(0, end);
    }

    /**
     * 检查变量名是否匹配任一模式
     */
    private boolean matchesAny(String name, Set<Pattern> patterns) {
        for (Pattern p : patterns) {
            if (p.matcher(name).matches()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 根据已知数据源Schema推断变量类型
     * 用于与数据源outputs交叉校验时提供类型对照
     *
     * @param varName 变量名
     * @param schemaType 数据源Schema中声明的类型
     * @return 标准化类型名
     */
    public String normalizeSchemaType(String schemaType) {
        if (schemaType == null) return "Object";

        String lower = schemaType.toLowerCase();
        return switch (lower) {
            case "varchar", "char", "text", "string", "clob" -> "String";
            case "int", "integer", "bigint", "smallint", "tinyint", "serial" -> "Integer";
            case "decimal", "numeric", "float", "double", "real" -> "Double";
            case "boolean", "bit" -> "Boolean";
            case "date", "timestamp", "time", "datetime" -> "Date";
            case "array", "jsonb", "json" -> "List";
            case "object", "map", "hash" -> "Map";
            default -> "Object";
        };
    }

    /**
     * 判断两个类型是否兼容
     * 用于校验模板变量类型与数据源输出类型是否匹配
     *
     * @param templateType 模板推断的类型
     * @param schemaType 数据源Schema类型
     * @return 是否兼容
     */
    public boolean isTypeCompatible(String templateType, String schemaType) {
        if (templateType == null || schemaType == null) return true; // 无法判断时默认兼容
        if (templateType.equals(schemaType)) return true;

        String normalizedSchema = normalizeSchemaType(schemaType);
        if (templateType.equals(normalizedSchema)) return true;

        // 特殊兼容规则
        // Integer ↔ Double (数字间兼容)
        if ((templateType.equals("Integer") && normalizedSchema.equals("Double")) ||
            (templateType.equals("Double") && normalizedSchema.equals("Integer"))) {
            return true;
        }

        // String 可以兼容任何类型 (FreeMarker自动toString)
        if (templateType.equals("String")) return true;

        // Object 兼容任何类型
        if (templateType.equals("Object") || normalizedSchema.equals("Object")) return true;

        return false;
    }
}
