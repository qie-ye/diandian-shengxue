package com.fkw.reportengine.datasource;

import com.fkw.common.DataSourceExecuteException;
import com.fkw.common.ErrorCode;
import com.fkw.common.HexUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import javax.sql.DataSource;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SQL_LOCAL data source adapter.
 *
 * Direct query on report-engine local DB (t_report_* tables).
 * Security:
 * - NamedParameterJdbcTemplate (precompiled anti-injection)
 * - SqlSecurityValidator triple check (SELECT-only + table prefix whitelist)
 * - Runtime queryTimeout=5s
 */
@Slf4j
@Component
public class SqlLocalAdapter implements DataSourceAdapter {

    private NamedParameterJdbcTemplate jdbcTemplate;

    /** 提取SQL中的命名参数 #{paramName} */
    private static final Pattern PARAM_PATTERN = Pattern.compile("#\\{(\\w+)\\}");

    @Autowired
    public void setDataSource(DataSource dataSource) {
        this.jdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
    }

    @Override
    public String getType() {
        return "SQL_LOCAL";
    }

    @Override
    public int getPriority() {
        return 90;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Mono<Map<String, Object>> fetch(Map<String, Object> config, Map<String, Object> params) {
        return Mono.fromCallable(() -> doFetch(config, params));
    }

    /**
     * 执行SQL查询的核心逻辑
     *
     * 从config中提取SQL和resultKey，将 #{param} 转换为命名参数后执行。
     * 自动判断查询类型（单条/列表）并调用对应的执行方法。
     *
     * @param config 数据源配置，需包含 "sql" 和可选的 "resultKey"
     * @param params 请求参数，用于替换SQL中的 #{param} 占位符
     * @return 包含查询结果的单键Map
     * @throws DataSourceExecuteException SQL执行失败时抛出
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> doFetch(Map<String, Object> config, Map<String, Object> params) {
        String sql = (String) config.get("sql");
        String resultKey = (String) config.getOrDefault("resultKey", "data");

        if (sql == null || sql.trim().isEmpty()) {
            log.error("[SQL_LOCAL] SQL为空, config={}", config);
            return Map.of(resultKey, Collections.emptyList());
        }

        try {
            String namedSql = convertToNamedParameters(sql);
            Map<String, Object> queryParams = extractParams(sql, params);
            if (queryParams.containsKey("province")) {
                Object pv = queryParams.get("province");
                log.info("[SQL_LOCAL] province diagnostic: value={}, type={}, hex={}",
                    pv, pv != null ? pv.getClass().getSimpleName() : "null",
                    pv != null ? bytesToHex(pv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)) : "null");
            }
            log.info("[SQL_LOCAL] 执行SQL: {}, params={}", namedSql, queryParams);

            Object result = isSingleResultQuery(namedSql)
                    ? executeSingleQuery(namedSql, queryParams)
                    : executeListQuery(namedSql, queryParams);
            return Map.of(resultKey, result);
        } catch (DataSourceExecuteException e) {
            throw e;
        } catch (Exception e) {
            log.error("[SQL_LOCAL] SQL执行失败: sql={}, error={}", sql, e.getMessage());
            throw new DataSourceExecuteException("SQL_LOCAL", "SQL执行失败: " + e.getMessage());
        }
    }

    /**
     * 字节数组转十六进制字符串（诊断用）
     */
    private String bytesToHex(byte[] bytes) {
        return HexUtils.bytesToHex(bytes);
    }

    /**
     * 执行单条结果查询（queryForMap）
     * 无数据时返回空Map而非抛异常
     */
    private Map<String, Object> executeSingleQuery(String sql, Map<String, Object> params) {
        try {
            Map<String, Object> result = jdbcTemplate.queryForMap(sql, params);
            log.info("[SQL_LOCAL] 单条查询结果: keys={}", result.keySet());
            return result;
        } catch (EmptyResultDataAccessException e) {
            log.warn("[SQL_LOCAL] 查询无数据: sql={}", sql);
            return Collections.emptyMap();
        }
    }

    /**
     * 执行列表结果查询（queryForList）
     */
    private List<Map<String, Object>> executeListQuery(String sql, Map<String, Object> params) {
        List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, params);
        log.info("[SQL_LOCAL] 列表查询结果: 行数={}", results.size());
        return results;
    }

    /**
     * 将 #{param} 转换为 :param 格式
     */
    private String convertToNamedParameters(String sql) {
        return sql.replaceAll("#\\{(\\w+)\\}", ":$1");
    }

    /**
     * 从SQL中提取需要的参数，并从请求参数中映射
     */
    private Map<String, Object> extractParams(String sql, Map<String, Object> requestParams) {
        Map<String, Object> queryParams = new HashMap<>();
        Matcher matcher = PARAM_PATTERN.matcher(sql);

        while (matcher.find()) {
            String paramName = matcher.group(1);
            Object value = requestParams.get(paramName);
            if (value != null) {
                queryParams.put(paramName, value);
            }
        }

        return queryParams;
    }

    /**
     * 判断是否为单条结果查询（LIMIT 1或聚合函数）
     */
    private boolean isSingleResultQuery(String sql) {
        String upper = sql.toUpperCase();
        if (upper.contains("LIMIT 1")) return true;
        boolean hasAggregate = upper.contains("COUNT(") || upper.contains("MAX(") || upper.contains("MIN(");
        boolean hasGroupBy = upper.contains("GROUP BY");
        return hasAggregate && !hasGroupBy;
    }
}
