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

@Slf4j
@Component
public class FileSystemTemplateLoader implements TemplateSourceLoader {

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

    @Override
    public String loadTemplate(String templateCode) {
        String content = readFromPath(templateCode);
        if (content == null) {
            throw new TemplateNotFoundException(templateCode);
        }
        log.debug("[FileSystemTemplateLoader] 加载模板: code={}", templateCode);
        return content;
    }

    @Override
    public boolean supports(String templateCode) {
        if (templateDir.startsWith("classpath:")) {
            String resourcePath = templateDir.substring("classpath:".length()) + templateToFileName(templateCode);
            return new ClassPathResource(resourcePath).exists();
        }
        return Files.exists(Paths.get(templateDir, templateToFileName(templateCode)));
    }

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

    private String templateToFileName(String templateCode) {
        return templateCode + ".ftl";
    }
}
