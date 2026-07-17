package com.fkw.reportengine.datasource;

import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SQL安全校验器单元测试
 * 
 * 测试覆盖（对齐文档§第七层测试边界）:
 * - 正常SELECT通过
 * - DELETE/INSERT/UPDATE拦截
 * - 表前缀白名单（t_report_/v_report_）
 * - 跨前缀表拦截
 * - 无WHERE告警（不阻断）
 * - 注释注入
 * - 多语句拦截
 */
class SqlSecurityValidatorTest {

    private SqlSecurityValidator validator;

    @BeforeEach
    void setUp() {
        validator = new SqlSecurityValidator();
    }

    @Test
    @DisplayName("正常SELECT查询应通过")
    void validateReadOnly_WithSelectQuery_ReturnsOk() {
        String sql = "SELECT id, name FROM v_report_student WHERE student_id = #{studentId}";
        assertDoesNotThrow(() -> validator.validate(sql));
    }

    @Test
    @DisplayName("DELETE语句应被拦截")
    void validateReadOnly_WithDeleteQuery_ThrowsException() {
        String sql = "DELETE FROM v_report_student WHERE id = 1";
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(sql));
        assertEquals(ErrorCode.SQL_NOT_SELECT.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("INSERT语句应被拦截")
    void validateReadOnly_WithInsertQuery_ThrowsException() {
        String sql = "INSERT INTO v_report_student (name) VALUES ('test')";
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(sql));
        assertEquals(ErrorCode.SQL_NOT_SELECT.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("UPDATE语句应被拦截")
    void validateReadOnly_WithUpdateQuery_ThrowsException() {
        String sql = "UPDATE v_report_student SET name = 'test' WHERE id = 1";
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(sql));
        assertEquals(ErrorCode.SQL_NOT_SELECT.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("DROP语句应被拦截")
    void validateReadOnly_WithDropQuery_ThrowsException() {
        String sql = "DROP TABLE v_report_student";
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(sql));
        assertEquals(ErrorCode.SQL_NOT_SELECT.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("t_report_前缀表应通过")
    void validateTablePrefix_WithAllowedPrefix_ReturnsOk() {
        String sql = "SELECT * FROM t_report_template WHERE id = 1";
        assertDoesNotThrow(() -> validator.validate(sql));
    }

    @Test
    @DisplayName("v_report_前缀视图应通过")
    void validateTablePrefix_WithViewPrefix_ReturnsOk() {
        String sql = "SELECT * FROM v_report_student WHERE student_id = #{id}";
        assertDoesNotThrow(() -> validator.validate(sql));
    }

    @Test
    @DisplayName("app_前缀表应被拦截")
    void validateTablePrefix_WithAppPrefix_ThrowsException() {
        String sql = "SELECT * FROM app_student WHERE id = 1";
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(sql));
        assertEquals(ErrorCode.SQL_TABLE_PREFIX_FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("da_前缀表应被拦截")
    void validateTablePrefix_WithDaPrefix_ThrowsException() {
        String sql = "SELECT * FROM da_university WHERE id = 1";
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(sql));
        assertEquals(ErrorCode.SQL_TABLE_PREFIX_FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("JOIN跨前缀表应被拦截")
    void validateTablePrefix_WithJoinForbidden_ThrowsException() {
        String sql = "SELECT * FROM v_report_student s JOIN app_user u ON s.id = u.id";
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(sql));
        assertEquals(ErrorCode.SQL_TABLE_PREFIX_FORBIDDEN.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("多语句（含分号）应被拦截")
    void validateReadOnly_WithSemicolon_ThrowsException() {
        String sql = "SELECT * FROM v_report_student; DROP TABLE v_report_student";
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(sql));
        assertEquals(ErrorCode.SQL_NOT_SELECT.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("空SQL应通过（无操作）")
    void validate_WithEmptySql_ReturnsOk() {
        assertDoesNotThrow(() -> validator.validate(""));
        assertDoesNotThrow(() -> validator.validate(null));
    }

    @Test
    @DisplayName("复杂WHERE条件应通过")
    void validate_WithComplexWhere_ReturnsOk() {
        String sql = "SELECT id, name, score FROM v_report_scores " +
            "WHERE student_id = #{studentId} AND exam_type = '一模' " +
            "ORDER BY exam_date DESC LIMIT 5";
        assertDoesNotThrow(() -> validator.validate(sql));
    }

    @Test
    @DisplayName("子查询应通过")
    void validate_WithSubQuery_ReturnsOk() {
        String sql = "SELECT * FROM v_report_student WHERE id IN " +
            "(SELECT student_id FROM v_report_scores WHERE score > 600)";
        assertDoesNotThrow(() -> validator.validate(sql));
    }

    @Test
    @DisplayName("注释注入尝试应被拦截（以/开头）")
    void validateReadOnly_WithCommentInjection_ThrowsException() {
        String sql = "/* SELECT */ DELETE FROM v_report_student WHERE id = 1";
        ApiException ex = assertThrows(ApiException.class, () -> validator.validate(sql));
        assertEquals(ErrorCode.SQL_NOT_SELECT.getCode(), ex.getCode());
    }
}
