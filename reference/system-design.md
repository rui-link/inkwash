# Inkwash 系统设计文档

| 项目 | 内容 |
| --- | --- |
| 文档编号 | INKWASH-SD-002 |
| 文档版本 | v1.0 |
| 对应代码版本 | 0.5.3 |
| 文档状态 | 正式规范稿（规范性文档） |
| 编写日期 | 2026-11-10 |
| 适用范围 | `inkwash-api`、`inkwash-cmd`、`inkwash-site` |
| 读者对象 | 架构师、后端/前端开发、测试、运维、实施与安全评审人员 |

## 1. 文档简介

### 1.1 编写目的

本文档按作为 Inkwash 水墨内容管理系统的**唯一规范性设计基线**：描述系统边界、业务能力、逻辑职责、开发单元、运行控制流、物理部署和数据持久化方案，并记录关键设计决策与其代价。

本文档不替代接口手册、部署操作手册。接口字段以代码与 Spring REST Docs 片段为准，部署步骤以环境配置与运维文档为准。

### 1.2 适用范围

- 覆盖后端单体多模块服务 `inkwash-api`（`base`、`security`、`system`、`monitor`、可插拔 `cms`）。
- 覆盖 License 生成工具 `inkwash-cmd`。
- 覆盖前端 pnpm monorepo `inkwash-site`（`admin`、`web`、`share`）。
- 不覆盖第三方中间件（MySQL、Redis、Nginx、SMTP、GitHub OAuth2）的内部实现。
- 当前版本不提供：多租户、计费、支付、全文检索。

### 1.3 术语与缩写

| 术语 | 说明 |
| --- | --- |
| RBAC | 基于角色的访问控制。用户经"用户 → 用户组 → 角色 → 权限"间接授权 |
| 权限串 | 形如 `module:resource:action` 的字符串，如 `cms:article:review`；方法注解、菜单、按钮共用 |
| account | 一种登录方式对应的一条账号记录（密码、短信、OAuth2、二维码） |
| identity | 手机号、邮箱、OIDC subject 等身份标识 |
| JWT | HS384 签名令牌；access 1 天、refresh 7 天（jti+fam 轮换） |
| License | 由 `inkwash-cmd` 私钥签发、由 API 公钥校验的商业授权文件 |
| tier | License 授权等级，影响可用功能范围 |
| ProblemDetail | RFC 7807 标准化错误响应结构 |
| 可插拔 CMS | `cms` 模块在编译期整体移除，其余模块仍可构建运行 |
| 架构守卫 | 用自动化测试约束包依赖、包角色、schema 一致性、方法级安全注解等架构规则 |

### 1.4 视图与图表阅读指南

每个视图回答不同的问题，避免把架构等同于"模块加接口"：

| 视图 | 核心关注点 | 本文对应章节 | 主要产出 |
| --- | --- | --- | --- |
| 业务与目标 | 系统边界、角色、质量属性、约束 | 3 | 上下文模型、ASR 表 |
| 逻辑视图 | 职责划分、包角色、依赖规则 | 2 | 模块矩阵、架构守卫 |
| 决策 | 原则、备选取舍、ADR | 4 | D1~D14、S1、质疑清单 |
| 用例视图 | 关键用例、时序、状态机 | 5 | 登录时序、文章状态机、权限链路 |
| 运行视图 | 控制流、审计、并发、缓存 | 6 | 请求链路、审计分工、锁表 |
| 开发视图 | 工程划分、构建、复用测试 | 7、8 | monorepo、架构守卫 |
| 接口契约 | 外部/内部契约 | 7 | 接口规范与检查表 |
| 物理视图 | 节点、网络、部署映射 | 9 | 拓扑、部署检查表 |
| 数据视图 | 持久化、schema、数据分布 | 10 | 24 张表、ER、分布策略 |
| 质量属性 | 安全、性能、可用性、可维护性 | 11、12 | 目标-场景-决策表 |

阅读顺序建议：3 → 5 建立业务边界，随后 2 → 6 → 7 → 8 → 9 → 10 理解从逻辑到物理的落地，最后读 4 与 12 理解取舍，读 13 了解风险与演进。

图形约定：实线 = 正常依赖/调用，虚线 = 事件/契约协作；颜色语义：蓝 = 请求/身份，橙 = 业务/过滤，绿 = 认证/成功，紫 = MVC/数据，黄 = License/菜单，红 = 权限/异常。

| 编号 | 图名 | 源文件 | 本文位置 |
| --- | --- | --- | --- |
| 图 0 | 总体架构（上下文优化版） | [`architecture.png`](./diagrams/architecture.png) | 2、3 |
| 图 1 | 系统上下文图 | [`01-system-context.png`](./diagrams/01-system-context.png) | 5.1 |
| 图 2 | 模块架构与依赖规则 | [`02-module-architecture.png`](./diagrams/02-module-architecture.png) | 2.3 |
| 图 3 | 请求处理链路 | [`03-request-pipeline.png`](./diagrams/03-request-pipeline.png) | 6.1 |
| 图 4 | 登录与刷新时序 | [`04-auth-sequence.png`](./diagrams/04-auth-sequence.png) | 5.3 |
| 图 5 | 权限模型 | [`05-permission-model.png`](./diagrams/05-permission-model.png) | 5.3 |
| 图 6 | 文章状态机 | [`06-article-state.png`](./diagrams/06-article-state.png) | 5.3 |
| 图 7 | 部署拓扑 | [`07-deployment.png`](./diagrams/07-deployment.png) | 9.1 |
| 图 8 | 核心数据 ER | [`08-data-er.png`](./diagrams/08-data-er.png) | 10.2 |

### 1.5 参考资料

| 编号 | 资料 | 用途 |
| --- | --- | --- |
| REF-01 | `inkwash-api/database/mysql-schema.sql` / `h2-schema.sql` | 表结构与索引 |
| REF-02 | `./diagrams/架构图说明.md` | 图源清单、颜色约定、导出命令 |

---

## 2. 逻辑架构视图：模块划分、包角色与依赖规则

### 2.1 包角色与目录细则

| 包 | 唯一允许的角色 | 约束 |
| --- | --- | --- |
| `<module>/handler` | MyBatis `TypeHandler` 及其子类 | 不得出现 Controller/Advice/Converter |
| `<module>/convert` | Spring `Converter`（String→枚举等） | 独立包，不与持久化包混用 |
| `base/advice` | `@RestControllerAdvice`（唯一全局异常出口，输出 ProblemDetail） | 其余模块不得另设 Advice |
| `<module>/api` | Controller、请求参数、视图对象（View/Param） | 只做参数校验、权限注解、视图转换 |
| `<module>/service` | 应用服务、事务边界、领域编排 | 不暴露给 Controller 之外的层 |
| `<module>/mapper` | MyBatis 注解 SQL | 不写业务判断；SQL 与索引需评审 |
| `<module>/domain` | 实体、状态机、业务判定 | 不依赖 Web 层 |
| `<module>/enums` | 业务枚举，取值与数据库一致 | — |
| `<module>/config` | 模块配置、过滤器、Security 装配 | 只放装配与基础设施 |
| `<module>/event` | 领域事件与监听器 | 监听器短小、幂等 |

配套强制规则：

- `application.yaml` 的 `mybatis.type-handlers-package` 只允许指向纯 TypeHandler 的 `.handler` 包。
- `base/convert/StringToBaseStatusConverter`、`system/convert/StringToUserStatusConverter`、`cms/convert/StringToArticleStatusConverter` 位置固定。
- 跨模块共享视图放 `base.api.view`（如 `AccountView`、`PreferenceView`）；跨模块错误码用 i18n 消息键，不得散落常量。

### 2.2 模块职责与子系统划分策略

系统采用"单体多模块 + 分层"。后端按业务域划分五个 Java 包（非独立 Maven 工程，故称分包模块），前端按应用划分为 `admin`、`web`，共享能力下沉 `share`。

![模块架构与依赖规则](./diagrams/02-module-architecture.png)

| 职责单元 | 核心职责 | 关键包 | 对外契约 |
| --- | --- | --- | --- |
| `base` | 通用实体、异常、ProblemDetail、工具、事件契约、窄口 provider、文件存储、缓存配置、dev 库初始化 | `base.domain/exception/util/consts/event/provider/support.*/web/api.view/config` | `BaseEntity`、`BusinessException`、`FileStorageService`、`CurrentUserProvider`、`TokenRevocationProvider`、`UserCountProvider`、`MailSenderProvider`、`LoginEvent/LogoutEvent/LoginContext` |
| `security` | 登录策略、JWT 签发与轮换、过滤器、方法级安全适配、License 校验 | `security.config/jwt/guard/oauth2/adapter/license/api/service` | `LoginStrategy`、`TokenService`、`LicenseValidator/Interceptor`、`XssUtil` |
| `system` | 用户、账号、身份、组、角色、权限、菜单、通知、偏好、元信息 | `system.api/service/mapper/domain/enums/convert/handler` | REST API、RBAC 查询、菜单树 |
| `monitor` | 指标、登录记录、操作日志、审计查询 | `monitor.api/aspect/service/domain/support` | REST API、`inkwash.audit.loss` 指标 |
| `cms` | 文章、分类、标签、评论、互动、敏感词、看板（可整体删除） | `cms.api/service/mapper/domain/event/convert` | 内容 REST API、文章状态机、通知事件 |
| `inkwash-cmd` | License 密钥生成、签发、校验、机器码 | `cmd.command/license/util` | CLI 子命令 |
| `admin` / `web` / `share` | 见 8.4 | — | 浏览器页面 / `@inkwash/share` 包 |

#### 2.2.1 base：公共基础层（包级职责）

