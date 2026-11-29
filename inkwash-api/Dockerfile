# ============================================================
# 1) 拆层：直接使用宿主机/CI 构建好的 target/*.jar
# ============================================================
FROM eclipse-temurin:25-jre-alpine AS layers

WORKDIR /workspace
COPY target/*.jar application.jar

# Spring Boot executable jar 的 tools 模式：按 layers.idx 拆成
# dependencies / spring-boot-loader / snapshot-dependencies / application，
# 让 Docker 只重建真正变化的应用层；不做任何源码编译。
RUN java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# ============================================================
# 2) 运行：JRE 25 + 非 root 的 player 用户
# ============================================================
FROM eclipse-temurin:25-jre-alpine AS runtime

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

# 依赖层变化最少放在最前，应用层放最后，最大化层缓存命中
COPY --from=layers --chown=player:player /workspace/extracted/dependencies/ ./
COPY --from=layers --chown=player:player /workspace/extracted/spring-boot-loader/ ./
COPY --from=layers --chown=player:player /workspace/extracted/snapshot-dependencies/ ./
COPY --from=layers --chown=player:player /workspace/extracted/application/ ./

# 上传文件与滚动日志由 compose 命名卷挂载；目录已归属 player，可写
USER player:player

# server.port=9080（application.yaml），不是 Spring 默认的 8080
EXPOSE 9080

# readiness 探针：management.endpoint.health.probes.enabled=true
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD curl -fsS --max-time 3 http://127.0.0.1:9080/actuator/health/readiness || exit 1

# Boot 4 拆层后的 application.jar 是瘦 jar，依赖在 ./lib，直接 java -jar 即可
ENTRYPOINT ["java", "-jar", "application.jar"]
