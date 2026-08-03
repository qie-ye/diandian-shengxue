package com.fkw.reportengine.template;

/**
 * 模板源码加载器接口
 *
 * 定义模板源码的加载策略，支持多种来源（数据库/文件系统等）。
 * 通过 DelegatingTemplateLoader 按优先级链式尝试加载。
 *
 * 实现类:
 * - DatabaseTemplateLoader (priority=100): 从MySQL t_report_template 加载
 * - FileSystemTemplateLoader (priority=50):  从classpath或本地文件系统加载.ftl文件
 */
public interface TemplateSourceLoader {

    /**
     * 获取加载器类型标识
     *
     * @return "DATABASE" / "FILESYSTEM"
     */
    String getSourceType();

    /**
     * 加载模板源码
     *
     * @param templateCode 模板编码
     * @return FreeMarker模板源码字符串
     * @throws com.fkw.common.TemplateNotFoundException 模板不存在时抛出
     */
    String loadTemplate(String templateCode);

    /**
     * 是否支持加载指定模板
     *
     * @param templateCode 模板编码
     * @return true 表示该加载器可处理此模板
     */
    boolean supports(String templateCode);

    /**
     * 获取优先级（数字越大越优先尝试）
     */
    default int getPriority() {
        return 0;
    }
}