| 包 | 职责 |
| --- | --- |
| `base.domain` | `BaseEntity`（`id`、`creator`、`updater`、`createTime`、`updateTime`，多数业务表沿用）、统一分页与统计对象（`PageResult`、`StatisticEntry`）、Web 层返回容器（`ResultView`） |
| `base.enums` | 认证类型 `AuthType`、通用状态与业务枚举（`BaseStatus`/`BaseEnum` 约定）、统计维度枚举（`StatisticRange`/`StatisticUnit`） |
| `base.exception` | `BusinessException`（携带 HttpStatus 与 i18n 消息键，消息键是全系统错误码唯一承载方式） |
| `base.advice` | `GlobalExceptionHandler`：全系统唯一 `@RestControllerAdvice`，把异常翻译为 RFC 7807 ProblemDetail 并按 `Accept-Language` 渲染消息键 |
| `base.util` | 无业务纯工具：`PageUtil`（分页钳制）、`SlugUtil`（URL 片段）、`EnumUtil`（枚举查找） |
| `base.consts` | 共享常量：`AuthConsts`（Cookie 名、路径、OAuth 契约）、`CacheConsts`（缓存名与 TTL）、`CharConsts` |
| `base.event` | 登录/登出事件契约：`LoginEvent`、`LogoutEvent`、`LoginContext` record（security 发布、monitor 订阅，双方不互相 import） |
| `base.provider` | 反向提供的窄口：`CurrentUserProvider`（严格 id 供应商 `getCurrentUserId()` 未安装即抛业务异常；`isEditor()` 未安装回退 false；`getCurrentNickname()` 未安装回退用户名）、`TokenRevocationProvider`（吊销用户全部令牌）、`UserCountProvider`（License tier 取用户总数）。实现由上层安装 |
| `base.support.crypto` | `CryptoUtil`（实例 Bean，依赖注入 `PasswordEncoder`，BCrypt 哈希与校验；不做静态可变字段；`PasswordEncoder` 由 `base.config.PasswordEncoderConfig` 独立提供，避免与 `security.config.SecurityConfig` 形成构造器环） |
| `base.support.sensitive` | `SensitiveMatcher`（敏感词匹配自动机，自 cms 下沉；由缓存词表按需重建，不直接序列化自动机） |
| `base.support.i18n` | `LocaleUtil`（`Accept-Language` 消息键渲染，由 base 配置静态安装消息源） |
| `base.support.mask` | `MaskUtil`、`DataMaskSerializer`（日志与个人字段脱敏、自视图豁免） |
| `base.support.file` | `FileController`、`FileStorageService` 抽象、`LocalStorageServiceImpl`（`./uploads`，统一归一化 `uploadBase` 防目录穿越与越界删目录）、`MimeTypeValidator`（扩展名 + 声明 MIME + 文件头魔数校验） |
| `base.support.mail` | `MailSenderProvider` 邮件端口 + `JavaMailSenderProvider` **唯一 SMTP 出口**（ lazily 解析 `JavaMailSender`）；`MailSendResult`（`SENT`/`DISABLED`/`NO_SENDER`/`FAILED`）保留真实投递结果，调用方不得把失败折叠成“未启用”；`mail.enabled` 是唯一开关，`EmailServiceImpl` 只委托该端口。任何其它类不得直接调用 Spring Mail |
| `base.support.sms` | `SmsSenderProvider` 短信出口；未注入已配置实现（`isConfigured() == true`）时 `/api/auth/sms/code` 返回 503，不静默报成功 |
| `base.web` | `ClientInfoConfig`、`ClientInfoUtil`（仅信任 `server.trusted-proxies` 内的网关，优先取网关覆盖写入的 `X-Real-IP`，解析 XFF 时从右向左跳过可信跳数）、`SortValidator`（请求上下文与排序参数校验） |
| `base.api.view` | 跨模块共享视图对象：`AccountView`、`PreferenceView` 等登录/偏好响应（自 system/security 下沉） |
| `base.config` | `CacheConfig`（Caffeine/Redis 双实现）、`JacksonConfig`、`MybatisConfig`、`PasswordEncoderConfig`（独立 BCrypt cost=12 `PasswordEncoder` Bean）、`StartupInfoListener`（就绪后输出端口/profile/健康检查地址）、`ProdStartupGuard`（prod 拒绝 `useSSL=false`）及通用 Bean |
| `base.config.DatabaseInitializer` | **唯一 schema/初始化入口**：`dev` profile 下执行 `h2-schema.sql` + `init-data.sql`（生产不自动建表）；配置中不再声明 `spring.sql.init.*` |

约束：`base` 不得 import 任何业务模块（`BaseLayerBoundaryTest` 全包扫描）；当前用户必须经 `base.provider.CurrentUserProvider` 获取，严格 id/editor/nickname 供应商由 security 安装，未安装时按匿名/回退处理；上层需要 base 未提供的能力时，以 provider/窄口反向提供（`base.provider`、`base.support.mail` 的先例）。

#### 2.2.2 system：系统管理域（包级职责）

| 包 | 职责 |
| --- | --- |
| `system.api` | 用户、组、角色、权限、菜单、通知、元信息、偏好 Controller；License 端点不在此处（D7 迁回 `security.license.api`）；请求参数与视图对象同包；`system.convert` 放 String→枚举 Converter |
| `system.handler` | 仅 MyBatis TypeHandler（§2.1，ISS-060） |
| `system.service` | 组织授权（组树、授权过滤 `status`）、用户生命周期、菜单树、偏好、通知等应用服务；身份来自 `base.provider.CurrentUserProvider`，密码重置后的令牌吊销经 `base.provider.TokenRevocationProvider`，发信经 `MailSenderProvider`；**不 import `security` 类型** |
| `system.mapper` | 手写注解 SQL；权限/菜单查询连接过滤角色、组、权限三者的启用状态（2026-11 修复） |
| `system.domain` | `SysUser`、`SysAccount`、`SysIdentity`、`SysGroup`（树形 `parent_id`/`level` 派生）、`SysRole`、`SysPermission`、`SysMenu`、`SysNotice`、`SysPreference` |
| `system.enums` | 用户状态（`UserStatus`）、通知类型（`NoticeType`）、权限类型等 |

依赖事实：`system` 源码中没有任何 `top.ruilink.inkwash.security` import；身份读取走 `base.provider.CurrentUserProvider`，密码重置后的吊销走 `base.provider.TokenRevocationProvider`。

#### 2.2.3 security：认证授权域（包级职责）

| 包 | 职责 |
| --- | --- |
| `security.config` | 仅真实 `@Configuration` Bean：`SecurityConfig`（API / dev OpenAPI / OAuth2 / Actuator / H2 / 兜底链）、`CorsConfig`、`OriginCheckCsrfConfig`、`WebMvcConfig`、`RateLimitConfig`、`RedisQrEventConfig` |
| `security.jwt` | `JwtAuthenticationFilter`、`JwtTokenProvider`（签发/解析/从请求提取令牌）、`AuthCookieService`（Cookie 读写）、`JwtProperties`、`CredentialProperties`、Jackson 3 序列化器 |
| `security.guard` | `XssFilter`（最高优先级清洗 query/form/JSON body）、`XssUtil`（仅保留 `sanitizeMarkdown`；**cms → security 的唯一允许 import**）、`OriginCheckCsrfFilter`（拒绝响应走 `ProblemDetailBuilder`）、`OriginCheckService`、`AuthRateLimitFilter`（与审计共用 `ClientInfoUtil` 可信 IP 解析）、`RateLimiterService`（进程内配额，网关另有共享 `limit_req`）、`CorsProperties`、`AuthCookieProperties`、`RateLimitProperties` |
| `security.oauth2` | `QrLoginProperties`、`OAuth2LoginSuccessHandler`、`OAuth2UserAdapter`（二维码与 OAuth2 登录适配） |
| `security.adapter` | `CurrentUserProviderInstaller`（安装 base 的严格 id/editor/nickname 供应商）、`SecurityTokenRevocationProvider`、`SysUserDetailsService`、`SysUserDetails`、`PermissionAuthority`、`SecurityUtil`、二维码事件适配器（`QrTicketService`、`QrEventSinkAdapter`、`RedisQrEventBroadcaster`）——允许方向 security → system |
| `security.api` | `AuthController`、`OAuth2Controller`、`ProfileController` 及 `param`/`view`；License 端点归 `security.license.api` |
| `security.service` | `AuthService`、`TokenService`、`EmailService`（仅委托 `MailSenderProvider`）、`CaptchaService`、`ProfileService` 等接口，`service.impl` 为实现，`service.login` 为四策略（`PasswordLoginStrategy`、`SmsLoginStrategy`、`QrCodeLoginStrategy`、`OAuth2LoginStrategy`）+ `LoginStrategyFactory` |
| `security.license` | `LicenseProperties`（排除路径唯一默认来源）、`LicenseValidator`、`LicenseInterceptor`、`TierService`（经 `UserCountProvider` 取用户数）、`HardwareFingerprinter`、端点 `security.license.api.LicenseController` |

旧的 `security.csrf`、`security.xss`、`security.util`、`JwtTokenConfig` 已无源码；对应实现迁入 `security.guard` / `security.adapter` / `JwtTokenProvider`。

对 system 的具体依赖（编译事实）：`system.domain`（`SysUser`、`SysAccount`、`SysIdentity`、`SysPermission`、`PasswordCredential`、`UserStatus`）、`system.service`（`AccountService`、`IdentityService`、`PermissionService`、`UserService`）、`system.api.view`（`UserView`、`PermissionView`，Profile 展示）。

#### 2.2.4 monitor：监控审计域（包级职责）

| 包 | 职责 |
| --- | --- |
| `monitor.api` | 指标、登录信息、操作日志、审计查询 Controller |
| `monitor.aspect` | `OperateTraceAspect` 拦截 `@OperateTrace`，身份经 `CurrentUserProvider` 提取；参数经 Jackson JSON 树递归脱敏（覆盖转义引号、嵌套对象/数组与非字符串敏感值）；审计记录不 await 主流程（失败语义见 §6.2） |
| `monitor.service` | `LoginEventListener`（同步 `@EventListener`，契约 `base.event`）写 `mon_login_info`，登出经 `LoginInfoService.recordLogout` 关闭会话（§6.2.1）；`JournalServiceImpl`（`@Async` 写 `mon_journal`，§6.2） |
| `monitor.domain` | `LoginInfo`、`Journal`（登录/登出事件本体已下沉 `base.event`，domain 只保行对象） |
| `monitor.support` | `AuditLossMetrics`：`inkwash.audit.loss` 计数器（`submit`/`write` 两阶段，ISS-042） |

#### 2.2.5 cms：内容管理域（包级职责，可整体删除）

| 包 | 职责 |
| --- | --- |
| `cms.api` | 文章、分类、标签、评论、互动、敏感词、看板 Controller + 参数/视图对象；`cms.convert` 放 `StringToArticleStatusConverter` |
| `cms.service` | 状态流转（含删除级联清理 ISS-012/ISS-050）、互动计数(唯一键防重)、敏感词校验、文章归属计算与作者/编辑可见性判定 |
| `cms.mapper` | 文章/评论/分类/标签/互动 SQL；统计查询（仪表盘） |
| `cms.domain` | `Article` 状态机、`Comment`（`parent_id` 自关联）、`Category`（树形 `level` 派生，ISS-032）、`Term`、`Interaction`、`SensitiveWord` |
| `cms.event` | `ArticleNoticeEvent` 与 `ArticleNoticeEventListener`（写 `system` 域 `SysNotice` 生成站内通知；审核通过/驳回定位单一接收人） |

依赖事实：`base`（`BaseEntity`/`PageResult`/`ResultView`/`StatisticEntry`、`@OperateTrace` 注解、`BusinessException`、`BaseEnum`/`BaseStatus`、`base.support.sensitive.SensitiveMatcher`、`base.web.SortValidator`、`base.provider.CurrentUserProvider` 取当前用户与 isAdmin/isEditor/hasAuthority）、`system`（`ArticleViewResolver` 读 `SysUser` + `UserMapper`；`ArticleNoticeEventListener` 写 `SysNotice` + `NoticeType`）、`security.guard.XssUtil`（富文本清洗，cms → security 的唯一 import）。

**子系统划分的三种策略**: 
| 策略 | 本项目做法 | 检查要点 |
| --- | --- | --- |
| 分层细化 | 业务域内部 `api/service/mapper/domain/enums` | 层间不得逆向依赖；Controller 不直接写 SQL |
| 分区引入 | 按业务域划分 `base/security/system/monitor/cms` | 分区只通过契约协作，不共享内部实现 |
| 机制提取 | JWT、缓存、文件、License、登录策略、事件提取为通用机制 | 机制可复用、可替换，不绑定具体业务 |

**为什么不继续拆细**：不把 `security` 拆成独立服务（登录需同步读取用户/权限数据，拆分引入分布式事务与网络故障）；不把 `monitor` 拆出（审计写入依赖请求上下文）；`base` 不做运行时插件（编译期复用已足够）。

### 2.3 依赖规则与架构守卫

当前编译依赖矩阵经 `ModuleDependencyGuardTest` / `MonitorLayerBoundaryTest` 守卫，**零循环**：

