package com.fkw.reportengine.template;

import com.fkw.common.TemplateNotFoundException;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.repository.TemplateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 数据库模板加载器（最高优先级）
 *
 * 从 MySQL t_report_template 表加载模板HTML内容。
 * 优先级100，在所有加载器中优先尝试。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DatabaseTemplateLoader implements TemplateSourceLoader {

    private final TemplateRepository templateRepository;

    @Override
    public String getSourceType() {
        return "DATABASE";
    }

    @Override
    public int getPriority() {
        return 100;
    }

    /**
     * 从数据库加载模板HTML内容
     *
     * @param templateCode 模板编码
     * @return 模板HTML源码
     * @throws TemplateNotFoundException 模板不存在时抛出
     */
    @Override
    public String loadTemplate(String templateCode) {
        ReportTemplate template = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new TemplateNotFoundException(templateCode));
        log.debug("[DatabaseTemplateLoader] 加载模板: code={}", templateCode);
        return template.getHtmlContent();
    }

    /**
     * 数据库加载器始终支持所有模板（通过 template_code 查询）
     */
    @Override
    public boolean supports(String templateCode) {
        return true;
    }
}
