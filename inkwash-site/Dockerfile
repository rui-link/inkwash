# syntax=docker/dockerfile:1

# ============================================================
# 1) 依赖层：pnpm workspace 清单 + 锁文件
# ============================================================
FROM node:22-bookworm-slim AS deps

# pnpm 版本与 package.json 的 packageManager 保持一致
RUN npm install -g pnpm@9.0.0

WORKDIR /app

COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
COPY packages/share/package.json packages/share/
COPY packages/web/package.json packages/web/
COPY packages/admin/package.json packages/admin/

RUN --mount=type=cache,id=pnpm,target=/pnpm/store \
    pnpm install --frozen-lockfile --store-dir=/pnpm/store

# 源码放在依赖层之后：只改业务代码时无需重装依赖
COPY public ./public
COPY packages ./packages

# ============================================================
# 2) 构建：Web 与 Admin 各自独立，避免为一个镜像多构建一个前端
# ============================================================
FROM deps AS build-web
RUN pnpm --filter inkwash-web build

FROM deps AS build-admin
# 网关把 /admin/ 前缀剥掉后转发到本容器，资源必须按 /admin/ 生成；
# 与 inkwash-site/nginx/gateway.conf 的 admin location 成对修改
RUN pnpm --filter inkwash-admin exec vite build --base=/admin/

# ============================================================
# 3) 运行：非 root 的 Nginx，配置与静态文件都固化在镜像内
# ============================================================
FROM nginxinc/nginx-unprivileged:1.27-alpine AS web

COPY nginx/site.conf /etc/nginx/conf.d/default.conf
COPY --from=build-web /app/packages/web/dist /usr/share/nginx/html

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=10s --retries=3 \
    CMD wget -q -T 3 -O /dev/null http://127.0.0.1:8080/healthz || exit 1

FROM nginxinc/nginx-unprivileged:1.27-alpine AS admin

COPY nginx/site.conf /etc/nginx/conf.d/default.conf
COPY --from=build-admin /app/packages/admin/dist /usr/share/nginx/html

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=10s --retries=3 \
    CMD wget -q -T 3 -O /dev/null http://127.0.0.1:8080/healthz || exit 1
