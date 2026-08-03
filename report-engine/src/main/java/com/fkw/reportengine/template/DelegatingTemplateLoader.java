package com.fkw.reportengine.template;

import com.fkw.common.TemplateNotFoundException;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/**
 * 委托式模板加载器
 *
 * 聚合所有 TemplateSourceLoader 实现，按优先级链式尝试加载。
 * 当高优先级加载器失败（TemplateNotFoundException）时，自动降级到下一个。
 *
 * 加载链: DatabaseTemplateLoader(100) → FileSystemTemplateLoader(50)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DelegatingTemplateLoader {

    /** 所有模板加载器（Spring自动注入） */
    private final List<TemplateSourceLoader> loaders;

    /**
     * 初始化时按优先级降序排序
     */
    @PostConstruct
    public void init() {
        loaders.sort(Comparator.comparingInt(TemplateSourceLoader::getPriority).reversed());
        log.info("[DelegatingTemplateLoader] 初始化完成, 加载器: {}",
                loaders.stream().map(l -> l.getSourceType() + "(" + l.getPriority() + ")").toList());
    }

    /**
     * 链式加载模板：依次尝试各加载器，直到成功或全部失败
     *
     * @param templateCode 模板编码
     * @return FreeMarker模板源码
     * @throws TemplateNotFoundException 所有加载器均失败时抛出
     */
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
