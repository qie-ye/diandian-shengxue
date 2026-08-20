package com.fkw.common;

import lombok.Getter;

/**
 * 统一错误码枚举（5位分段）
 * 
 * 码段划分：
 * 0         = 成功
 * 10000~10099 = 参数错误
 * 10100~10199 = 模板不存在/版本无效
 * 10200~10299 = 变量缺失/校验失败
 * 10300~10399 = PDF生成失败
 * 10400~10499 = 安全拦截（XSS等）
 * 10500~10599 = 数据源配置错误
 * 10600~10699 = AI校验失败
 * 10700~10799 = 能量豆相关（app-service定义）
 * 10800~10899 = 服务间调用失败
 * 10900~10999 = 业务逻辑错误
 */
@Getter
public enum ErrorCode {

    // ========== 成功 ==========
    SUCCESS(0, "success"),

    // ========== 参数错误 100xx ==========
    PARAM_INVALID(10001, "参数非法"),
    PARAM_MISSING(10002, "缺少必填参数"),
    PARAM_TYPE_MISMATCH(10003, "参数类型不匹配"),

    // ========== 模板相关 101xx ==========
    TEMPLATE_NOT_FOUND(10101, "模板不存在"),
    TEMPLATE_STATUS_INVALID(10102, "模板状态不允许此操作"),
    TEMPLATE_VERSION_NOT_FOUND(10103, "模板版本不存在"),
    TEMPLATE_CODE_EXISTS(10104, "模板代码已存在"),

    // ========== 变量相关 102xx ==========
    VARIABLE_MISSING(10201, "必填变量缺失"),
    VARIABLE_TYPE_MISMATCH(10202, "变量类型不匹配"),
    VARIABLE_CONTRACT_VIOLATION(10203, "变量契约校验失败"),
    TEMPLATE_VARIABLE_INVALID(10204, "模板变量校验未通过"),

    // ========== PDF相关 103xx ==========
    PDF_GENERATE_FAILED(10301, "PDF生成失败"),
    ASPIRATION_EMPTY(10906, "志愿表为空，请先填报志愿再生成分析报告"),
    PDF_GENERATE_TIMEOUT(10302, "PDF生成超时"),
    PDF_FONT_MISSING(10303, "PDF字体缺失"),

    // ========== 安全相关 104xx ==========
    XSS_CONTENT_BLOCKED(10401, "XSS内容被拦截"),
    SQL_INJECTION_BLOCKED(10402, "SQL注入被拦截"),
    UNSAFE_TEMPLATE(10403, "模板包含危险指令"),
    UNAUTHORIZED(10404, "未登录或Token无效"),
    TOKEN_EXPIRED(10405, "Token已过期，请重新登录"),
    LOGIN_FAILED(10406, "用户名或密码错误"),
    USER_NOT_FOUND(10407, "用户不存在"),
    USER_DISABLED(10408, "用户已被禁用"),

    // ========== 数据源相关 105xx ==========
    SQL_NOT_SELECT(10501, "SQL_LOCAL仅支持SELECT语句"),
    SQL_TABLE_PREFIX_FORBIDDEN(10502, "SQL_LOCAL仅允许t_report_/t_template_/t_section_前缀表"),
    DATASOURCE_EXECUTE_FAILED(10503, "数据源执行失败"),
    DATASOURCE_TIMEOUT(10504, "数据源调用超时"),
    DATASOURCE_CONFIG_INVALID(10505, "数据源配置非法"),
    REMOTE_DATASOURCE_ERROR(10506, "REMOTE数据源调用失败"),

    // ========== AI相关 106xx ==========
    AI_CHECK_FAILED(10601, "AI校验失败"),
    AI_FORMAT_INVALID(10602, "AI返回格式不符合JSON Schema"),
    AI_FACT_ERROR(10603, "AI事实校验未通过"),
    AI_CALL_TIMEOUT(10604, "大模型API调用超时"),
    AI_RETRY_EXHAUSTED(10605, "AI重试次数已耗尽"),

    // ========== 服务间调用 108xx ==========
    DATA_ASSET_CALL_FAILED(10801, "data-asset调用失败"),
    DATA_ASSET_TIMEOUT(10802, "data-asset调用超时"),
    SERVICE_UNAVAILABLE(10803, "服务暂不可用"),

    // ========== 业务逻辑 109xx ==========
    GENERATE_DUPLICATE(10901, "重复提交，请勿频繁操作"),
    GENERATE_RENDER_FAILED(10902, "模板渲染失败"),
    GENERATE_FAILED(10903, "报告生成失败"),
    INSUFFICIENT_ENERGY(10904, "能量豆不足"),
    RATE_LIMITED(10905, "请求过于频繁"),
    REPORT_GENERATING(10907, "报告生成中，请稍后再试"),
    REPORT_EXPIRED(10908, "报告已过期或不存在"),

    // ========== 智能体模板编排平台（ATB）110xx 模板域 / 111xx 组件域 ==========
    BUILDER_TEMPLATE_NOT_FOUND(11001, "编排模板不存在"),
    BUILDER_TEMPLATE_CODE_EXISTS(11002, "模板编码已存在"),
    BUILDER_GATEWAY_FAIL(11005, "发布门禁未通过"),
    BUILDER_NO_ROLLBACK_TARGET(11006, "无可回滚的已验证版本"),
    BUILDER_TREE_INVALID(11007, "模板树硬校验失败"),
    BUILDER_COMPONENT_NOT_FOUND(11101, "组件不存在"),
    BUILDER_COMPONENT_CODE_EXISTS(11102, "组件编码已存在"),
    BUILDER_COMPONENT_UNPUBLISHED(11103, "引用未发布组件"),
    BUILDER_COMPONENT_INCOMPATIBLE(11104, "组件变更破坏兼容性"),
    BUILDER_RENDER_FAILED(11201, "预览渲染失败"),
    BUILDER_BIND_INVALID(11202, "数据绑定非法"),

    // ========== 系统错误 ==========
    INTERNAL_ERROR(99999, "系统内部错误"),
    CONFIG_INVALID(99998, "配置参数非法");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