| 模块 | 允许依赖 | 依赖的具体内容与目的 |
| --- | --- | --- |
| `base` | （框架与通用库） | 不依赖任何业务模块；向上提供契约（`base.event`、`base.api.view`、`base.consts`）、provider（`base.provider.CurrentUserProvider`/`TokenRevocationProvider`/`UserCountProvider`）与邮件端口（`base.support.mail.MailSenderProvider`），并持全局 advice、缓存配置、`base.web`、文件与邮件基础设施；`base.config.DatabaseInitializer` 是唯一 dev 初始化入口 |
| `system` | base | 只消费 base 通用层：`BaseEntity`/`BaseStatus`/`BaseEnum`、统一异常与 advice、`@OperateTrace` 注解、分页与枚举工具；身份经 `base.provider.CurrentUserProvider`，密码重置吊销经 `base.provider.TokenRevocationProvider`；License 端点归 `security.license.api`（D7）；Tier 判定经 `UserCountProvider` 取数；不 import security |
| `security` | base、system | 依赖 base：发布 `LoginEvent`/`LogoutEvent`（契约在 `base.event`）、发信经 `MailSenderProvider`、在 `security.adapter` 安装 `CurrentUserProvider` 严格供应商与 `SecurityTokenRevocationProvider`、复用 `AuthConsts`/`CryptoUtil`；依赖 system：`SysUserDetailsService` 读 `SysUser`/`SysAccount`/`SysIdentity` + 四个 Service 做认证取数，`PermissionAuthority` 包装 `SysPermission`，Profile 视图读 `system.api.view.UserView/PermissionView` |
| `monitor` | base | 零业务依赖：`OperateTraceAspect` 身份经 `CurrentUserProvider` 取；事件契约订阅 `base.event`；`@OperateTrace` 注解与审计字段实体均在 base |
| `cms` | base、system、`security.guard.XssUtil` | 依赖 base：`BaseEntity`/`PageResult`/`ResultView`/`StatisticEntry`、`BusinessException`、`@OperateTrace`、`BaseEnum`/`BaseStatus`、`SensitiveMatcher`、`SortValidator`、`base.provider.CurrentUserProvider`（当前用户与角色判定）；依赖 system：`ArticleViewResolver` 解析作者（`SysUser`+`UserMapper`）、通知监听器写 `SysNotice`（`NoticeType`/`NoticeMapper`）；security 仅保留 `security.guard.XssUtil` 这一条 import |
| `cmd` | 独立 | 与 API 共享 License 数据格式（信封 `{content, signature}`）与验签规则，不依赖 API 运行时，不共享私钥 |

LOOSE 事件与身份协作（非编译依赖）：`security` 发布 `LoginEvent`/`LogoutEvent`（契约在 `base.event`），`monitor` 的 `LoginEventListener` 监听消费——事件契约使双方互不 import。

装配事实（方向仍单向）：`UserServiceImpl` 不依赖 security 类型；system 侧令牌吊销统一经 `base.provider.TokenRevocationProvider`（`system.service.impl.PasswordResetServiceImpl` 注入；实现为 `security.adapter.SecurityTokenRevocationProvider`）；`security.adapter` 以 system 域组件（`SysUserDetailsService` 等）注册安全主体——适配层方向为 security → system。

**架构守卫测试**：

| 测试 | 约束 |
| --- | --- |
| `BaseLayerBoundaryTest` | `base` 不得 import 任何业务模块（尤其 security）；当前用户唯一入口 `CurrentUserProvider`（S1 / ISS-048） |
| `ModuleDependencyGuardTest` | base/system/monitor/security 四条违禁 import 边（见上矩阵） |
| `MonitorLayerBoundaryTest` | monitor 同样不得反向依赖业务模块 |
| `CorsWildcardGuardTest` | CORS 配置不得出现通配符放行 |
| `PackageLayoutTest` | §2.1 包角色（仅 TypeHandler 的 handler 包等） |
| `SchemaParityTest` | H2 与 MySQL schema 表、列、索引完全一致；无重复索引列 |
| `MethodSecurityPolicyTest` | Controller 方法必须声明方法级安全注解 |
| `ComponentWiringSpec` | 关键 Bean 装配完整性 |

---

## 3. 业务与设计目标

### 3.1 业务背景、边界与角色

**业务背景**：内容站点需要一套可复用的后台基础能力（登录、组织、权限、菜单、审计），再叠加内容生产与消费流程。Inkwash 将这些能力沉淀为可交付的脚手架，并以 License 支持商业授权交付。

**核心价值链**：`身份可信 → 权限正确 → 内容可控 → 行为可审计 → 商业可授权`

**系统边界**：

- 系统负责业务数据、身份认证、权限判定、内容状态流转与审计记录。
- 不负责邮件投递、对象存储、CDN、统一身份提供方内部实现。
- 不提供多租户、计费、支付、全文检索（当前版本）。

| 角色 | 职责 | 主要场景 |
| --- | --- | --- |
| 访客 | 浏览公开内容 | 用户端文章列表/详情 |
| USER | 登录、互动、创作，管理自己的资产 | 用户端个人中心、创作 |
| EDITOR | 审核与发布内容 | 管理端审核工作台 |
| ADMIN | 内容治理与用户管理 | 管理端内容/系统管理 |
| SYSTEM | 平台配置与监控 | 权限、菜单、监控、授权 |
| 运维/实施 | 部署、授权、排障 | CLI、监控页、Actuator |
| 开发者 | 二次开发与扩展 | 新增模块、登录方式、页面 |

**业务流程价值链**：P1 登录认证 → P2 内容创作与审核 → P3 发布与消费 → P4 内容治理 → P5 授权激活 → P6 运行监控。

### 3.2 关键功能

| 类别 | 关键功能 | 为什么关键 | 架构影响 |
| --- | --- | --- | --- |
| 核心功能 | 多方式登录、JWT 签发与刷新、登出 | 所有业务入口依赖身份可信 | 策略模式、Cookie、过滤器链、缓存会话状态 |
| 核心功能 | 用户-组-角色-权限授权链路 | 决定每个接口能否访问 | RBAC 查询、权限缓存、方法级安全 |
| 核心功能 | 文章创作、审核、发布、撤回 | 内容业务主价值链 | 状态机、条件更新、事件通知 |
| 核心功能 | License 生成、校验与 tier 控制 | 商业交付与功能边界 | RSA 签名、机器码、拦截器、缓存 |
| 必做功能 | 开发环境零外部依赖启动 | 降低克隆/演示/测试成本 | H2、Caffeine、DatabaseInitializer |
| 必做功能 | H2 与 MySQL schema 等价 | 开发与测试结果可信 | SchemaParityTest、双份 schema |
| 必做功能 | 操作审计与登录记录 | 安全追溯 | AOP、事件监听、审计表 |
| 高风险功能 | refresh 轮换与重用检测 | 令牌泄露止损 | jti/fam、缓存 CAS、家族吊销 |
| 高风险功能 | 文章状态并发控制 | 防止审核/发布互相覆盖 | 条件 UPDATE、冲突错误 |
| 独特功能 | 编译期可插拔 CMS | 可裁剪为纯后台脚手架 | 模块单向依赖、删除后可编译 |
| 独特功能 | 离线 License + 机器码绑定 | 商业授权可交付 | 公私钥分离、指纹、tier |

### 3.3 关键质量属性（目标-场景-决策）

除代码已实现的事实外，性能指标为建议目标，需真实环境验证。

| 质量属性 | 典型场景 | 目标/度量 | 架构响应 |
| --- | --- | --- | --- |
| 安全性 | 未登录访问受保护接口 | 100% 返回 401/403，不泄露业务数据 | 默认拒绝、显式白名单、方法级鉴权 |
| 安全性 | 令牌被 XSS 窃取 | 前端脚本不可读取令牌 | HttpOnly Cookie、SameSite=Lax |
| 安全性 | 跨站写请求 | 非安全方法校验 Origin/Referer | OriginCheckCsrfFilter、CORS 白名单 |
| 性能 | 高频权限查询 | 常规接口毫秒级，权限查询走缓存 | USER/ROLE 权限缓存、菜单缓存 |
| 可用性 | 生产部署（单实例起步） | 登录刷新与吊销状态可靠、Redis 故障快速失败 | Redis 共享 refresh 状态与黑名单（3s 超时，不回源数据库） |
| 可维护性 | 修改模块边界 | 违反依赖规则时构建失败 | 五个架构守卫测试族 |
| 可移植性 | 开发与生产数据库不同 | 表、列、索引一致 | H2/MySQL 双 schema、SchemaParityTest |
| 可扩展性 | 新增登录方式 | 不改认证主流程 | LoginStrategy、LoginParam、工厂 |
| 可扩展性 | 删除 CMS 模块 | 其余模块仍可编译运行 | 编译期可插拔、依赖白名单 |
| 可观测性 | 排查一次写操作 | 定位模块、URL、参数、耗时，丢行可告警 | OperateTraceAspect、mon_journal、`inkwash.audit.loss` |
| 易用性 | 新环境启动 | 克隆到登录 ≤ 5 分钟（dev） | dev profile、H2、Caffeine、默认数据 |

### 3.4 关键架构需求场景（ASR）

| 编号 | 质量目标 | 具体场景 | 架构决策 | 代价/边界 |
| --- | --- | --- | --- | --- |
| ASR-01 | 安全 | 未登录访问 `/api/system/users` | 默认拒绝 + 方法级权限 + 统一 401/403 | 新增公开接口必须显式加白名单 |
| ASR-02 | 安全 | XSS 读取令牌 | access/refresh 放 HttpOnly Cookie | 需要 CSRF/Origin 校验与 Cookie 属性配置 |
| ASR-03 | 安全 | refresh 被窃取后重放 | jti 单次消费 + fam 家族吊销 + access 黑名单 | 多实例必须 Redis |
| ASR-04 | 一致性 | 两编辑同时审核同一文章 | 条件 UPDATE `WHERE status=expected`，0 行冲突 | 调用方处理冲突并刷新 |
| ASR-05 | 一致性 | 权限变更后旧权限生效 | 权限/角色权限缓存按变更清理 | 多实例需 Redis |
| ASR-06 | 性能 | 后台高频查询用户权限 | 权限/菜单缓存 | 失效机制需覆盖所有入口 |
| ASR-07 | 可移植 | 开发 H2、生产 MySQL | 双 schema + SchemaParityTest | 修改表结构必须双写 |
| ASR-08 | 可裁剪 | 客户只要纯后台 | cms 编译期移除 | 切换需重新打包 |
| ASR-09 | 商业 | License 绑定机器、到期与 tier | RSA 签名 + 机器码 + 到期日期校验 + 拦截器 + tier 缓存（TTL 受剩余有效期约束） | 无吊销名单；私钥须离线保管 |
| ASR-10 | 可运维 | 生产部署 | access 无状态；refresh/吊销状态放 Redis；网关共享限流；`compose.yaml` 为单实例 + 本地 `uploads` 卷 | 未落地对象存储/多实例编排；本地磁盘只适合单实例 |
| ASR-12 | 可扩展 | 新增登录方式 | LoginStrategy + LoginParam + 工厂 | 需新增 AuthType、策略、账号映射与测试 |

**明确不支持的场景**：运行时热插拔 CMS；跨库分布式事务；无 Redis 的多实例 refresh 轮换与吊销；多租户隔离、计费、支付、全文检索；License 吊销名单；compose 编排下的水平扩展（需先接入对象存储/共享卷与多实例编排）。

---

## 4. 架构原则与关键决策

### 4.1 架构设计原则

