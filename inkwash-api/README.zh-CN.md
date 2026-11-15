# Inkwash API

<p align="center">
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/spring%20boot-4.1.2-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot 4.1.2"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Java-25-orange?style=flat-square&logo=openjdk&logoColor=white" alt="Java 25"/></a>
  <a href="#"><img src="https://img.shields.io/badge/MyBatis-%E2%9C%93-blue?style=flat-square" alt="MyBatis"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/H2%20%7C%20MySQL%208%20%7C%20PostgreSQL-%E2%9C%93-blueviolet?style=flat-square" alt="Databases"/></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-informational?style=flat-square" alt="License GPL-3.0"/></a>
</p>

中文 · [English](README.md)

`inkwash-api` 是 **Inkwash 水墨内容管理系统** 的后端：一个可拆合的单体多模块 Spring Boot 4 服务，提供用户权限、内容管理、审计监控、离线商业授权等全部 REST API。前端双 SPA（管理端 + 用户端）见 [`inkwash-site`](../inkwash-site/README.zh-CN.md)。

## 技术栈

| 分类 | 组件 | 版本/说明 |
| --- | --- | --- |
| 框架 | Spring Boot | 4.1.2 |
| 语言 | Java | 25 |
| ORM | MyBatis | 注解 SQL，双 schema 全手写 |
| JSON | Jackson 3（`tools.jackson`） | 与 Spring Boot 4 默认一致 |
| 安全 | Spring Security + JJWT | HS384、方法级权限 |
| 数据库 | MySQL 8 / PostgreSQL | 生产；H2 内存库（开发、测试） |
| 缓存 | Redis | 生产（会话/权限缓存/令牌黑名单）；开发用 Caffeine |
| 测试 | JUnit 5 + Mockito + Spring Boot Test | 900+ 用例 |
| 构建 | Maven Wrapper（mvnw）+ Spring REST Docs | 文档用例一体化 |

## 功能特性

