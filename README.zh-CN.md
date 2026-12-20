<div align="center">

# 水墨 · Inkwash

**开箱即用的模块化单体 + 可插拔的CMS模块，内置完备的权限管理和离线授权机制**

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-informational?style=flat-square)](LICENSE)
[![Spring Boot 4.1](https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F?style=flat-square&logo=springboot&logoColor=white)]()
[![Java 25](https://img.shields.io/badge/Java-25-orange?style=flat-square&logo=openjdk&logoColor=white)]()
[![Vue 3](https://img.shields.io/badge/Vue-3.x-4FC08D?style=flat-square&logo=vuedotjs&logoColor=white)]()
[![pnpm 9](https://img.shields.io/badge/pnpm-9-F69220?style=flat-square&logo=pnpm&logoColor=white)]()
[![Node ≥22.12](https://img.shields.io/badge/Node-%E2%89%A522.12-339933?style=flat-square&logo=nodedotjs&logoColor=white)]()
[![Commercial support](https://img.shields.io/badge/commercial-support_available-dorange?style=flat-square)](COMMERCIAL-LICENSE.md)
[![PRs welcome](https://img.shields.io/badge/PRs-welcome-brightgreen?style=flat-square)](CONTRIBUTING.zh-CN.md)

</div>

中文 · [English](README.md)

> **Inkwash** 是一套面向**本地部署到私有服务器**的开源内容管理系统：
> 后端用 Spring Boot 4 单体多模块提供全部 REST API，前端是「用户端 + 管理端」两个 Vue 3 SPA，
> 另附一个**离线商业授权 CLI** 完成软件交付闭环。
>
> - 🖋 想搭自己的博客 / 作品集 / 团队站点：打开前端就是内容门户，后台有内容审核与互动管理；
> - 🏢 想做二次开发或商业交付：RBAC 权限精细到按钮，代码按业务域清晰分包（`base / security / system / monitor / cms`）；
> - 💼 想给商业版本发授权：`inkwash-cmd` 离线生成 RSA 签名授权文件，绑定机器码与用户数，全程不依赖任何在线服务。

## 它能做什么

**内容与互动**

- 🖋 Markdown 文章创作与编辑器预览、分类 / 标签体系、审核与发布流程；
- 💬 楼层式评论（楼中楼）、点赞 / 收藏 / 分享互动、敏感词过滤；
- 🌏 国际化支持：前端文案与后端错误提示共享一套 i18n 体系（zh-CN / en 可切换）。

**权限与安全**

- 🧭 精细权限模型：用户组（树形继承）/ 角色 / 权限 / 菜单，权限串 `module:resource:action` 同时驱动后端方法注解与前端按钮可见性；
- 🔐 多种登录方式：密码 + 图形验证码 + 连续失败锁定、短信验证码、扫码登录、GitHub OAuth2（可选 profile，不配置不启用）；
- 🛡 现代令牌体系：JWT 存于 HttpOnly Cookie，刷新令牌自动轮换并带重放检测，访问令牌可立即吊销；
- 📊 审计开箱即用：登录流水、按模块 / URL / 耗时自动记录的操作日志、JVM 与系统指标、Actuator 健康检查。

**交付与运维**

- 💼 离线商业授权：RSA 签名的 `license.dat` 校验签名、机器码绑定、**到期日期**与用户数上限；
- 🗄 双数据库一键切换：开发 / 测试用 H2 内存数据库零依赖，生产接 MySQL 8，两套 schema 由一致性测试守护；
- 🧩 单体多模块架构：一条 JAR 命令起完整服务；`base / security / system / monitor / cms` 职责清晰，依赖方向由架构守卫测试锁定，既简单又能按域演进；
- 🧪 工程化底座：900+ 后端测试、前后端单元测试、pnpm monorepo 共享包。

## 架构总览

![总体架构](reference/diagrams/architecture.png)

## 三步跑起来

**环境**：JDK 25、Node.js ≥ 22.12 + pnpm 9（`corepack enable` 即可启用）、无需 MySQL / Redis。

```bash
# 1. 拉取代码
git clone https://github.com/rui-link/inkwash.git
cd inkwash

# 2. 启动后端（开发模式自动使用 H2 内存库 + Caffeine，零外部依赖）
cd inkwash-api
./mvnw spring-boot:run

# 启动后：API 在 http://localhost:9080 · Swagger UI 在 /swagger-ui.html · OpenAPI JSON 在 /v3/api-docs · H2 控制台在 /h2-console · Actuator 健康检查在 /actuator/health

# 3. 启动前端（自动把 /api、/uploads 代理到 9080 端口）
cd ../inkwash-site
pnpm install
pnpm dev:web                    # 用户端 → http://localhost:9089
# 另开一个终端
pnpm dev:admin                  # 管理端 → http://localhost:9090
```

> **内置账号**：开发库自带 `system`、`admin` 两个用户（见 [`database/init-data.sql`](inkwash-api/database/init-data.sql)），默认口令为开箱即用而保留 —— **上线前请务必修改密码**。
>
> | 账号 | 密码 |
> |---|---|
> | `admin` | `Super99*` |
> | `system` | `Super99*` |

应用配置（MySQL + Redis、环境变量、License 公钥注入）见 [`inkwash-api`](inkwash-api/README.zh-CN.md#环境配置)。容器部署步骤如下。

## Docker 部署（生产）

`compose.yaml` 只做运行时编排，不含任何 `build` 段，要求四个镜像已提前构建。先在宿主机/CI 生成构建产物，再打包成以非 root 用户 `player`（UID/GID 10001）运行的最小镜像。

### 1. 前置条件

- JDK 25、Node.js ≥ 22.12 + pnpm 9、Docker Engine 24+、Docker Compose v2.24+（需要 `env_file.required`）。
- MySQL 8 与 Redis 必须**从容器内能访问**。容器里的 `localhost` 是容器自身，请在 `.env` 中改用 `host.docker.internal` 或真实服务域名。
- 准备环境变量文件：

  ```bash
  cp inkwash-api/.env.sample inkwash-api/.env
  ```

  至少填写 `MYSQL_URL` / `MYSQL_USERNAME` / `MYSQL_PASSWORD`、`REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD`、`AUTH_JWT_SECRET`（`openssl rand -base64 48`，≥ 48 字节）与 `LICENSE_PUBLIC_KEY`。`MYSQL_URL` **必填且无默认值**，必须启用 TLS（如 `useSSL=true&sslMode=VERIFY_CA`）；`ProdStartupGuard` 会拒绝含 `useSSL=false` 的 URL。纯 HTTP 本地联调时还需设置 `AUTH_COOKIE_SECURE=false`。`inkwash-api/.env` 已被 Git 忽略，切勿提交。

### 2. 构建产物（Docker 之外）

```bash
# 后端 → inkwash-api/target/inkwash-0.5.3.jar
cd inkwash-api && ./mvnw -B -ntp -Pprod -DskipTests clean package && cd ..

# 前端 → inkwash-site/packages/{web,admin}/dist
cd inkwash-site
pnpm install --frozen-lockfile
pnpm --filter inkwash-web build
pnpm --filter inkwash-admin exec vite build --base=/admin/
cd ..
```

管理端的 `--base=/admin/` 必须与 `inkwash-site/nginx/gateway.conf` 中的 `/admin/` 前缀剥离成对维护。

### 3. 构建镜像

```bash
docker build -t inkwash-api:0.5.3     inkwash-api
docker build -t inkwash-web:0.5.3     --target web     inkwash-site
docker build -t inkwash-admin:0.5.3   --target admin   inkwash-site
docker build -t inkwash-gateway:0.5.3 --target gateway inkwash-site
```

API 镜像直接复制现成的 fat jar 为 `/app/application.jar` 并运行；前端镜像只复制构建好的 `dist`。镜像内不运行 Maven、Node 或编译器。

### 4. 启动与验证

```bash
docker compose config           # 校验 compose 与解析后的路径
docker compose up -d             # 直接用已构建镜像启动
docker compose ps               # 四个服务都应为 healthy
docker compose logs -f api
```

- 用户端：<http://localhost/>
- 管理端：<http://localhost/admin/>
- API：<http://localhost/api/...>

停止用 `docker compose down` —— **不要加 `-v`**，否则会删除上传文件与日志卷。

### 5. 运行时约定

- **全部非 root**：API 与三个 nginx 服务都以 `player`（10001）运行。Nginx 监听 8080，pid 与临时目录都放在 tmpfs `/tmp` 下。
- **API 不发布宿主机端口**：只有网关暴露 `:80`。临时检查可执行 `docker compose exec api curl -fsS http://127.0.0.1:9080/actuator/health/readiness`。
- **可写路径**：所有服务均 `read_only: true`；API 的上传与日志使用命名卷，挂载在 `/app/uploads`、`/app/logs`。上传使用本地命名卷，因此该 compose 编排**仅适用于单实例**；横向扩容需要共享卷或对象存储。
- **网关限流与可信 IP**：`gateway.conf` 对 `/api/auth/*` 按 `$remote_addr` 施加共享 `limit_req`（60 r/m，burst 20）；网关在 backend 网段固定 `172.28.0.10`，与 `application-prod.yaml` 的 `server.trusted-proxies` 对应。其他部署形态请用 `SERVER_TRUSTED_PROXIES` 覆盖为实际网关 IP/CIDR。
- **日志**：prod 异步滚动写入 `logs/inkwash.log`，单文件 10MB、保留 15 天、总量 150MB，同时输出到 stdout 供 `docker compose logs` 查看。
- **健康检查**：`gateway` 等 `api` readiness 通过后放行流量；prod readiness 包含 Redis（超时 3 秒，登录/刷新状态仅存于缓存、不回源数据库）；`stop_grace_period: 40s` 覆盖 30s 优雅停机。
- **OpenAPI / Swagger UI**：springdoc 3.2.1（Jackson 3）在 dev 下生成 `/v3/api-docs` 与 `/swagger-ui.html`，由仅 dev 生效的安全链放行；`application-prod.yaml` 关闭这两个端点，`gateway.conf` 也不转发。
- **密钥**：全部通过 `inkwash-api/.env` 在运行时注入，镜像内不含任何凭据。

### 6. 常见问题

| 现象 | 排查 |
| --- | --- |
| `gateway` 一直不启动 | 看 `docker compose ps` 中 `api` 是否 healthy；`docker compose logs api` 查数据库/Redis/JWT 配置 |
| 访问 `/api/...` 404 | 网关不能剥离 `/api`（后端路由自带该前缀） |
| `/admin/` 静态资源 404 | 管理端 `dist` 必须用 `--base=/admin/` 构建，且网关 rewrite 生效 |
| 上传 413 | 同时检查 `gateway.conf` 的 `client_max_body_size` 与 `spring.servlet.multipart.*` |
| `api` 因 `useSSL=false` 拒绝启动 | 配置启用 TLS 的 `MYSQL_URL`（不得含 `useSSL=false`） |
| `/api/auth/*` 快速返回 429 | 命中网关共享限流（`60r/m`，`burst=20`），可调整 `gateway.conf` 的 `limit_req` 或稍后重试 |
| 健康检查失败但应用已启动 | readiness 依赖数据库/Redis，先修外部依赖；启动慢可调大 `start_period` |

## 界面

**管理端** —— 导航由服务端驱动。多标签页、`keep-alive`、两套可切换布局，五套主题
（`ink-dark` 是真正的暗色模式，不是把亮色反相）。

<img src="reference/images/inkwash-01.png" width="800" alt="管理端仪表盘">

<div align="center">仪表盘 —— 首页按角色差异化：编辑看到待审核数，管理员看到用户总数</div>

<img src="reference/images/inkwash-03.png" width="800" alt="审核工作流">

<div align="center">审核 —— 通过 / 驳回并附审核意见</div>

**用户端** —— 阅读无需登录，响应式兼容到 360px。

<img src="reference/images/inkwash-05.png" width="800" alt="用户端桌面端">

<div align="center">用户端 —— 登录后评论、点赞、收藏、分享</div>

<img src="reference/images/inkwash-06.png" width="240" alt="用户端移动端">

<div align="center">移动端 360px</div>

> **短信需要接入提供方 Bean。** `POST /api/auth/sms/code` 会校验请求并生成 6 位验证码，随后通过
> [`SmsSenderProvider`](inkwash-api/src/main/java/top/ruilink/inkwash/base/support/sms/SmsSenderProvider.java) 下发；
> 未提供已配置的 Bean（`isConfigured() == true`）时接口直接返回 **503**，不再静默报成功。登录页保留该页签但置灰标注「暂不可用」。

## 技术栈

**后端** —— Java 25 · Spring Boot 4.1.2 · MyBatis 4.1.0 注解驱动 SQL · Jackson 3 ·
jjwt 0.13.0（HS384）· H2（开发）/ MySQL（生产）· Caffeine（开发） / Redis （生产）· 
hutool-captcha · AspectJ · JUnit 5 + Mockito

**前端** —— Vue 3.5 · Vite 8 · Element Plus 2.14 · Tailwind CSS 4 · Pinia 4 · Vue Router 5 ·
vue-i18n 11 · ECharts 6 · markdown-it 14 · md-editor-v3 6 · cropperjs · axios ·
Vitest 4 · Playwright · oxlint + oxfmt

**CLI** —— Java 25 · Picocli 4.7.7 · Jackson 3 · Jansi

> 默认加载dev profile，**跑测试不需要 Docker**。

## 配置

| 变量 | 是否必需 | 用途 |
|---|:---:|---|
| `AUTH_JWT_SECRET` | **生产必填** | HS384 签名密钥。≥ 48 字节且不是占位值，否则启动失败 |
| `MYSQL_URL` | **生产必填** | 启用 TLS 的 JDBC URL；无默认明文值，含 `useSSL=false` 时启动拒绝 |
| `MYSQL_PASSWORD` | **生产必填** | 生产数据源 |
| `REDIS_PASSWORD` | **生产必填** | 生产缓存（超时 3 秒；登录/刷新状态不回源数据库） |
| `SERVER_TRUSTED_PROXIES` | 可选 | 可信网关 IP/CIDR，用于解析客户端 IP；默认 compose 网关 `172.28.0.10` |
| `LICENSE_PUBLIC_KEY` | 可选 | 校验 `license.dat` 的 RSA 公钥 |
| `OAUTH2_GITHUB_CLIENT_ID` / `_SECRET` | 可选 | 启用 GitHub 登录页签 |
| `VITE_API_URL` | 可选 | 前端 API 基址 |

> **切勿提交凭据。** 根目录 `.gitignore` 已全局排除 `*.pem`；`license.dat` 与私钥同样一律不入 git（随仓库内置的开发授权除外，见 [`inkwash-api`](inkwash-api/README.zh-CN.md#环境配置)）。

需要更高用户数上限时，为你的主机申请授权：

```bash
cd inkwash-cmd && mvn clean package -DskipTests
java -jar target/inkwash-cmd-0.5.3.jar machine-code    # 本机 32 位十六进制指纹
```

把该指纹发到 **dyllons@163.com**，你会收到一份签名后的 `license.dat`。
把它放到 API 的外部配置路径下并重启即可运行。

## 仓库结构

```
inkwash/
├── inkwash-api/                Spring Boot 4 后端单体（全部 REST API）
├── inkwash-cmd/              离线商业授权 CLI（签发 / 校验 / 机器码）
├── inkwash-site/                Vue 3 前端 monorepo（admin + web + share）
├── docs/                      架构评审 / 代码评审报告与部署文档
├── reference/
│   ├── system-design.md           系统设计文档（规范性）
│   ├── diagrams/                  设计图导出
│   └── images/                    产品截图
└── LICENSE                         GPL-3.0
```

各子项目 README：[inkwash-api](inkwash-api/README.zh-CN.md) ·
[inkwash-cmd](inkwash-cmd/README.zh-CN.md) · [inkwash-site](inkwash-site/README.zh-CN.md)

## 可插拔机制

`cms`（文章、评论、分类、标签、互动、审核）与平台层（`base` / `security` / `system` / `monitor`）
之间只有**单向依赖**。把整个 `cms` 目录删掉，剩下的四个包照样 `./mvnw clean package` 通过。

| 你想要…… | 就用…… |
|---|---|
| **今天就上线**一个内容平台 | 整套直接跑 —— `cms` 已实现文章、工作流、评论和分类标签 |
| 在**成熟底座**上做自己的产品 | 只留四个平台包。它们完全不知道文章为何物，模块你自己写 |

`cms` 是一个**业务模块的参考实现**。读它、抄它、或者整个删掉都行。

四个测试会在你越界时变红 —— [`BaseLayerBoundaryTest`](inkwash-api/src/test/java/top/ruilink/inkwash/base/domain/BaseLayerBoundaryTest.java)
拦截 `base → security` 的 import，[`PackageLayoutTest`](inkwash-api/src/test/java/top/ruilink/inkwash/base/PackageLayoutTest.java)
保持包职责分离，[`ComponentWiringSpec`](inkwash-api/src/test/java/top/ruilink/inkwash/base/ComponentWiringSpec.java)
拦截「能编译、运行时炸」的包迁移，[`SchemaParityTest`](inkwash-api/src/test/java/top/ruilink/inkwash/base/SchemaParityTest.java)
防止 H2 与 MySQL 的 schema 漂移。

## 参与贡献

有想法欢迎提交 issue 讨论——大的架构改动请先讨论再提交代码，动手之前请先读[贡献指南](CONTRIBUTING.zh-CN.md)。

- 📖 [中文贡献指南](CONTRIBUTING.zh-CN.md) —— 协作流程、代码风格、架构约束、测试要求与 PR 检查清单；
- 🐞 发现安全问题请**不要**公开发 issue：遵循贡献指南中「安全漏洞」一节的负责任披露约定。

## 赞助项目

Inkwash 是独立开发者利用业余时间持续维护的开源项目。如果您觉得这个项目对您有帮助，欢迎通过以下方式支持我。您的支持将帮助我投入更多时间进行维护和新功能开发。

> **下方收款码仅用于接受捐赠。** 它**不是**购买授权、付费档或任何商业权益的途径。

| 支付宝 | 微信 |
|:---:|:---:|
| <img src="https://raw.githubusercontent.com/rui-link/inkwash/4c7c977b933f0020c6e7b6dfeea89e680b1bbe58/.github/sponsor/alipay.png" width="240" alt="支付宝收款码"> | <img src="https://raw.githubusercontent.com/rui-link/inkwash/4c7c977b933f0020c6e7b6dfeea89e680b1bbe58/.github/sponsor/wechat.png" width="240" alt="微信收款码"> |

或者点个 ⭐️ Star 支持一下，您的每一个 Star 也是我持续更新的动力！🚀

## 许可证

Inkwash 采用 **GNU General Public License v3.0** 协议 —— 完整文本见 [`LICENSE`](LICENSE)。

如果您希望免除 GPL-3.0 中的 copyleft 义务，Inkwash 则提供了
[COMMERCIAL LICENSE](COMMERCIAL-LICENSE.md) 协议，授权事宜请联系 `dyllons@163.com`。

直接以 GPL-3.0 使用 Inkwash —— **包括商业用途** —— 无需申请任何许可。

| 你想要…… | 就用…… | 你需要承担的义务 |
|---|---|---|
| 使用、修改、部署 Inkwash，**包括商业用途** | **GPL-3.0** | 你自己的修改须按 GPL-3.0 发布。无用户数上限、无功能限制、无需申请许可 |
| 免除「必须公开自己修改」的 copyleft 义务 | [商业授权](COMMERCIAL-LICENSE.md) | 无 copyleft 义务。授权范围以签署文件为准 |

> **无担保。** 无论走哪条路径，**都不包含任何软件担保** —— GPL-3.0 第 15–16 条
> （免责与责任限制）继续适用。商业授权同样不隐含担保，它是一份使用许可，
> 不是可用性或适用性的承诺。详见 [`COMMERCIAL-LICENSE.md`](COMMERCIAL-LICENSE.md) 的免责声明。

商业授权随附的 `license.dat` 是**一份权益记录，不是 DRM**。校验发生在你自己的进程里，
用的是随源码分发的公钥（校验签名、机器码绑定、**到期日期**与用户数上限）。任何人都能读懂那段校验代码，我们不声称能防破解。

## 致谢

[Spring Boot](https://spring.io/projects/spring-boot) · [Spring Security](https://spring.io/projects/spring-security) ·
[MyBatis](https://mybatis.org/mybatis-3/) · [Element Plus](https://element-plus.org/) ·
[Tailwind CSS](https://tailwindcss.com/) · [Pinia](https://pinia.vuejs.org/) ·
[Vue Router](https://router.vuejs.org/) · [ECharts](https://echarts.apache.org/) ·
[md-editor-v3](https://github.com/VueDevTools/md-editor-v3) ·
[Caffeine](https://github.com/ben-manes/caffeine) · [JUnit 5](https://junit.org/junit5/)
