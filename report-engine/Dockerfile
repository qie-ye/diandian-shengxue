# ============================================================
# 点点升学 · 报告引擎 Docker镜像
#
# 构建: docker build -t report-engine .
# 运行: docker run -p 8082:8082 --env-file .env report-engine
# ============================================================

FROM eclipse-temurin:21-jre-alpine

LABEL maintainer="diandian-team"
LABEL app="report-engine"

# 安装中文字体 (PDF渲染必需)
RUN apk add --no-cache \
    fontconfig \
    ttf-dejavu \
    && mkdir -p /opt/fonts

# 复制中文字体
COPY src/main/resources/fonts/*.ttf /opt/fonts/ 2>/dev/null || true

# 如果没有预置字体，下载开源中文字体
RUN if [ ! -f /opt/fonts/SimSun.ttf ]; then \
        apk add --no-cache wget \
        && wget -q -O /tmp/wqy.zip https://github.com/anthonyfok/fonts-wqy-zenhei/raw/master/wqy-zenhei.ttc \
        && cp /tmp/wqy.zip /opt/fonts/SimSun.ttf \
        && rm /tmp/wqy.zip; \
    fi

# 创建应用目录
WORKDIR /app

# 复制JAR
COPY target/report-engine-*.jar app.jar

# 非root运行
RUN addgroup -S appgroup && adduser -S appuser -G appgroup \
    && chown -R appuser:appgroup /app /opt/fonts
USER appuser

# JVM参数优化
ENV JAVA_OPTS="-XX:+UseG1GC \
    -XX:MaxRAMPercentage=75.0 \
    -XX:InitialRAMPercentage=50.0 \
    -Djava.awt.headless=true \
    -Dfile.encoding=UTF-8 \
    -Duser.timezone=Asia/Shanghai"

# 暴露端口
EXPOSE 8082

# 健康检查
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD wget --no-verbose --tries=1 --spider http://localhost:8082/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