| 维度 | 原则 | 实现方法 |
| --- | --- | --- |
| 边界 | 边界优先、依赖单向 | `base` 不依赖业务模块；包按 api/service/mapper/domain 分层（§2.1） |
| 安全 | 默认拒绝、显式放行 | `/api/**` 默认 authenticated；白名单集中配置 |
| 安全 | 最小权限 | `@PreAuthorize` + `module:resource:action` |
| 安全 | 令牌不落地前端脚本 | HttpOnly Cookie、SameSite=Lax |
| 一致性 | 事实源唯一 | 数据库为事实源；缓存只加速（JWT 吊销/refresh 轮换除外） |
| 一致性 | schema 双库等价 | 双份 schema + SchemaParityTest |
| 简单性 | 单体优先、按需演进 | 单体多模块；不提前引入 MQ、注册中心 |
| 可扩展 | 扩展点显式化 | LoginStrategy、CurrentUserProvider、FileStorageService |
| 可裁剪 | CMS 编译期可插拔 | `cms` 独立模块，删除后其余模块可编译 |
| 商业 | License 能力内聚 | `security.license` 统一校验、tier 缓存 |
| 前端 | 共享契约、一次刷新 | `@inkwash/share`、axios 单例、single-flight refresh |
| 运维 | 配置外置、环境可切换 | profile、环境变量、外部化配置 |

### 4.2 备选方案与取舍

| 决策点 | 候选方案 | 选择结果 | 取舍理由 |
| --- | --- | --- | --- |
| 部署形态 | 单体多模块 / 微服务 / 单模块单体 | 单体多模块 | 团队小、事务一致、交付简单；边界用测试守卫，后续可按边界拆分 |
| 认证载体 | HttpOnly Cookie / 服务端 Session / localStorage Bearer | Cookie + JWT | 前端不可读令牌；无状态 access 便于扩展；需处理 CSRF 与刷新 |
| CMS 扩展 | 编译期可插拔 / 运行时插件 / 独立服务 | 编译期可插拔 | 简单、边界清晰；切换需重新打包 |
| 缓存 | Caffeine(dev)+Redis(prod) / 仅数据库 / 仅本地 | 双实现 | 开发零依赖、生产共享；多实例必须 Redis |
| 前端工程 | pnpm monorepo+share / 多仓库 / 单 SPA 双路由 | monorepo + share | 复用 HTTP/状态/工具；共享包变更影响两端 |
| 数据访问 | MyBatis 注解 SQL / JPA / JdbcTemplate | MyBatis 注解 SQL | SQL 与索引完全可控；维护成本上升 |
| 事件 | Spring 同步事件 / 消息队列 / 事务性发件箱 | 同步事件为主（审计写库异步化） | 强一致、实现简单；耗时的审计写库改 @Async + 丢行指标（§6.2） |
| 接口版本 | 无版本前缀 / `/api/v1` / 内容协商 | 暂无前缀 | 破坏性变更需新增路径或版本层 |

### 4.3 关键架构决策（ADR）

| 编号 | 决策 | 背景 | 影响 |
| --- | --- | --- | --- |
| D1 | 采用单体多模块，而非微服务 | 团队规模小、需要快速迭代与低成本交付，早期引入微服务会放大运维与分布式事务复杂度 | 一条 JAR 起全部服务；模块边界须靠架构守卫测试固化；后续按边界拆服务成为演进选项而非欠账 |
| D2 | 模块边界由自动化测试固化 | 仅靠文档约定在多人维护下必然腐化 | 违反依赖/包角色/schema/注解规则直接构建失败；规则本身成为文档（14.5 锚点对照表） |
| D3 | `cms` 编译期可插拔 | 平台需要可裁剪为纯后台脚手架再做商业化交付 | 删除 cms 包后其余四包仍可编译运行；代价是裁剪/恢复需重新打包，无运行时开关 |
| D4 | 无状态 access JWT + HttpOnly Cookie | 服务端不保存 access 会话以支持水平扩展，同时避免前端脚本可读令牌 | HttpOnly + SameSite=Lax 降低 XSS 窃取面；代价是需要处理 CSRF（Origin 校验）、刷新与吊销状态（缓存） |
| D5 | refresh 轮换 + 重用检测 | refresh 长有效期是最大泄露窗口，需要止损能力 | jti 单次消费 + `fam` 家族吊销；实现复杂（CAS、白名单），多实例必须 Redis 共享 |
| D6 | 用户经用户组继承角色 | 组织架构变化时逐用户授权不可维护 | 授权链六表关联、权限缓存精确失效；组/角色禁用状态已参与过滤（2026-11 修复） |
| D7 | 权限串 `module:resource:action` | 方法注解、菜单、按钮三处复用同一语义，避免三套权限模型 | 命名需要治理；权限数据与代码注解由 `MethodSecurityPolicyTest` 强制同步 |
| D8 | License 拦截器统一校验 + tier 缓存 | 逐接口重复校验易漏且难维护 | 内置公钥随制品发布，`LICENSE_PUBLIC_KEY` 可覆盖；机器码绑定、到期日期校验；签名/tier/info 缓存 TTL 均受 `min(cacheTtlMinutes, 剩余有效期)` 约束；仍无吊销名单 |
| D9 | 手写 MyBatis 注解 SQL | 需要精确控制 SQL、索引与 H2/MySQL 双方言 | 可读可控；重复 SQL 与双写维护成本上升，需配套 SQL/索引评审 |
| D10 | H2 与 MySQL schema 强制等价 | 开发零外部依赖 + 测试快速反馈，但不能偏离生产 schema | `SchemaParityTest` 校验表/列/索引一致；改表须双写，方言差异需提前规避 |
| D11 | Caffeine/Redis 可切换缓存 | dev 阶段不能强制装 Redis，prod 需要共享缓存 | 进程内单实例快 vs 共享强一致；生产必须 Redis（令牌状态只存缓存，不能回源；超时 3s，readiness 纳入 Redis，无熔断降级） |
| D12 | 本地文件存储抽象 | 初期部署门槛低，但二进制终究会走向对象存储 | `FileStorageService` 可替换；落盘前做魔数校验；多实例需共享卷或对象存储，compose 当前仅单实例 |
| D13 | 前端 monorepo + share 包 | admin/web 双端大量重复的 HTTP、刷新、状态能力 | 一次刷新两端受益；共享包变更影响两端，需双端构建验证 |
| D14 | 事务内同步事件为主 | 实现简单、监听器与主事务同成败（强一致） | 请求耗时增加、监听器异常影响主流程；**例外**：审计写库 @Async + 丢行指标（§6.2） |
| S1 | `base`↔`security` 依赖反转：`CurrentUserProvider` 窄口 + 启动装配（ISS-048） | `FileUploadServiceImpl`、`DataMaskSerializer` 曾直接 import `SecurityUtil`，出现 base → security 违禁边 | base 声明抽象、security 经 `CurrentUserProviderInstaller` 反向装入、未装配按匿名处理；`BaseLayerBoundaryTest` 全包扫描固化 |

### 4.4 对后续设计、开发与部署的硬约束

以下限制违反时应提交架构评审：

- `base` 不得 import `security` 或任何业务模块；需要当前用户时使用 `CurrentUserProvider`（S1）。
- 包角色遵守 §2.1；`handler` 包只放 TypeHandler。
- 所有 Controller 方法必须声明方法级安全注解；新增接口必须同时补权限数据与菜单 authority。
- `cms` 必须保持可整体删除；任何模块不得反向依赖 `cms`。
- H2 与 MySQL schema 同步修改，双库表、列、索引一致并通过 `SchemaParityTest`。
- 数据库不声明外键；删除/更新在应用层显式处理关联。
- 生产必须显式提供 JWT 密钥（缺失或占位值时启动快速失败）、启用 TLS 的 `MYSQL_URL`（无默认值，`useSSL=false` 拒绝启动）、数据库与 Redis；License 公钥随制品内置，可由 `LICENSE_PUBLIC_KEY` 覆盖；不得依赖开发默认值；上线前必须修改 `init-data.sql` 中公开的默认口令（`Super99*`）。
- 生产必须开启 Cookie Secure、HTTPS、受限 CORS；不得通配符放行；`server.trusted-proxies` 必须与实际网关地址一致，认证限流、审计与文章浏览去重共用该可信链。
- 多实例必须 Redis 共享 refresh 轮换、吊销与 access 黑名单，且网关/外部反代提供共享限流；本地 Caffeine 只适合单实例。
- 本地文件存储多实例需共享卷或对象存储；当前 `compose.yaml` 仅提供单实例 `uploads` 命名卷。
- 审计链路遵守 §6.2 约定（永不失败 + 异步写库 + 结构化递归脱敏 + 丢行指标）；同步事件监听器必须短小、幂等。
- `License.expirationDate` 必须强制校验，缓存 TTL 不得超过剩余有效期；吊销名单尚未实现。
- 接口无 `/v1` 前缀；破坏性变更必须新增路径或引入版本策略。

### 4.5 架构质疑清单（评审时逐项回答）

| 编号 | 质疑 | 本项目回答 | 证据/章节 |
| --- | --- | --- | --- |
| Q1 | 系统边界是否清晰，哪些明确不做？ | 不做多租户、计费、支付、全文检索 | 1.2、3.1 |
| Q2 | 质量目标可度量、覆盖失败场景？ | §3.3 目标-场景-决策；未验证项标注建议 | 3.3 |
| Q3 | 模块划分兼顾职责/通用性/技能/工作量？ | 三种策略（分层细化、分区引入、机制提取） | 2.2 |
| Q4 | 结构与行为分开、接口契约稳定？ | §2 结构 + §7 契约 | 2、7 |
| Q5 | 依赖方向可控、循环如何处置？ | 当前零循环且由守卫测试固化 | 2.3 |
| Q6 | 并发、事务、缓存一致性机制？ | 条件更新、唯一键、refresh CAS、缓存失效 | 6.3、6.4、10.4 |
| Q7 | 单点、故障、降级明确？ | Redis 故障影响 refresh/吊销（3s 快速失败，无熔断降级）；本地文件阻碍多实例；网关提供认证共享限流 | 9.3、12 |
| Q8 | 部署、配置、密钥可运维可审计？ | profile + 环境变量；生产必填项与 TLS 启动即校验（`ProdStartupGuard`） | 4.4、9.3、11.6 |
| Q9 | 架构支持可测试性？ | 守卫测试族、REST Docs、双 schema 等价 | 8.5 |
| Q10 | 哪些场景明确不支持，避免过度设计？ | 见 3.4 不支持场景 | 3.4 |

---

## 5. 用例视图

### 5.1 上下文模型

![图 1 系统上下文图](./diagrams/01-system-context.png)

Inkwash 是前后端分离的内容管理系统。边界内：两个 SPA、一个后端 API、License CLI、业务数据与文件；边界外：浏览器用户、运维、数据库、缓存、邮件、GitHub OAuth2 等。

| 外部角色/系统 | 关系 | 边界说明 |
| --- | --- | --- |
| 访客/USER/EDITOR/ADMIN/SYSTEM | 人 | 各自权限见 3.1 |
| 运维/实施 | 人 | 通过 CLI、监控页与 Actuator 操作 |
| MySQL | 外部数据系统 | 生产事实源；应用不自动建表 |
| Redis | 外部缓存/会话状态 | 权限缓存、refresh 轮换、令牌黑名单；多实例必需 |
| 本地文件系统 | 外部存储 | 经 `FileStorageService` 抽象 |
| SMTP | 外部服务 | 验证码/通知邮件；失败降级日志 |
| GitHub OAuth2 | 外部身份提供方 | 仅 `oauth` profile 启用 |
| inkwash-cmd | 内部工具 | 离线运行；私钥不进入 API 运行时 |

