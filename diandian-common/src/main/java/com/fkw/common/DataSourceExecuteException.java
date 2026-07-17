package com.fkw.common;

/**
 * 数据源执行异常
 * ErrorCode: 10503
 * 
 * SQL_LOCAL执行失败、REMOTE调用超时等场景
 */
public class DataSourceExecuteException extends ApiException {

    public DataSourceExecuteException(String dataSourceId) {
        super(ErrorCode.DATASOURCE_EXECUTE_FAILED.getCode(), 
            "数据源执行失败: " + dataSourceId);
    }

    public DataSourceExecuteException(String dataSourceId, Throwable cause) {
        super(ErrorCode.DATASOURCE_EXECUTE_FAILED.getCode(), 
            "数据源执行失败: " + dataSourceId, cause);
    }

    public DataSourceExecuteException(String dataSourceId, String detail) {
        super(ErrorCode.DATASOURCE_EXECUTE_FAILED.getCode(), 
            "数据源执行失败: " + dataSourceId + " - " + detail);
    }
}
