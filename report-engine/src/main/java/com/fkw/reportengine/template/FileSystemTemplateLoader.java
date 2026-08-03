package com.fkw.reportengine.template;

import com.fkw.common.TemplateNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 文件系统模板加载器（次优先级）
 *
 * 从 classpath 或本地文件系统加载 .ftl 模板文件。
 * 优先级50，在数据库加载失败后作为降级方案。
 *
 * 路径配置: diandian.report.template-dir（默认 classpath:templates/）
 * 文件命名: {templateCode}.ftl
 */
@Slf4j
@Component
public class FileSystemTemplateLoader implements TemplateSourceLoader {

    /** 模板文件目录（支持 classpath: 前缀） */
    @Value("${diandian.report.template-dir:classpath:templates/}")
    private String templateDir;

    @Override
    public String getSourceType() {
        return "FILESYSTEM";
    }

    @Override
    public int getPriority() {
        return 50;
    }

    /**
     * 从文件系统加载模板
     *
     * @param templateCode 模板编码
     * @return FreeMarker模板源码
     * @throws TemplateNotFoundException 模板文件不存在时抛出
     */
    @Override
    public String loadTemplate(String templateCode) {
        String content = readFromPath(templateCode);
        if (content == null) {
            throw new TemplateNotFoundException(templateCode);
        }
        log.debug("[FileSystemTemplateLoader] 加载模板: code={}", templateCode);
        return content;
    }

    /**
     * 检查模板文件是否存在
     */
    @Override
    public boolean supports(String templateCode) {
        if (templateDir.startsWith("classpath:")) {
            String resourcePath = templateDir.substring("classpath:".length()) + templateToFileName(templateCode);
            return new ClassPathResource(resourcePath).exists();
        }
        return Files.exists(Paths.get(templateDir, templateToFileName(templateCode)));
    }

    /**
     * 从classpath或本地路径读取模板内容
     */
    private String readFromPath(String templateCode) {
        try {
            if (templateDir.startsWith("classpath:")) {
                String resourcePath = templateDir.substring("classpath:".length()) + templateToFileName(templateCode);
                ClassPathResource resource = new ClassPathResource(resourcePath);
                if (resource.exists()) {
                    return new String(resource.getInputStream().readAllBytes());
                }
            } else {
                Path filePath = Paths.get(templateDir, templateToFileName(templateCode));
                if (Files.exists(filePath)) {
                    return Files.readString(filePath);
                }
            }
        } catch (IOException e) {
            log.warn("[FileSystemTemplateLoader] 读取模板失败: code={}, error={}", templateCode, e.getMessage());
        }
        return null;
    }

    /**
     * 模板编码 → 文件名
     *
     * @param templateCode 模板编码
     * @return 对应的 .ftl 文件路径
     */
    private String templateToFileName(String templateCode) {
        return templateCode + ".ftl";
    }
}
