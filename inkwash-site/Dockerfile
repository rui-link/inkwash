# ============================================================
# 基础：官方 nginx 1.31
# ============================================================
FROM nginx:1.31.3-alpine3.24 AS base

ENV TZ=Asia/Shanghai

RUN apk add --no-cache tzdata \
    && ln -snf /usr/share/zoneinfo/$TZ /etc/localtime \
    && echo $TZ > /etc/timezone \
    && addgroup -g 10001 -S player \
    && adduser -u 10001 -S -G player -h /home/player player \
    && mkdir -p /home/player /var/cache/nginx \
        /tmp/client_temp /tmp/proxy_temp /tmp/fastcgi_temp \
        /tmp/uwsgi_temp /tmp/scgi_temp \
    && chown -R player:player /home/player /var/cache/nginx /tmp

USER player:player

# ============================================================
# 用户端：直接复制宿主机/CI 构建好的 dist
# ============================================================
FROM base AS web

COPY nginx/nginx.conf /etc/nginx/nginx.conf
COPY nginx/site.conf /etc/nginx/conf.d/default.conf
COPY --chown=player:player packages/web/dist/ /usr/share/nginx/html/

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=10s --retries=3 \
    CMD wget -q -T 3 -O /dev/null http://127.0.0.1:8080/healthz || exit 1

# ============================================================
# 管理端：dist 必须以 --base=/admin/ 构建，网关会剥离 /admin/ 前缀
# ============================================================
FROM base AS admin

COPY nginx/nginx.conf /etc/nginx/nginx.conf
COPY nginx/site.conf /etc/nginx/conf.d/default.conf
COPY --chown=player:player packages/admin/dist/ /usr/share/nginx/html/

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=10s --retries=3 \
    CMD wget -q -T 3 -O /dev/null http://127.0.0.1:8080/healthz || exit 1

# ============================================================
# 网关：统一入口配置固化进镜像，运行时不再挂载配置文件
# ============================================================
FROM base AS gateway

COPY nginx/gateway.conf /etc/nginx/nginx.conf

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=10s --retries=3 \
    CMD wget -q -T 3 -O /dev/null http://127.0.0.1:8080/healthz || exit 1
