package com.fkw.reportengine.template;

public interface TemplateSourceLoader {

    String getSourceType();

    String loadTemplate(String templateCode);

    boolean supports(String templateCode);

    default int getPriority() {
        return 0;
    }
}