### 5.2 关键用例

| 编号 | 用例 | 触发方 | 前置条件 | 主流程 | 异常/架构关注点 |
| --- | --- | --- | --- | --- | --- |
| UC-01 | 密码登录 | 访客/用户 | 账号存在且未锁定 | 提交身份与密码 → 后台按错误次数决定是否先过图形验证码 → `PasswordLoginStrategy` 校验（BCrypt）与失败计数 → `TokenService` 签发 access/refresh（生成 `jti`+`fam`，refresh 状态写缓存）→ Set-Cookie 双令牌 → 发布 `LoginEvent` 记录认证轨迹 | 密码错误计数、5 次锁定 15 分钟、3 次触发验证码、验证码 15 分钟；Cookie 安全属性按 profile |
| UC-02 | 短信/二维码/OAuth2 登录 | 用户 | 验证码未过期 / 二维码已确认 / `oauth` profile 已配置 / 短信通道已配置 | 获取并校验短信码（5 分钟）或二维码票据（3 分钟）→ 按 `authType` 经 `LoginStrategyFactory` 选择策略 → 校验通过后映射/建立 `sys_account` 记录 → 签发与 Cookie 同 UC-01 | 短信与二维码过期刷新；GitHub 授权码回调（独立 SecurityFilterChain）与身份绑定 `sys_identity`；未配置 `SmsSenderProvider` 时短信码接口返回 503 |
| UC-03 | 刷新令牌 | 已登录用户 | refresh Cookie 有效且未被消费 | 校验签名与 `jti/fam` → CAS 消费旧 `jti`（`jwt:consumed`）→ 签发新对并更新 Cookie → 旧 refresh 会话闭环 | 旧 `jti` 重放 → 吊销整个家族（`jwt:revoked:{fam}`）；多实例必须 Redis，缓存故障期间刷新不可用 |
| UC-04 | 作者投稿 | USER | 已登录且具备创作权限 | 创建草稿（`DRAFT`）→ 提交（条件 UPDATE → `PENDING`）→ `ArticleNoticeEvent` → 监听器生成 `sys_notice` | 作者归属校验（`SecurityUtil`/服务层）、非法状态拒绝、条件 UPDATE 并发保护 |
| UC-05 | 编辑审核与发布 | EDITOR | 具备 `cms:article:review` 且非本文作者 | 审核通过/驳回（驳回必须附意见）→ 条件 UPDATE → `APPROVED/REJECTED`；具备 `cms:article:publish` 时发布 → `PUBLISHED` → 公开可见 + 通知作者 | 审核人不得审批自己署名的文章（服务层归属校验）；0 行命中即并发冲突 `error.article.status_conflict` |
| UC-06 | 撤回 | EDITOR/ADMIN | 文章已 `PUBLISHED` | 条件 UPDATE → `RETRACTED`，公开可见性关闭（发布接口不再命中该状态） | `RETRACTED` 当前为终态，不可再次发布 |
| UC-07 | 互动 | USER | 文章已 `PUBLISHED`；登录态 | 赞/藏/享/踩或对应取消（`agree/unagree` 等拆分动作）→ 唯一键防重 → 条件 UPDATE 原子计数 | `(article_id, actor_id)` / `(comment_id, actor_id)` 唯一；重复计数由唯一键兜底 |
| UC-08 | 权限管理 | ADMIN/SYSTEM | 具备系统管理权限 | 维护用户 → 组 → 角色 → 权限 → 菜单 → 写后按变更点精确 `@CacheEvict`（用户权限/角色权限/菜单树） | 用户经组继承角色；禁用状态参与授权与菜单 SQL 过滤 |
| UC-09 | License 激活 | 运维 | 获得 `license.dat` 与部署公钥 | `inkwash-cmd machine-code` → 离线签发（或由交付方签发）→ 放置 API 外部配置 → 校验签名、机器码与到期日期 → `GET /api/license/info` 查看 tier | 无吊销名单；缓存 TTL 受剩余有效期约束；机器码指纹软绑定 |
| UC-10 | 监控与审计 | SYSTEM/运维 | 已登录并具备监控权限 | 查看指标/登录记录/操作日志/审计 → 受 `@PreAuthorize` 约束 → 可配 `inkwash.audit.loss` 告警 | Actuator 暴露 health,info,metrics,prometheus；审计参数已脱敏策略待完善 |

### 5.3 登录时序、状态机与权限链路

![图 4 登录与刷新时序](./diagrams/04-auth-sequence.png)

登录由 SPA 发起，API 按 `authType` 选择策略，策略加载账号与权限、完成凭证校验后由 TokenService 签发令牌（生成 `jti` 与 `fam`，refresh 会话状态写缓存），经 Set-Cookie 返回 HttpOnly 令牌；登录成功发布 `LoginEvent`，monitor 写 `mon_login_info`（§6.2.1）。刷新按 `jti + fam` 轮换，旧 refresh 重用即吊销整个家族。

文章状态机：`DRAFT → PENDING → APPROVED/REJECTED → PUBLISHED → RETRACTED`；`REJECTED` 可 `resubmit` 回 `PENDING`；`RETRACTED` 当前为终态。所有状态更新带 `expected` 旧状态条件；受影响 0 行即冲突（`error.article.status_conflict`）。审核人不得审批自己署名的文章。

![图 6 文章状态机](./diagrams/06-article-state.png)

权限链路：`sys_user → sys_user_group → sys_group → sys_group_role → sys_role → sys_role_permission → sys_permission`，权限串拼接 `module:resource:action`；方法注解、菜单 authority 与前端按钮共用同一字符串。

![图 5 权限模型](./diagrams/05-permission-model.png)

---

## 6. 运行架构视图

![图 3 请求处理链路](./diagrams/03-request-pipeline.png)

### 6.1 控制流组织

| 控制流 | 形式 | 起点 | 主要经过 | 说明 |
| --- | --- | --- | --- | --- |
| HTTP 业务请求 | Tomcat 工作线程 | 浏览器 | Nginx/Vite → Filter → Security → Interceptor → Controller → Service → Mapper → DB | 主控制流 |
| 登录/登出事件 | 发布线程内同步 | security | `ApplicationEventPublisher` → monitor 监听器 → `mon_login_info` | 见 §6.2.1 |
| 审计日志写库 | **异步**（@Async） | `OperateTraceAspect` | 审计事件 → 异步执行器 → `mon_journal` insert | 永不失败业务请求，见 §6.2 |
| 应用启动 | 主线程 | JVM | 容器初始化 → Bean 装配 → `JwtProperties` 校验 JWT 密钥 → dev 由 `base.config.DatabaseInitializer` 初始化数据库 | 生产不自动建表；无 `spring.sql.init.*` |
| 前端刷新协作 | 浏览器事件循环 | axios 拦截器 | 401 → single-flight refresh → 重放 | 只发起一次刷新；精确语义见本节下方 |
| 缓存访问 | 请求线程内同步 | Service/Cache | Caffeine 或 Redis | 无异步写回 |

前端 401 刷新协作（`share/src/http/refresh.js`、`share/src/http/index.js`；本节为唯一规范表述）：同一时刻只有一个刷新在途，其余 401 排队等待；`{ silent: true }` 的 owner（bootstrap 的 `__skipAuthRefresh` 探测）自身不通知 `onRefreshFailure`，非静默排队调用者仍收到失败且只通知一次；refresh 自身的 401 触发 `forceLogout`，不重放。

一次 `/api/**` 请求的处理顺序：

1. **XssFilter**（最高优先级）：清洗 query、form、JSON body，降低存储型 XSS 风险。
2. **OriginCheckCsrfFilter**：非安全方法校验 `Origin/Referer`，与 CORS 白名单复用。
3. **JwtAuthenticationFilter**：从 `secure_access` Cookie 或 `Authorization: Bearer` 读令牌，校验签名与过期，加载 UserDetails，写 `SecurityContext`。
4. **SecurityFilterChain**：`/api/**` 无状态；`permitAll`/`authenticated` 按路径；未认证返回 401 JSON。
5. **DispatcherServlet**：HandlerMapping → HandlerAdapter → Interceptor。
6. **LicenseInterceptor**：对 `/api/system/**`、`/api/cms/**`、`/api/monitor/**` 校验 License 与 tier；`/api/license/**` 排除。
7. **@PreAuthorize**：按权限串方法级鉴权。
8. **Controller → Service → Mapper**：业务编排、事务、SQL。
9. **GlobalExceptionHandler**：统一 ProblemDetail；业务异常携带 i18n 键。

其他链：`/oauth2/**`、`/login/**`、`/.well-known/**`（仅 `oauth` profile）；`/actuator/health/**` 公开，其余需认证。

实际存在 `monitor.config.InvokeInfoConfig` 定义的 `@Bean("taskExecutor")`（`ThreadPoolTaskExecutor`，供 @Async 审计写入使用）与 `base.service.impl.CaffeineCacheServiceImpl` 的单线程 `ScheduledExecutorService`（TTL 到期驱逐）；没有 MQ 消费者；`JournalServiceImpl.save` 仍是唯一的 @Async 旁路。

### 6.2 审计与可观测

（本文 §6.2 为代码锚点章节：`JournalServiceImpl`、`AuditLossMetrics`（ISS-042）引用此节。）

审计链路由两件事共同定义，二者合在一起构成"既不拖慢业务、又不静默丢行"的约定：

1. **审计绝不失败业务请求**：`@OperateTrace` 切面与审计写库不得抛出影响主流程的异常；`try/catch` 兜底是规范要求，不是实现细节。
2. **`mon_journal` 写库异步化**：`JournalServiceImpl.save` 经 `@Async` 在独立线程执行，主事务不等它；代价是行可能丢失，因此必须可观测——`AuditLossMetrics` 以 Micrometer 计数器 `inkwash.audit.loss` 导出丢行信号，分 `submit`（切面未能提交到执行器）与 `write`（异步 insert 失败）两个阶段，运维可直接在该指标上配告警，而不是靠 grep 日志。

#### 6.2.1 认证轨迹与操作日志的单表分工

（`LogoutEvent`、`LoginEventListener`、`LoginInfoService.recordLogout` 引用此节。）

| 表 | 记录者 | 内容 | 失败语义 |
| --- | --- | --- | --- |
| `mon_login_info` | `LoginEventListener`（同步 `@EventListener`，契约 `base.event.LoginEvent`/`LogoutEvent/LoginContext`） | 用户、身份、登录类型、IP、设备、浏览器、系统、状态、消息、登出时间 | 与登录主事务同线程、同成败；登出必须关闭最近一次未关闭会话（`recordLogout` 盖 `logout_time`），否则认证轨迹无法闭环 |
| `mon_journal` | `OperateTraceAspect` → 异步 insert | 模块、操作、URL、方法、参数、结果、失败原因、IP、耗时 | 永不失败业务请求；丢行暴露为 `inkwash.audit.loss` |

分工原则：`mon_login_info` 负责认证轨迹（登录/登出会话的开与合），`@OperateTrace` 刻意**不覆盖**登出（登出属认证轨迹，详见 §11.5）；`mon_journal` 负责关键写操作溯源。两表职责不重叠、不遗漏。

其余可观测能力：JVM/OS/磁盘/数据源指标（`MetricsController`）、Actuator（`health,info,metrics,prometheus`）、SLF4J+Logback（dev 开 DEBUG，prod 收敛 INFO 且敏感字段脱敏）。分布式追踪（OTLP）当前未接入；拆服务前需评估补齐。

