# syntax=docker/dockerfile:1

# ============================================================
# 1) 构建：Maven + JDK 25（与 pom.xml 的 java.version 对齐）
# ============================================================
FROM maven:3.9-eclipse-temurin-25 AS build

WORKDIR /workspace

# 先只复制 POM：依赖未变时可复用缓存层，不必重复下载
COPY pom.xml ./
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -Pprod -DskipTests dependency:go-offline

COPY src ./src

# -Pprod 会停用 activeByDefault 的 dev-deps（H2 / devtools），
# 防止把开发期依赖打进生产镜像
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -Pprod -DskipTests package

# ============================================================
# 2) 分层：按 Spring Boot 官方 layertools 拆分可执行 jar
# ============================================================
FROM eclipse-temurin:25-jre-alpine AS layers

WORKDIR /workspace
COPY --from=build /workspace/target/*.jar application.jar
RUN java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# ============================================================
# 3) 运行：仅 JRE、非 root、可直接配合只读根文件系统
# ============================================================
FROM eclipse-temurin:25-jre-alpine AS runtime

ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

RUN apk add --no-cache tzdata curl \
    && ln -snf /usr/share/zoneinfo/$TZ /etc/localtime \
    && echo $TZ > /etc/timezone \
    && addgroup -g 10001 -S inkwash \
    && adduser -u 10001 -S -G inkwash -h /app inkwash

WORKDIR /app

# 依赖层变化最少放在最前，应用层放最后，最大化层缓存命中
COPY --from=layers --chown=10001:10001 /workspace/extracted/dependencies/ ./
COPY --from=layers --chown=10001:10001 /workspace/extracted/spring-boot-loader/ ./
COPY --from=layers --chown=10001:10001 /workspace/extracted/snapshot-dependencies/ ./
COPY --from=layers --chown=10001:10001 /workspace/extracted/application/ ./

# 上传文件与滚动日志由 compose 命名卷挂载；预先建目录保证非 root 可写
RUN mkdir -p /app/uploads /app/logs \
    && chown -R 10001:10001 /app

USER 10001:10001

# server.port=9080（application.yaml），不是 Spring 默认的 8080
EXPOSE 9080

# readiness 探针：management.endpoint.health.probes.enabled=true
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD curl -fsS --max-time 3 http://127.0.0.1:9080/actuator/health/readiness || exit 1

ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
