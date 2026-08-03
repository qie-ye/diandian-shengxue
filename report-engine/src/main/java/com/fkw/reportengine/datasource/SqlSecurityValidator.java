package com.fkw.reportengine.datasource;

import com.fkw.common.ErrorCode;
import com.fkw.common.ApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SQL安全校验器
 * 
 * 模板保存时自动触发三关校验：
 * 1. 仅允许SELECT语句（拦截DELETE/INSERT/UPDATE/DROP等）
 * 2. 表前缀白名单（t_report_/t_template_/t_section_）
 * 3. 无WHERE子句告警（不阻断，仅WARN日志）
 * 
 * 违规后果：
 * - 规则1/2: 抛出ApiException，拒绝保存
 * - 规则3: WARN日志告警
 */
@Slf4j
@Component
public class SqlSecurityValidator {

    /** 允许的表/视图前缀 */
    private static final Set<String> ALLOWED_PREFIXES = Set.of("t_report_", "t_template_", "t_section_");

    /** 提取FROM/JOIN后的表名 */
    private static final Pattern TABLE_PATTERN = Pattern.compile(
        "(?:FROM|JOIN)\\s+([`a-zA-Z_]\\w*(?:\\.[a-zA-Z_]\\w*)?)",
        Pattern.CASE_INSENSITIVE
    );

    /**
     * 执行完整的三关校验
     * 
     * @param sql 待校验的SQL语句
     * @throws ApiException 校验失败时抛出
     */
    public void validate(String sql) {
        if (sql == null || sql.trim().isEmpty()) {
            return;
        }
        validateReadOnly(sql);
        validateTablePrefix(sql);
        warnIfNoWhereClause(sql);
    }

    /**
     * 规则1: 仅允许SELECT查询
     * 违规 → ErrorCode 10501
     */
    public void validateReadOnly(String sql) {
        String trimmed = sql.trim();
        // 去除前导注释后检查
        String upper = trimmed.toUpperCase();
        
        // 拦截非SELECT语句
        if (!upper.startsWith("SELECT")) {
            throw new ApiException(ErrorCode.SQL_NOT_SELECT.getCode(),
                "SQL_LOCAL仅支持SELECT查询。当前语句: " + trimmed.substring(0, Math.min(50, trimmed.length())));
        }

        // 额外检查: 禁止多语句（分号）
        if (upper.contains(";")) {
            throw new ApiException(ErrorCode.SQL_NOT_SELECT.getCode(),
                "SQL_LOCAL禁止多语句执行。语句包含分号。");
        }
    }

    /**
     * 规则2: 表前缀白名单
     * 仅允许t_report_, t_template_, t_section_ 前缀的表
     * 违规 ErrorCode 10502
     */
    public void validateTablePrefix(String sql) {
        Matcher matcher = TABLE_PATTERN.matcher(sql);
        
        while (matcher.find()) {
            String tableRef = matcher.group(1).replaceAll("[`\"']", "");
            
            // 允许子查询和表达式（不含点号的简单标识符可能是别名）
            if (tableRef.contains(".")) {
                // 数据库.表名格式，检查表名部分
                String tableName = tableRef.substring(tableRef.lastIndexOf('.') + 1);
                if (!isAllowedPrefix(tableName)) {
                    throw new ApiException(ErrorCode.SQL_TABLE_PREFIX_FORBIDDEN.getCode(),
                        "SQL_LOCAL仅允许t_report_/t_template_/t_section_前缀表。违规表: " + tableName);
                }
            } else {
                if (!isAllowedPrefix(tableRef)) {
                    throw new ApiException(ErrorCode.SQL_TABLE_PREFIX_FORBIDDEN.getCode(),
                        "SQL_LOCAL仅允许t_report_前缀表。违规表: " + tableRef);
                }
            }
        }
    }

    /**
     * 规则3: 无WHERE子句告警
     * 不阻断，仅记录WARN日志
     */
    public void warnIfNoWhereClause(String sql) {
        String upper = sql.toUpperCase();
        // 排除可能包含WHERE子查询的情况，只检查顶层WHERE
        if (!upper.matches(".*\\bWHERE\\b.*")) {
            log.warn("[SQL安全告警] SQL_LOCAL无WHERE条件可能导致全表扫描: {}",
                sql.substring(0, Math.min(100, sql.length())));
        }
    }

    /**
     * 检查表名是否允许
     */
    private boolean isAllowedPrefix(String tableName) {
        return ALLOWED_PREFIXES.stream().anyMatch(tableName::startsWith);
    }
}