### 6.3 并发与加锁

系统不使用 `synchronized` 或分布式锁；正确性依赖数据库条件更新、唯一键与缓存 CAS。

| 场景 | 并发风险 | 机制 | 边界 |
| --- | --- | --- | --- |
| 文章状态流转 | 审核/发布互相覆盖 | 条件 UPDATE `WHERE status=expected`；0 行冲突 | 调用方需重试或刷新 |
| 文章互动/评论点赞 | 重复操作 | `(article_id, actor_id)`、`(comment_id, actor_id)` 唯一键 | 冲突转业务提示 |
| 互动计数 | 并发丢失更新 | 条件 UPDATE `SET count = count + 1` + 唯一键兜底 `DuplicateKeyException` | 重复计数被拒绝，计数为数据库原子更新 |
| refresh 轮换 | 并发重放 | `jwt:consumed:{jti}` CAS；重用吊销 `jwt:revoked:{fam}` | 多实例必须 Redis |
| access 登出 | 已退出令牌继续用 | `jwt:blacklist:{accessToken}` | TTL = access 剩余有效期 |
| 权限缓存 | 变更后旧值生效 | `@CacheEvict` 精确清理 | 多实例需 Redis |
| 文件上传 | 覆盖/目录穿越/伪装类型 | UUID 文件 key、统一归一化 `uploadBase`、扩展名 + 声明 MIME + 文件头魔数校验 | 依赖 `nosniff` 等响应头；无病毒扫描，生产建议对象存储 |

### 6.4 缓存一致性

| 缓存名 | 内容 | 失效时机 |
| --- | --- | --- |
| `USER_PERMISSIONS_CACHE` | 用户权限串集合 | 用户/组/角色/权限变更 |
| `ROLE_PERMISSIONS_CACHE` | 角色权限集合 | 角色/权限变更 |
| `MENU_TREE_CACHE` | 菜单树 | 菜单变更 |
| `SENSITIVE_WORDS_CACHE` | 敏感词表（JSON 可序列化） | 词表变更；`SensitiveMatcher` 由词表按需重建，**不缓存自动机对象**（避免 prod Redis JSON 反序列化失败） |
| `GENERAL_CACHE` / `GENERAL_TTL_CACHE` | 通用短时缓存 | TTL |
| `jwt:consumed:{jti}` / `jwt:revoked:{fam}` / `jwt:blacklist:{accessToken}` | 令牌状态 | 各自有效期 |

dev 用 Caffeine（进程内），prod 用 Redis（多实例共享，Redis 超时 3s）。缓存只作加速层，不改变事实源；**例外**：JWT 吊销与 refresh 轮换状态只存在于缓存——Redis 故障将使这些能力失效（快速失败，不回源数据库）。缓存名在 `CacheConsts` 显式注册（ISS-016：动态创建的 Caffeine 缓存没有过期与容量约束），两套 CacheConfig 分支同步。

---

## 7. 接口契约与协作

### 7.1 外部接口规范

| 项目 | 规范 |
| --- | --- |
| 协议 | HTTP/HTTPS，JSON（`application/json;charset=utf-8`） |
| 前缀 | `/api`；按域分组：`/api/auth`、`/api/system`、`/api/cms`、`/api/monitor`、`/api/license`、`/api/support/file`、`/api/preference`、`/api/profile` |
| 命名 | 资源复数 + HTTP 动词；状态流转用子资源动作，如 `POST /api/cms/articles/{id}/review` |
| 版本 | 暂无 `/v1`；破坏性变更需新增路径或版本前缀 |
| 分页 | `page`、`size`；统一分页结构；公共接口经 `PageUtil` 钳制上限与默认值 |
| 错误 | RFC 7807 ProblemDetail；业务异常携带 i18n 键；401/403 统一 JSON |
| 幂等 | 查询天然幂等；互动拆 `agree/unagree` 等独立动作防重放 |
| 安全 | 默认认证；显式白名单；写操作校验 Origin；方法级注解 |
| 审计 | 关键写操作由 §6.2 审计链路记录 |
| 国际化 | 消息键 + `Accept-Language`；默认中文，不回退系统语言 |

### 7.2 接口设计检查表

| 检查项 | 要求 | 本项目做法 |
| --- | --- | --- |
| 契约稳定 | 名称、参数、返回、错误语义稳定 | REST 资源命名；子资源动作 |
| 抽象层次 | 表达"做什么"，不暴露内部 | Controller 只出视图对象 |
| 最小接口 | 一接口一职责 | 互动拆正反动作 |
| 幂等与重试 | 明确可否重试 | 唯一键防重 |
| 错误语义 | 错误码/HTTP/消息键一致 | ProblemDetail + i18n |
| 版本兼容 | 破坏性变更不静默 | 新增字段兼容；破坏性变更新路径 |
| 安全边界 | 默认认证、显式白名单 | 白名单集中配置 |
| 可观测 | 关键接口可审计 | §6.2 审计链路 |
| 性能边界 | 分页/批量/上传有上限 | PageUtil 钳制；上传单 50MB/请求 100MB |

### 7.3 内部契约

| 契约 | 作用 | 扩展方式 |
| --- | --- | --- |
| `LoginStrategy`/`LoginStrategyFactory`/`LoginParam` | 多态登录 | 新增 AuthType、参数、策略 |
| `CurrentUserProvider` | base 获取当前用户的唯一窄口（S1） | security 启动装配；替换认证体系只换实现 |
| `PermissionAuthority` | 权限串包装 `GrantedAuthority` | 加数据与注解即可 |
| `FileStorageService` | 文件抽象 | 新增对象存储实现 |
| `base.event`（LoginEvent/LogoutEvent/LoginContext） | 登录/登出事件契约 | 新增监听器；后续可换 MQ |
| `base.provider.UserCountProvider` | License tier 取用户数 | system 适配实现 |
| `base.support.mail.MailSenderProvider` | 邮件发送端口（唯一 SMTP 出口） | `JavaMailSenderProvider` 是唯一实现；返回 `MailSendResult` 区分 `DISABLED`/`NO_SENDER`/`FAILED`；`mail.enabled` 控制开关；平台与业务模块共用 |
| `CacheConsts` | 统一缓存名与 TTL | 注册并配置失效 |

### 7.4 模块协作与前端配合

- security 发布 `LoginEvent`/`LogoutEvent`（`base.event` 契约）→ monitor 记录认证轨迹（§6.2.1）。
- cms 发布审核/发布事件 → 监听器生成 `sys_notice` 通知（错误码少映射）。
- 事件事件（除审计写库）在事务/请求线程内同步发布，监听器与主流程同成败；没有事务性发件箱与重试队列。
- 前端 axios 单例 `withCredentials=true`，401 → single-flight 刷新 → 重放；失败清空登录态；精确语义见 §6.1。

---

## 8. 开发架构视图

### 8.1 工程划分

| 工程 | 形态 | 技术栈 | 产物 |
| --- | --- | --- | --- |
| `inkwash-api` | Maven 单体多包 | Java 25、Spring Boot 4.1.2、MyBatis 4.1.0 | 可执行 JAR `inkwash-0.5.3.jar` |
| `inkwash-cmd` | Maven CLI | Java 25、Picocli、JJWT | `inkwash-cmd-0.5.3.jar` |
| `inkwash-site` | pnpm workspace | Vue 3.5、Vite 8、Pinia 4 | 静态资源（admin/web） |
| `database` | SQL 脚本 | MySQL/H2 | schema 与数据 |

### 8.2 inkwash-api

目录组织遵循 §2.1 包角色。构建与测试：

- Maven 可执行 JAR；JUnit Jupiter + Mockito + H2 集成测试 + Spring REST Docs + JaCoCo；测试**无需 Docker/Testcontainers**。
- dev 默认 profile（H2 + Caffeine）；测试快速反馈；`SchemaParityTest` 守护双库等价。
- 后端测试规模 900+ 用例。
- 架构守卫测试族见 §2.3（8 个测试）。

### 8.3 inkwash-cmd

离线 License 工具，不参与 API 运行时；与 API 共享 License 数据格式，不共享私钥。

```text
inkwash-cmd/
├── pom.xml
└── src/main/java/top/ruilink/inkwash/cmd/
    ├── InkwashCmd.java          # Picocli 入口
    ├── command/                 # keygen、generate、validate、machine-code
    ├── license/                 # 签名、验签、数据模型
    └── util/                    # 文件、编码、机器码辅助
```

| 子命令 | 输出 | 安全要求 |
| --- | --- | --- |
| `keygen` | RSA 公私钥 PEM | 私钥离线最小权限；fail-closed 原子写入；`*.pem` 全局禁止入库 |
| `generate` | License 文件 | 私钥签名；签发记录可审计 |
| `validate` | 校验结果 | 公钥验签；受托公钥指纹核对 |
| `machine-code` | 32 位 hex 指纹 | 只输出指纹 |

API 只持公钥：内置公钥随制品发布，可由 `LICENSE_PUBLIC_KEY` 覆盖；`expirationDate` 在 API 与 CLI 端均强制校验（为 null 表示永久授权），缓存 TTL 不超过剩余有效期。

### 8.4 inkwash-site

```text
inkwash-site/
├── packages/
│   ├── admin/       # 管理端：hash 路由、动态菜单、系统/内容/监控（端口 9090）
│   ├── web/         # 用户端：history 路由、文章/登录/个人中心（端口 9089）
│   └── share/       # axios 单例、single-flight refresh、auth store、API、i18n、工具、组件
├── pnpm-workspace.yaml
└── package.json
```

| 包 | 关键设计 |
| --- | --- |
| `admin` | 登录后按后端菜单动态注册路由；Element Plus + ECharts；服务端驱动导航 |
| `web` | 静态路由为主；登录态控制互动入口；公共浏览免登录 |
| `share` | `http/index.js` axios 单例（baseURL `/api`、`withCredentials`、超时 50s、无自动重试）；`http/refresh.js` single-flight 401 刷新；`stores/auth.js` 5 分钟用户信息缓存 |

Vite 将 `/api`、`/uploads`、`/oauth2`、`/.well-known` 代理到 `http://localhost:9080`（`VITE_API_URL` 可覆盖）；应用标题来自后端 `GET /system/meta`，非环境变量。前端逻辑纯 JavaScript（无 TS 类型层）。

### 8.5 复用与可测试性

"重用测试是关键"：可重用单元必须证明契约稳定，否则复用扩散缺陷。

| 复用单元 | 复用方式 | 守卫 | 风险 |
| --- | --- | --- | --- |
| `base` 通用能力 | 后端模块依赖 | `BaseLayerBoundaryTest` | 通用变更影响所有模块 |
| `share` 前端能力 | admin/web 引用 | 单测 + E2E 登录/刷新 | 共享包变更影响两端 |
| 登录策略/权限串 | 新登录方式/新接口 | 策略单测 + `MethodSecurityPolicyTest` | 权限串与数据漂移 |
| schema 脚本 | dev/test/prod | `SchemaParityTest` | 双库方言差异 |
| 架构图与文档 | 评审/交付 | 源校验、链接检查 | 文档与代码漂移（本文以锚点对照表 14.5 缓解） |

可测试性要求：领域规则可单测无需起全应用；新接口补方法级注解与至少一个契约/集成测试；新缓存验证失效路径；schema 变更双库等价；共享包变更跑 admin+web 两端构建。

---

## 9. 物理架构视图

### 9.1 物理拓扑

![图 7 部署拓扑](./diagrams/07-deployment.png)