- **角色权限**：用户 / 用户组（树形）/ 角色 / 权限 / 菜单五级模型；权限串 `module:resource:action` 同时用于方法注解与菜单按钮。
- **多种登录方式**：密码 + 图形验证码 + 连续失败锁定；短信验证码、本机扫码、GitHub OAuth2（`oauth` profile 可选启用，[见下文](#环境配置)）。
- **令牌安全**：基于 JWT 的双令牌体系走 HttpOnly Cookie，refresh 令牌按 `jti + family` 自动轮换并带重放检测；access 令牌可按黑名单立即吊销。
- **离线商业授权**：RSA 签名的 `license.dat` 在启动时验证签名、机器码与用户数上限；`inkwash-cmd` 在离线环境签发，公钥随配置部署。
- **内容平台**：文章与分类、标签、楼中楼评论、点赞收藏分享、敏感词过滤，审核-发布全流转，公共区交互数据统计。
- **监控审计**：登录流水、操作日志（自动记录模块、URL、参数、耗时）、JVM/系统指标暴露。
- **国际化**：中英双语文案与后端错误键映射（RFC 7807 问题详情 + i18n）。
- **开箱即用**：`dev` 模式零外部依赖（H2 内存库 + Caffeine 本地缓存），克隆即可跑起来；生产平滑升级到 MySQL 8 / Redis。

## 模块结构

单 Maven 工程，按业务域分包，模块间依赖方向受架构守卫测试约束。
下面的五个"模块"是 `top.ruilink.inkwash` 下的 Java 包，通过接口解耦：
如果你想开发CMS之外的功能，保留 `base` + `security` + `system` + `monitor`，把 `cms` 删掉即可。

| 模块 | 职责 |
| --- | --- |
| `base` | 通用实体、枚举、异常、工具类、全局异常处理、缓存封装、文件上传、架构守卫测试 |
| `security` | JWT 认证、多策略登录（多种方式 + 令牌轮换）、权限适配、XSS 防护、SMTP 邮件、License 校验 |
| `system` | 用户、账号、用户组、角色、权限、菜单、通知，以及基于方法级 `@PreAuthorize` 的身份管理 |
| `monitor` | 登录审计、操作审计、系统指标、健康检查、License 状态 |
| `cms` | 文章、分类、标签、评论、互动、敏感词过滤、基于角色的工作流（作者 / 编辑 / 管理员） |

## 运行要求

- JDK 25+
- Maven 3.9+（或使用内置的 `./mvnw` / `.\mvnw.cmd` 包装脚本）

开发模式只需 H2 内存库 + Caffeine 缓存，无 MySQL、无 Redis 依赖。

## 环境配置

README 只列高频项，全量清单见 `application*.yaml` 注释。

| 环境变量 | 说明 | 取值示例 |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | 激活 profile：`dev`（默认，开发零依赖）/ `prod` / `oauth`、逗号组合可叠加 | `prod,oauth` |
| `AUTH_JWT_SECRET` | JWT 签名密钥，**生产必须设置**（长度 ≥ 48 字节，HS384） | 随机强密钥 |
| `MYSQL_URL` / `MYSQL_USERNAME` / `MYSQL_PASSWORD` | 生产数据库连接 | `jdbc:mysql://host:3306/inkwash…` |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | 生产 Redis 连接 | `redis.internal` |
| `AUTH_COOKIE_SECURE` | 生产默认 `true`（Cookie Secure 硬性开启） | `false`（仅内网调试） |
| `CORS_ALLOWED_ORIGINS` | CORS + CSRF Origin 白名单（逗号分隔） | `https://a.com,https://b.com` |
| `QR_LOGIN_WEB_URL` | 扫码登录回调页 | `https://host.example/qr-login` |
| `LICENSE_PUBLIC_KEY` | License RSA 公钥（BASE64，替代内置默认） | 见 `inkwash-cmd` 签发说明 |
| `OAUTH2_GITHUB_CLIENT_ID` / `OAUTH2_GITHUB_CLIENT_SECRET` | 仅 `oauth` profile 启用 GitHub 登录（可选，不设不启用、不藏入口） | GitHub OAuth App |
| SMTP（`spring.mail.*`） | 生产邮件发送，凭据走环境变量，如 `${SMTP_PASSWORD}` | 见 `application-prod.yaml` 注释 |

切换 PostgreSQL：按 [`application-prod.yaml`](src/main/resources/application-prod.yaml) 注释切换 `datasource` 段即可（驱动已内置）。

## 运行 —— 开发模式（H2 内存数据库）

```bash
cd inkwash-api
./mvnw spring-boot:run        # Windows: .\mvnw.cmd spring-boot:run
```

- 默认配置为 `dev`：使用基于内存的 H2 数据库，启动时从 `database/` 应用表结构与种子数据。
- API 地址：`http://localhost:9080`
- H2 控制台：`http://localhost:9080/h2-console`
- Actuator：`http://localhost:9080/actuator/health`、`http://localhost:9080/actuator/info`

## 运行 —— 生产模式（MySQL）

```bash
cd inkwash-api
./mvnw clean package -DskipTests
java -jar target/inkwash-0.5.1.jar --spring.profiles.active=prod
```

## 数据库初始化

| 脚本 | 用途 |
| --- | --- |
| [`database/h2-schema.sql`](database/h2-schema.sql) | 开发/测试 H2 内存库结构 |
| [`database/mysql-schema.sql`](database/mysql-schema.sql) | 生产 MySQL 8 结构（对接表 + 索引） |
| [`database/init-data.sql`](database/init-data.sql) | 初始角色、权限、菜单与内置账号 |

数据库**不使用外键**（由应用层维护一致性）；

`dev` 配置启动时会执行 `base/DatabaseInitializer.java`，依次应用
`database/h2-schema.sql` 与 `database/init-data.sql`。生产配置设置了 `spring.sql.init.mode: never`，
需要你自己导入：

```bash
mysql -u root -p inkwash < database/mysql-schema.sql
mysql -u root -p inkwash < database/init-data.sql
# 可选的演示数据
mysql -u root -p inkwash < database/demo-data.sql
```

24 张表分属四个 schema 分组：`sys_*`（RBAC、通知、偏好）、`mon_*`（登录信息、操作日志）、
`media_file`，以及 `cms_*`（文章、分类标签、评论、互动、敏感词）。

`init-data.sql` 初始化的数据：

- 角色：`ROLE_SYSTEM`、`ROLE_ADMIN`、`ROLE_EDITOR`、`ROLE_USER`（共 92 条权限）
- 用户组：`Systems`、`Admins`、`Editors`、`Users`
- 账号：`admin` 与 `system`，密码均为 `Super99*`

> **安全提示：** 这些是公开的、仅用于开发的默认值 —— 任何生产环境使用前，**请在首次登录时修改密码**。

## 测试与发布

```bash
# 全量测试（含数据库 schema 一致性校验、架构守卫、权限种子校验）
./mvnw test

# 打可执行 JAR
./mvnw clean package
```

测试源文件（JUnit 5 + Mockito，基于 H2 MySQL 模式的 `@MybatisTest` 切片，
另有 `*Spec` 集成测试和用于邮件链路的 GreenMail）。不依赖 Testcontainers 或 Docker。

## 文档

- [系统设计文档](../reference/system-design.md) —— 规范性设计基线（模块划分、依赖规则、运行视图、架构决策）
- [中文贡献指南](../CONTRIBUTING.zh-CN.md) —— 分支、提交、代码风格、设计约束（文档版属规范性文档）
- 前端工程：[`inkwash-site/README.zh-CN.md`](../inkwash-site/README.zh-CN.md)
- 离线签发工具：[`inkwash-cmd/README.zh-CN.md`](../inkwash-cmd/README.zh-CN.md)
- 项目总览：[`../README.zh-CN.md`](../README.zh-CN.md)

## License

本项目基于 [GPL-3.0](../LICENSE) 发布。商业使用可以通过联系作者获得不同等级的授权（见根 README 的商业授权说明）。