# ============================================================
# 直接运行宿主机构建好的 target/*.jar：JRE 25 + 非 root 的 player 用户
# ============================================================
FROM eclipse-temurin:25-jre-alpine

ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

RUN apk add --no-cache tzdata curl \
    && ln -snf /usr/share/zoneinfo/$TZ /etc/localtime \
    && echo $TZ > /etc/timezone \
    && addgroup -g 10001 -S player \
    && adduser -u 10001 -S -G player -h /home/player player \
    && mkdir -p /app/uploads /app/logs /home/player \
    && chown -R player:player /app /home/player

WORKDIR /app

# 只复制构建产物，镜像内不拆层、不编译
COPY --chown=player:player target/*.jar application.jar

# 上传文件与滚动日志由 compose 命名卷挂载；目录已归属 player，可写
USER player:player

# server.port=9080（application.yaml），不是 Spring 默认的 8080
EXPOSE 9080

# readiness 探针：management.endpoint.health.probes.enabled=true
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD curl -fsS --max-time 3 http://127.0.0.1:9080/actuator/health/readiness || exit 1

ENTRYPOINT ["java", "-jar", "application.jar"]