| 环境 | 节点 | 软件 | 端口/资源 |
| --- | --- | --- | --- |
| 开发 | 工作站 | Vite admin/web | 9090、9089（代理 → 9080） |
| 开发 | 工作站 | Spring Boot JAR | 9080（dev：H2 内存 + Caffeine + ./uploads） |
| 生产 | 接入节点 | Nginx | 80/443：静态资源 + `/api` 反代；`/api/auth/*` 共享 `limit_req`；backend 固定 IP `172.28.0.10` |
| 生产 | 应用节点 | Spring Boot JAR（prod）| 9080；`compose.yaml` 当前为**单实例**（多实例需另配共享存储与编排） |
| 生产 | 数据节点 | MySQL 8 | 3306；TLS 必填（`ProdStartupGuard` 拒绝 `useSSL=false`） |
| 生产 | 缓存节点 | Redis | 6379；3s 超时，readiness 关键依赖 |
| 生产 | 存储节点 | 本地命名卷 `uploads` | `compose.yaml` 单实例持久化；多实例需共享卷/对象存储 |
| 生产 | 外部服务 | SMTP、GitHub OAuth2 | 可选 |
| 运维工作站 | `inkwash-cmd.jar` + 私钥 | 离线签发 | 私钥不进应用节点 |

**部署单元**：site 构建静态资源由 Nginx 托管；api 单 JAR（cms 可构建期裁剪）；cmd 在离线环境运行。

### 9.2 软件到硬件的映射

| 节点 | 单元 | 方式 | 说明 |
| --- | --- | --- | --- |
| 接入节点 | Nginx + admin/web 静态资源 | 安装/拷贝 | 版本化目录；`client_max_body_size` 100MB；`/uploads` 独立 location；`/api/auth/*` 60r/m + burst 20 共享限流；覆盖写入 `X-Real-IP` |
| 应用节点 | `inkwash-api.jar` | JAR + 环境变量 | `SPRING_PROFILES_ACTIVE=prod`；graceful shutdown；`server.trusted-proxies` 指向网关 |
| 应用节点 | `uploads/`、日志 | 挂载/采集 | compose 单实例命名卷；多实例须共享卷或对象存储 |
| 数据节点 | MySQL schema | 手动执行 `CREATE TABLE IF NOT EXISTS` 脚本 | 应用不自动建表，脚本无 `DROP TABLE`；尚无版本化迁移工具 |
| 缓存节点 | Redis | 安装/托管 | 持久化、认证 |
| 运维工作站 | cmd + License 私钥 | 离线 | 私钥绝不进 API 镜像/配置 |

### 9.3 部署检查与优化

| 检查项 | 现状 | 建议 |
| --- | --- | --- |
| 节点选择 | `compose.yaml` 单应用节点 + Nginx 网关 | 横向扩容前必须接入对象存储/共享卷与双实例编排 |
| 网络 | DB/Redis 不暴露公网；`MYSQL_URL` 必须 TLS | 安全组最小放行；HTTPS 终止于 Nginx；配置 `sslMode=VERIFY_CA` 与信任库 |
| 容量 | 连接池/堆/磁盘未定值；Redis 3s 超时 | 压测后配置；磁盘告警；Redis 熔断/降级待补 |
| 故障域 | 单库单 Redis 单点，令牌状态不回源 | 主从/备份；Redis 高可用；DB 持久化令牌状态需重设计 D11 |
| 成本 | 单体+单库低成本 | 先纵向扩容，再按瓶颈拆分 |
| 部署方式 | JAR + Nginx + 幂等 SQL；`compose.yaml` | 引入版本化迁移工具与自动化脚本；保留回滚版本 |
| 可观测 | health,info,metrics,prometheus + 日志 + 审计表（readiness 含 Redis） | 完善指标/告警/日志聚合；`inkwash.audit.loss` 告警 |
| 凭据 | 种子账号使用公开默认口令 `Super99*`（便于开箱体验） | 上线前必须改为强口令并定期轮换；建议增加首登强制改密 |

JVM 建议：显式 `-Xms/-Xmx`；生产日志 INFO；graceful shutdown；环境变量注入 DB/Redis/JWT/License 公钥与 `SERVER_TRUSTED_PROXIES`。

---

## 10. 数据架构视图

### 10.1 持久化机制

| 机制 | 用途 | 理由 | 边界 |
| --- | --- | --- | --- |
| 关系数据库 | 业务数据、权限、内容、审计 | 事务与约束成熟 | prod MySQL；dev H2 |
| 缓存 | 权限、敏感词、JWT 状态 | 高频读 + 短期状态 | 非事实源（JWT 状态例外）；多实例需 Redis |
| 本地/共享文件 | 上传文件 | 简单低成本 | 多实例需共享卷 |
| License 文件 | 离线授权 | 可验签 | 私钥离线；到期已强制校验，吊销名单待补 |
| 消息队列 / 搜索引擎 | 未使用 | 单体阶段避免过早分布式 | 同步事件为折中 |

### 10.2 数据域、表清单与 ER

![图 8 核心数据 ER](./diagrams/08-data-er.png)

共 **24 张表**，四个数据域：

| 数据域 | 表 | 说明 |
| --- | --- | --- |
| 授权域 | `sys_user`、`sys_group`、`sys_user_group`、`sys_role`、`sys_group_role`、`sys_permission`、`sys_role_permission`、`sys_menu` | RBAC + 用户组；菜单与权限串同源 |
| 身份与偏好 | `sys_account`、`sys_identity`、`sys_preference`、`sys_notice`、`sys_notice_action` | 一种登录方式一条 account；身份标识；界面偏好；站内通知与已读（`(notice_id, user_id)` 唯一） |
| 内容域 | `cms_article`、`cms_category`、`cms_term`、`cms_article_term`、`cms_comment`、`cms_comment_interaction`、`cms_interaction`、`cms_sensitive` | 文章、分类、标签、评论、互动、敏感词 |
| 运维与存储 | `mon_login_info`、`mon_journal`、`media_file` | 认证轨迹、操作日志、文件元数据（分工见 §6.2.1） |

| # | 表 | 主键/唯一键 | 用途 |
| --- | --- | --- | --- |
| 1 | `sys_user` | `id` | 用户主表（状态控制 + 审计字段） |
| 2 | `sys_group` | `id` | 用户组（树形：`parent_id` + 派生 `level`） |
| 3 | `sys_user_group` | `(user_id, group_id)` | 用户-组关联 |
| 4 | `sys_role` | `id`、`code` 唯一 | 角色（`status` 参与授权过滤） |
| 5 | `sys_group_role` | `(group_id, role_id)` | 组-角色关联 |
| 6 | `sys_permission` | `id` | 权限（`module`/`resource`/`action` 拼权限串，`status=1` 参与） |
| 7 | `sys_role_permission` | `(role_id, permission_id)` | 角色-权限关联 |
| 8 | `sys_menu` | `id` | 菜单与前端路由（`authority` 与权限串同源） |
| 9 | `sys_account` | `id` | 登录账号：一种登录方式（PASSWORD/SMS/OAUTH2/QR）一条记录 |
| 10 | `sys_identity` | `id` | 手机号/邮箱/OIDC subject 身份标识 |
| 11 | `sys_preference` | `user_id` | 用户界面偏好 |
| 12 | `sys_notice` | `id` | 站内通知（指定接收人、内容） |
| 13 | `sys_notice_action` | `(notice_id, user_id)` | 通知已读记录（`read_time`） |
| 14 | `cms_article` | `id`；索引 `(status, publish_time)`、`(author_id, create_time)` | 文章（状态机 + 作者 + 封面文件引用） |
| 15 | `cms_category` | `id` | 分类（树形，`level` 派生规则受测） |
| 16 | `cms_term` | `id` | 标签 |
| 17 | `cms_article_term` | `(article_id, term_id)` | 文章-标签多对多 |
| 18 | `cms_comment` | `id` | 评论（`parent_id` 自关联楼中楼；状态控制） |
| 19 | `cms_comment_interaction` | `(comment_id, actor_id)` 唯一 | 评论点赞防重 |
| 20 | `cms_interaction` | `id`、`(article_id, actor_id)` 唯一 | 文章四类互动（赞/藏/享/踩）防重 |
| 21 | `cms_sensitive` | `id` | 敏感词（缓存校验） |
| 22 | `mon_login_info` | `id` | 认证轨迹：登录/登出会话开合（§6.2.1） |
| 23 | `mon_journal` | `id` | 操作日志：异步写库 + 丢行指标（§6.2） |
| 24 | `media_file` | `id` | 文件元数据（原始名、fileKey、大小、MIME、上传人） |

关键关系：组树 `sys_group(parent_id, level)`；评论 `cms_comment.parent_id`自关联（楼中楼）；互动唯一键防重放。

### 10.3 schema 管理与一致性

| 环境 | 数据库 | 初始化 |
| --- | --- | --- |
| dev/test | H2 内存库（MySQL 兼容模式） | `base.config.DatabaseInitializer` 执行 `h2-schema.sql` + `init-data.sql`；无 `spring.sql.init.*` |
| prod | MySQL 8 | 部署前手动执行 `mysql-schema.sql`（`CREATE TABLE IF NOT EXISTS`，无 `DROP TABLE`）+ `init-data.sql`（+ `demo-data.sql` 可选）；不自动建表；生产执行前必须备份 |

- `mysql-schema.sql` 已移除全部破坏性 `DROP TABLE`，可重复执行且不会清空已有表；**尚无版本化迁移工具（Flyway/Liquibase）**，升级仍需人工审阅增量 DDL。
- 修改表结构**必须双写两份 schema**并通过 `SchemaParityTest`（表、列、索引一致且无重复索引列）。
- 数据库不声明外键，引用完整性由应用层维护；删除/更新需显式处理关联（如删除文章级联清理评论/封面文件）。
- 审计字段由 `BaseEntity` 统一提供（`id`、`creator`、`updater`、`createTime`、`updateTime`）。
- 角色/组/权限的禁用状态参与权限与菜单查询（`status` 过滤，2026-11 修复）。

### 10.4 数据一致性与分布策略

| 场景 | 策略 |
| --- | --- |
| 关联完整性 | 无外键 + 应用层校验 + 定期巡检 |
| 文章状态并发 | 条件 UPDATE；0 行冲突 |
| 互动唯一性 | 唯一键 |
| 计数一致性 | 条件 UPDATE 原子递增 + 唯一键兜底 |
| 跨模块事件 | 事务内同步（审计写库例外，§6.2） |
| 缓存一致性 | 变更后精确 `@CacheEvict` |
| refresh 状态 | 缓存 CAS；多实例必须 Redis |
| 双数据库 | SchemaParityTest 等价 |

按《一线架构师实践指南》数据分布 6 种策略评估：当前为**集中**（单库）+ 缓存子集；未采用分区/复制/重组/多租户独立 Schema。应用原则：能集中就不分布；按一致性要求选缓存或复制；分布必须与拓扑匹配（多实例前先解决 Redis 与共享文件）。备份：数据库每日全量+binlog、恢复演练；Redis AOF/RDB；文件快照或对象存储版本化；License 私钥离线备份且与 API 节点分离。

---

## 11. 安全与认证设计

### 11.1 安全基线

默认拒绝、显式放行；认证、授权、License 三层拦截；关键操作留痕；无通配符 CORS（`CorsWildcardGuardTest`）。

### 11.2 登录策略

