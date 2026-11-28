# Inkwash 容器化部署

本仓库用根目录的 `compose.yaml` 作为唯一编排入口；环境变量样例放在 `inkwash-api/`，网关与静态站点配置跟随 `inkwash-site`。

## 1. 文件布局

| 文件 | 作用 |
| --- | --- |
| `compose.yaml` | 编排 `api` / `web` / `admin` / `gateway` 四个服务 |
| `inkwash-api/.env.sample` | 环境变量样例；复制为 `inkwash-api/.env` 后填写真实值 |
| `inkwash-api/Dockerfile` | JDK 25 多阶段构建，Spring Boot 分层、非 root、readiness 探针 |
| `inkwash-api/.dockerignore` | 白名单，只允许 `pom.xml` 与 `src/` 进入构建上下文 |
| `inkwash-site/Dockerfile` | pnpm workspace 多目标构建：`web` / `admin` 两个静态站点 |
| `inkwash-site/nginx/gateway.conf` | 统一入口、路由、压缩、上传大小与安全响应头 |
| `inkwash-site/nginx/site.conf` | 静态站点服务器配置（两个前端镜像共用） |
| `inkwash-site/.dockerignore` | 排除 `node_modules`、`dist`、测试与本地配置 |

## 2. 拓扑

```
浏览器
  │ :80
  ▼
gateway (nginx-unprivileged)
  ├── /            → web:8080      (用户端 SPA)
  ├── /admin/      → admin:8080    (管理端 SPA，剥离 /admin/ 前缀)
  ├── /api/        → api:9080      (后端，保留 /api 前缀)
  ├── /uploads/    → api:9080
  └── /oauth2/、/login/oauth2/、/.well-known/ → api:9080

network edge    : gateway + web + admin
network backend : gateway + api        # api 不发布宿主机端口
```

## 3. 前置条件

- Docker Engine 24+，Docker Compose v2.24+（`env_file.required` 需要该版本）。
- 准备环境变量文件：

  ```bash
  cp inkwash-api/.env.sample inkwash-api/.env
  ```

  然后至少填写：
  - `MYSQL_URL` / `MYSQL_USERNAME` / `MYSQL_PASSWORD`
  - `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD`
  - `AUTH_JWT_SECRET`（至少 48 字节，可用 `openssl rand -base64 48` 生成）
  - `LICENSE_PUBLIC_KEY`
  - 需要 GitHub 登录时填写 `OAUTH2_GITHUB_CLIENT_ID` / `OAUTH2_GITHUB_CLIENT_SECRET`
  - 需要真实邮件时，先取消注释 `application-prod.yaml` 中的 `spring.mail.*` 与 `mail.enabled` / `mail.from` 配置块，再填写 `SMTP_PASSWORD`；否则邮件只记录日志，不会真实发送

- MySQL 与 Redis 默认按 `.env` 指向外部实例；本编排不内置数据库。
- 注意：容器内的 `localhost` 是容器自身。请把 `MYSQL_URL`、`REDIS_HOST` 改成容器可达的地址，例如宿主机 `host.docker.internal` 或独立数据库/缓存实例域名。
- `inkwash-api/.env` 含真实密钥，已被 Git 忽略，绝不能提交。

## 4. 构建与启动

```bash
# 校验 compose 与路径（不启动容器）
docker compose config

# 构建并启动
docker compose up -d --build

# 查看状态与日志
docker compose ps
docker compose logs -f api
```

启动后：

- 用户端：<http://localhost/>
- 管理端：<http://localhost/admin/>
- API：<http://localhost/api/...>

停止：`docker compose down`（不要加 `-v`，否则会删除上传文件与日志卷）。

## 5. 运行时约定

- **API 不暴露宿主机端口**：只能经网关访问。临时调试可执行
  `docker compose exec api curl -fsS http://127.0.0.1:9080/actuator/health/readiness`，
  或临时在 compose 里添加 `ports: ["127.0.0.1:9080:9080"]`。
- **只读根文件系统**：所有服务启用 `read_only: true` + `tmpfs: /tmp`；
  API 的 `/app/uploads`、`/app/logs` 使用命名卷 `uploads`、`logs`。
- **优雅停机**：`server.shutdown=graceful` 最长排空 30s，compose
  `stop_grace_period: 40s` 留足余量。
- **健康检查**：API 使用 `/actuator/health/readiness`，`gateway` 等其 healthy 后放行流量；
  前端与网关使用 `/healthz`。
- **日志轮转**：json-file 每容器 10MB × 3，应用日志另见 `logs` 卷。
- **路由成对约束**：`inkwash-site/Dockerfile` 中 admin 的 `--base=/admin/`
  必须与 `inkwash-site/nginx/gateway.conf` 的 `/admin/` 前缀剥离保持一致。

## 6. 独立构建镜像

```bash
# 后端
docker build -t inkwash/api:local inkwash-api

# 前端（两个 target 共用 deps 层，缓存可复用）
docker build -t inkwash/web:local   --target web   inkwash-site
docker build -t inkwash/admin:local --target admin inkwash-site
```

生产环境建议：

- 用 CI 构建并以不可变 tag / digest 发布，禁止服务器上现编译；
- 多架构：`docker buildx build --platform linux/amd64,linux/arm64 ...`；
- 对最终镜像做漏洞扫描并生成 SBOM，升级基础镜像后重新构建。

## 7. 常见问题

| 现象 | 排查 |
| --- | --- |
| `gateway` 一直不启动 | 看 `docker compose ps` 中 `api` 是否 healthy；`logs api` 查数据库/Redis/JWT 配置 |
| 访问 `/api/...` 404 | 确认反向代理没有剥离 `/api`（后端路由自带该前缀） |
| `/admin/` 静态资源 404 | 检查 admin 镜像是否以 `--base=/admin/` 构建，且网关 rewrite 生效 |
| 上传 413 | 检查 `client_max_body_size` 与 `spring.servlet.multipart.*` 是否同时放宽 |
| 健康检查失败但应用已启动 | readiness 依赖数据库/Redis，先修外部依赖；启动慢可调大 `start_period` |
| 找不到 `.env` 样例 | 从 `inkwash-api/.env.sample` 复制，不要复制到仓库根目录 |
