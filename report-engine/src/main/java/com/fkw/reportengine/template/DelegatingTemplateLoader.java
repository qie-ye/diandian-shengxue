package com.fkw.reportengine.template;

import com.fkw.common.TemplateNotFoundException;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class DelegatingTemplateLoader {

    private final List<TemplateSourceLoader> loaders;

    @PostConstruct
    public void init() {
        loaders.sort(Comparator.comparingInt(TemplateSourceLoader::getPriority).reversed());
        log.info("[DelegatingTemplateLoader] 初始化完成, 加载器: {}",
                loaders.stream().map(l -> l.getSourceType() + "(" + l.getPriority() + ")").toList());
    }

    public String load(String templateCode) {
        for (TemplateSourceLoader loader : loaders) {
            if (loader.supports(templateCode)) {
                try {
                    String content = loader.loadTemplate(templateCode);
                    log.debug("[DelegatingTemplateLoader] 通过{}加载模板: {}", loader.getSourceType(), templateCode);
                    return content;
                } catch (TemplateNotFoundException e) {
                    log.debug("[DelegatingTemplateLoader] {}加载失败, 尝试下一个: {}", loader.getSourceType(), templateCode);
                }
            }
        }
        throw new TemplateNotFoundException(templateCode);
    }
}