| authType | 策略 | 凭证 | 备注 |
| --- | --- | --- | --- |
| PASSWORD | `PasswordLoginStrategy` | 密码 + 可选图形验证码 | BCrypt(12)；5 次错误锁 15 分钟；3 次触发验证码 |
| SMS_CODE | `SmsLoginStrategy` | 手机号 + 短信验证码 | 5 分钟有效；需注入已配置的 `SmsSenderProvider` Bean，否则 `/api/auth/sms/code` 返回 503，前端置灰标注 |
| OAUTH2 | `OAuth2LoginStrategy` | GitHub 授权码 | 仅 `oauth` profile |
| QR_CODE | `QrCodeLoginStrategy` | 二维码票据 | 3 分钟有效；用户端确认 |

### 11.3 令牌与会话

- HS384，issuer `ruilink`；access 1 天，refresh 7 天。
- Cookie：`secure_access` / `secure_refresh`，HttpOnly，`SameSite=Lax`，refresh 路径限 `/api/auth`。
- refresh 轮换：新 jti + 家族 `fam`；`jwt:consumed:{jti}` CAS；重用即 `jwt:revoked:{fam}` 吊销家族；登出写 `jwt:blacklist:{accessToken}`。
- 生产启动校验：`AUTH_JWT_SECRET` 缺失、占位、未解析或短于 HS384 最小长度时拒绝启动（`JwtProperties`，2026-11 修复）。

### 11.4 威胁与措施

| 风险 | 措施 | 当前边界 |
| --- | --- | --- |
| XSS | `XssFilter` + `XssUtil.sanitizeMarkdown`；markdown 渲染 DOMPurify | 清洗失败降级并告警；已移除未使用的 OWASP HTML Sanitizer 依赖 |
| CSRF | Origin/Referer 校验 + CORS 白名单；拒绝响应为 RFC 9457 `ProblemDetail` | 依赖部署正确配置 |
| 令牌泄露 | HttpOnly Cookie、轮换、黑名单 | `secure=false` 仅限本地调试 |
| 暴力破解 | 失败计数、锁定、验证码；网关 `/api/auth/*` 共享 `limit_req`；应用限流与审计共用可信 IP 解析 | 应用内桶为进程内配额，多实例依赖网关共享限流 |
| 越权 | 方法级 `@PreAuthorize` + 服务层归属校验 | 缺注解构建失败 |
| 文件上传 | 大小限制、扩展名 + 声明 MIME + 文件头魔数校验、路径归一化防穿越/越界删目录 | 无病毒扫描；多实例需对象存储 |
| 敏感内容 | 敏感词表缓存 + 按需重建自动机 | 词库运营维护 |
| 操作审计 | Jackson JSON 树递归脱敏敏感字段（含转义引号、嵌套结构） | 异步写库失败仅由 `inkwash.audit.loss` 暴露 |
| 商业授权 | RSA + 机器码 + 到期日期 + tier | 无吊销名单；缓存 TTL 受剩余有效期约束 |
| 依赖安全 | 较新依赖版本 | 持续跟进 CVE |

### 11.5 文件存储

`FileStorageService`（upload/download/downloadStream/delete/getFileUrl）；默认 `LocalStorageServiceImpl`（`./uploads`，URL 前缀 `/uploads/`）；统一归一化 `uploadBase` 防目录穿越与空目录清理越界；`MimeTypeValidator` 在落盘前校验扩展名、声明 MIME 与文件头魔数；元数据入 `media_file`。

### 11.6 License 校验

- `LicenseValidator` RSA 公钥验签 + 机器码比对 + **到期日期校验**（`expirationDate == null` 表示永久授权，否则 `VerifyStatus.EXPIRED`）；`LicenseInterceptor` 拦截受控路径。
- `HardwareFingerprinter` 生成 32 位 hex 机器指纹；`inkwash-cmd` 私钥签发，私钥不进 API 运行时；`generate` / `validate` 与 API 端到期规则一致。
- 签名与 tier 缓存、`LicenseController` 的 `/api/license/info` 结果缓存均按 `min(license.cache-ttl-minutes, 剩余有效期)` 设 TTL，缓存命中时也检查到期，过期即清除；仍**无吊销名单**。
- 随包试用 `license.dat` 到期日为 `2036-12-31T23:59:59`；授权校验边界与商业交付流程见 `inkwash-cmd/README.md`，密钥保管红线见 `CONTRIBUTING.zh-CN.md` 的 PR 检查清单。

---

## 12. 非功能细化与权衡

**性能与容量**：常规毫秒级；权限/菜单缓存；列表靠覆盖索引与钳制分页；审计/登录记录是增长点，需归档策略；监控命中率、连接池等待、慢 SQL、磁盘增长。

**可用性**：当前 `compose.yaml` 为单实例（本地 `uploads` 卷）；多实例需 Redis + 共享/对象存储 + 网关共享限流；Redis 3s 超时快速失败，权限缓存可回源，但 refresh/吊销失效（不回源 DB，无熔断降级）；建议双实例 + Nginx 健康检查 + 数据库主从。

**可维护性**：边界与包角色由测试固化；统一异常/分页/权限串；手写 SQL 需评审；双 schema 是主要维护成本。

**可扩展性**：新登录方式 → AuthType + 策略；新模块 → §2.1 分包 + 守卫；新存储 → FileStorageService；新缓存 → CacheConsts。

**兼容性**：JDK 25、Node ≥22.12、pnpm 9；MySQL 8；无 `/v1` 前缀。

**国际化**：后端 `i18n/messages`，`fallback-to-system-locale=false`，默认 zh_CN；前端 `share/locale` zh-CN/en；业务异常只抛消息键。

**质量属性权衡**：

| 权衡 | 选择 | 代价 |
| --- | --- | --- |
| 安全 vs 易用 | HttpOnly Cookie + CSRF/Origin 校验 | 刷新复杂度增加 |
| 一致性 vs 性能 | 权限缓存短窗口不一致；状态/吊销强一致 | 失效机制维护 |
| 简单 vs 可扩展 | 单体多模块 + 守卫 | 裁剪需重新打包 |
| 同步事件 vs 韧性 | 路径内同步强一致；审计写库异步（§6.2） | 异步丢行需指标兜底 |
| 本地文件 vs 对象存储 | 本地先足 | 多实例受限 |
| 编译期插件 vs 运行时灵活 | 编译期 cms 裁剪 | 运行时插件待商业需求 |

---

## 13. 技术演进

### 13.1 演进路线

**近期（1–2 迭代）**：
1. 版本化数据库迁移（Flyway/Liquibase）与生产 TLS/信任库标准化。
2. License 吊销名单、Redis 熔断降级与令牌状态可靠性评估。
3. 对象存储实现与多实例编排；补充 REST Docs 汇总页与登录异常告警（基于 `mon_login_info` 与 `inkwash.audit.loss`）。

**长期**：
1. 按 `cms → monitor → system/security` 顺序评估拆服务；拆分前下沉 `SecurityUtil`、事件等共享契约为独立契约模块（当前守卫测试会在越界时失败，变红即提示先解耦）。
2. 多租户（商业需要时）。
3. 插件 SPI：登录方式、存储、通知渠道、内容类型。

---

## 14. 附录

### 14.1 接口清单（按前缀）

| 前缀 | 能力 |
| --- | --- |
| `/api/auth` | 登录、登出、注册、验证码、短信码、二维码、刷新令牌、当前用户、OAuth2 |
| `/api/system/**` | 用户、组、角色、权限、菜单、通知、元信息等平台管理；`GET /api/system/meta` 公开 |
| `/api/license` | License 信息、校验、状态、健康、公钥（`/info`、`/health`、`/public-key` 公开） |
| `/api/preference` | 用户偏好读写 |
| `/api/profile` | 个人资料、头像、密码、安全设置 |
| `/api/cms/**` | 文章、分类、标签、评论、互动、敏感词、看板全部能力（公共浏览接口按白名单公开） |
| `/api/monitor/**` | 指标、登录记录、操作日志、审计查询 |
| `/api/support/file` + `/uploads/**` | 文件上传与静态访问 |
| `/actuator/health`、`/actuator/info` | 健康与信息 |

### 14.2 关键配置项

| 配置 | 默认/说明 |
| --- | --- |
| `server.port` | `9080` |
| `spring.profiles.active` | `dev` |
| `auth.jwt.secret` | 生产必须由 `AUTH_JWT_SECRET` 注入；缺失/占位值启动即失败 |
| `auth.jwt.access/refresh-expire-time` | 1 天 / 7 天 |
| `auth.cookie.*` | secure dev=false、prod 强制 true；SameSite Lax |
| `auth.credential.password.*` | 5 次错误 / 锁 15 分钟 / 3 次触发验证码 |
| `auth.register.audit` / `default-group-name` | `true` / `Users` |
| `spring.datasource.url` | prod 必须由 `MYSQL_URL` 注入，无默认值；含 `useSSL=false` 启动拒绝（`ProdStartupGuard`） |
| `spring.data.redis.timeout` | prod `3000`（3 秒）；readiness 纳入 Redis |
| `server.trusted-proxies` | prod 默认 `172.28.0.10`（compose 网关）；其他部署用 `SERVER_TRUSTED_PROXIES` 覆盖 |
| `cors.allowed-origin` | 默认本地 9089/9090；如需预留本地来源使用 9088；生产 `CORS_ALLOWED_ORIGINS` |
| `license.public-key` | 内置默认值（可被 `LICENSE_PUBLIC_KEY` 覆盖）；公钥非秘密 |
| `license.cache-ttl-minutes` | `720`（实际 TTL 受剩余授权有效期约束） |
| `file.storage.local.*` | `./uploads` / `/uploads/` |
| 网关 `limit_req` | `/api/auth/*` 按 `$remote_addr` 共享 `60r/m`，`burst=20`，`limit_req_status 429` |
| `spring.servlet.multipart.*` | 单文件 50MB / 请求 100MB |
| `management.endpoints.web.exposure.include` | `health,info,metrics,prometheus` |
| `springdoc.api-docs.enabled` / `springdoc.swagger-ui.enabled` | springdoc 3.2.1（Jackson 3）在 dev 默认开启 `/v3/api-docs`、`/swagger-ui.html`（dev 安全链放行）；prod 显式关闭，网关亦不转发 |
| `mail.enabled` | dev 仅日志 |
| `mybatis.type-handlers-package` | 只指向 `.handler` 包（§2.1） |

### 14.3 外部依赖

| 依赖 | 必需性 | 失败影响 |
| --- | --- | --- |
| MySQL | 生产必需（TLS） | 服务不可用 / 拒绝启动 |
| Redis | 生产必需（3s 超时） | 3s 后快速失败；refresh/吊销失效且不可回源 |
| SMTP | 可选 | 邮件降级日志 |
| 短信服务商（`SmsSenderProvider`） | 短信登录必需 | 未配置时 `/api/auth/sms/code` 返回 503 |
| GitHub OAuth2 | 可选 | 仅影响该登录方式 |
| License 文件/公钥 | 商业交付必需 | 受控接口被拦截；过期同样被拦截 |
| 本地磁盘/共享卷 | 必需 | 上传下载失败；单实例卷阻碍水平扩展 |

### 14.4 架构图与文档文件清单

| 文件 | 说明 |
| --- | --- |
| `reference/diagrams/*.png` | 文档内引用的预览导出 |
| `reference/images/*.png` | README 的导出集（产品截图） |


### 14.5 参考资料

- 代码：`inkwash-api/`、`inkwash-cmd/`、`inkwash-site/`。
- 数据库：`inkwash-api/database/{h2-schema.sql,mysql-schema.sql,init-data.sql,demo-data.sql}`。
