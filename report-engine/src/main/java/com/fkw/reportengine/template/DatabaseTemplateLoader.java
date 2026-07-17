package com.fkw.reportengine.template;

import com.fkw.common.TemplateNotFoundException;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.repository.TemplateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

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

    @Override
    public String loadTemplate(String templateCode) {
        ReportTemplate template = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new TemplateNotFoundException(templateCode));
        log.debug("[DatabaseTemplateLoader] 加载模板: code={}", templateCode);
        return template.getHtmlContent();
    }

    @Override
    public boolean supports(String templateCode) {
        return true;
    }
}
