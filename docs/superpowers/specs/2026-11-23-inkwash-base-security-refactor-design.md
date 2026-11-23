# Inkwash API `base` / `security` 包结构与代码质量重构设计

- 日期：2026-11-23
- 状态：方案已选定，等待实现计划；**本文件不代表可以开始改代码**
- 范围：`inkwash-api/src/main/java/top/ruilink/inkwash/base/**` 与 `security/**`，以及对应测试与 `reference/system-design.md`

## 1. 意图与原因

当前 `base` 和 `security` 的包划分不按依赖方向组织，导致：

1. 安全过滤器与配置散落在 `xss` / `csrf` / `jwt` / `ratelimit` / `handler` 等多个包，`SecurityConfig` 要跨包装配；
2. `security/config` 同时放真正的 `@Configuration` 和纯属性持有者（名字还混用 `*Config` / `*Properties`）；
3. `base` 根目录与 `base/util` 混放了常量、启动器、纯函数、Spring holder、Jackson 适配器、请求上下文工具；
4. review 发现的邮件双实现、`mail.enabled` 绕过、缓存命名与常量重复等问题，都不是单点 bug，而是职责边界不清的症状。

目标是把“谁依赖谁、谁装配谁”变成包的划分依据，让新增功能时能直接判断该放哪儿，并顺手消掉已确认的质量问题。

## 2. 目标 / 非目标 / 反面目标

**目标**
- `security` 按功能切片组织；`security/config` 只剩真正的 `@Configuration`。
- `base/util` 只剩无状态、无 Spring 装配的纯工具；holder / 端口 / 适配器 / Web 工具各归其位。
- 属性持有者统一命名为 `*Properties`，构造器注入，值分组用嵌套 `record`。
- 邮件只保留一条 SMTP 发送路径，`mail.enabled` 是唯一总开关。
- `CacheService` 方法名自解释；缓存常量只有一处定义。
- 更新受影响的测试断言与设计文档。

**非目标**
- 不改变任何对外 HTTP 契约、状态码、错误体。
- 不改变 JWT / OAuth2 / 验证码 / 限流的行为语义。
- 不引入新依赖，不升级 Spring Boot / Jackson 版本。
- 不把 `@ConfigurationProperties` 类改成 `@Configuration` 的内部类。

**反面目标（做了就算失败）**
- 为“整齐”大批量改类名导致 60+ 处测试直接实例化失败却未同步修改。
- 把 base 对 security 的依赖反向引入（base 不得 import 项目自己的 security 类型）。
- 保留两套 SMTP 实现并靠调用方记得选正确的那个。

## 3. 约束

- 项目分层：`base` 不得依赖 `security`；`security` 可依赖 `base`。`SecurityContextHolder` 是框架类型，不算项目层依赖。
- `PackageLayoutTest` 已强制 `handler` / `convert` / `advice` 的角色：`handler` 只能放 MyBatis `TypeHandler`；新增包不得破坏该约束。`security/handler/OAuth2LoginSuccessHandler` 是 Spring `AuthenticationSuccessHandler`，必须搬走。
- `BaseLayerBoundaryTest` 与 `MonitorLayerBoundaryTest` 硬编码了 `base/util/CurrentUserProvider.java`，移动后必须同步更新。
- 测试直接 `new JwtTokenConfig()` / `new CredentialConfig()` / `new AuthCookieConfig()` 等约 61 处。保留独立属性类可把改动限制在 import 与构造器参数，不破坏可实例化性。
- `application.yaml` 有 12 个相关属性块，**不存在**“一个配置类统管”的现状或需求。

## 4. 方案选择

### 4.1 security：选 A（功能切片）

- **A（选定）**：`security/jwt`、`security/guard`、`security/oauth2`、`security/adapter`、`security/license`；`security/config` 只放真 `@Configuration`。代价：约 60+ import 变更、多个守卫测试需改、需要本设计文档。`license` 已是干净切片，作为样板。
- B：只加 `security/filter` + `security/properties`。改动小，但只解决一半散乱，属性类与 Spring handler 仍错位。
- C：只重命名 `*Config` → `*Properties` 并改构造器注入，不移动包。最省事，但过滤器与 handler 的散乱完全没解决。

### 4.2 base：选完整版（按依赖方向拆）

- **完整版（选定）**：按第 5.3 节全量映射，拆出 `support/*`、`provider`、`web`、`consts`，`util` 只留 3 个纯函数类。
- 少动版：只挪 `CurrentUserProvider`、`DataMaskSerializer`、`ClientInfoUtil` + `ClientInfoConfig`。代价是 `util` 内仍混着 holder 与纯函数，职责一句话说不清。

## 5. 已决定的设计

### 5.1 security 功能切片

| 目标包 | 放入内容（按当前类名识别，实施前用 grep 确认路径） | 说明 |
|---|---|---|
| `security/jwt` | JWT filter、`JwtTokenConfig`（改名 `JwtProperties`） | JWT 的签发/校验与过滤链内聚 |
| `security/guard` | `xss` / `csrf` / `ratelimit` 下的过滤器、`RateLimitProperties`、`CorsProperties` | 所有“挡在 Controller 前”的 Web 防护 |
| `security/oauth2` | `OAuth2LoginSuccessHandler`（从 `security/handler` 移出）、`OAuth2UserServiceImpl`（改名为 `OAuth2UserAdapter`，实现的是 Spring 接口，本质是适配器）、`OAuth2Config`→`OAuth2Properties` | 第三方登录整条链路 |
| `security/adapter` | `QrTicketService`（当前无接口）、`RedisQrEventBroadcaster`（Redis 基础设施）、把 `CaptchaServiceImpl` 的 `QrEventSink` 职责拆出的独立实现、`CurrentUserProviderInstaller`（从 `security/config` 迁入） | 对外部机制/中间件的适配与“上层实现接到 base provider 上”的接线代码，不再混进业务 service 或 config |
| `security/license` | 现有内容保持不动 | 已是正确切片，作为样板 |
| `security/config` | 仅保留真正的 `@Configuration`（如 `SecurityConfig`） | 不再放属性持有者 |
| `security/service` | 只留业务语义服务：`EmailService`、`VerifyCodeStore`、`CaptchaService` 等 | 不含过滤器、适配器、Redis 基础设施 |

实施注意：`QrLoginConfig` 当前用 `@Autowired` 字段注入 `CorsProperties`，必须改为构造器注入。

### 5.2 属性持有者

- 独立类一律保留，不改为 `@Configuration` 内部类（约 61 处直接实例化是硬约束）。
- `JwtTokenConfig` → `JwtProperties`，`CredentialConfig` → `CredentialProperties`，`QrLoginConfig` → `QrLoginProperties`，`OAuth2Config` → `OAuth2Properties`，`AuthCookieConfig` → `AuthCookieProperties`，`LicenseConfig` → `LicenseProperties`。`InvokeInfoConfig` 特殊：拆成 `InvokeInfoProperties`（绑定字段）+ `InvokeInfoConfig`（异步配置与 Bean），见 7.1。已是 `*Properties` 的（`MailProperties`、`CorsProperties`、`RateLimitProperties`、`FileStorageProperties`、`RegisterProperties`）保持名字。
- 属性类保持可实例化（无参构造 + setter）以兼容约 61 处测试直接实例化与 setter 赋值；**构造器绑定只用于 Spring 侧装配**，测试中被 mutate 的类不强制 `@ConstructorBinding`。这是本设计的明确取舍（见第 6 节 D1）。
- 需要 `@PostConstruct` 校准的逻辑保留但只做校验/派生，不做装配；依赖其他 Bean 的逻辑移到对应切片的服务/适配器，不留在属性类里。
- 值分组用嵌套 `record`，例如 `RateLimitProperties.Limit`、`CredentialProperties.PasswordConfig`，不新建一堆顶层空壳类。
- 每个属性类的 `@ConfigurationProperties(prefix)` 保持与 `application.yaml` 一致，不改配置键。
- `FileStorageProperties`（`base/support/file`）与 `RegisterProperties`（`system/config`）本轮不改：命名已正确，构造器绑定不扩到 `system` 模块。

### 5.3 base 包划分（完整版）

| 类 | 现在 | 目标 | 理由 |
|---|---|---|---|
| `MaskUtil` | `base/util` | `base/support/mask/` | 与 `DataMaskSerializer`、`@DataMask` 同属脱敏能力；注解留在 `base/annotation` |
| `DataMaskSerializer` | `base/util` | `base/support/mask/` | Jackson `ValueSerializer`，是序列化适配器不是工具 |
| `CryptoUtil` | `base/util` | `base/support/crypto/` | 静态 holder，由 Bean 注入 `PasswordEncoder` |
| `LocaleUtil` | `base/util` | `base/support/i18n/` | 静态 holder，由 Bean 注入 `MessageSource` |
| `SensitiveMatcher` | `base/util` | `base/support/sensitive/` | Aho-Corasick DFA，有状态与构建过程，是独立算法组件 |
| `CurrentUserProvider` | `base/util` | `base/provider/` | “base 开口、上层提供”的槽位，和 `UserCountProvider` 同类；包名用 `provider` 而非 `port`/`holder`，见 6 节 D6 |
| `ClientInfoUtil` | `base/util` | `base/web/` | 依赖 `HttpServletRequest` |
| `ClientInfoConfig` | `base/config` | `base/web/` | 与 `ClientInfoUtil` 是一对（`@PostConstruct` 调 `setTrustedProxies`），必须相邻 |
| `SortValidator` | `base/util` | `base/web/` | `@Component` + `BusinessException`，是请求参数校验服务 |
| `PageUtil` | `base/util` | 留 `base/util` | 纯分页数学，只用 Spring Data 值类型 |
| `SlugUtil` | `base/util` | 留 `base/util` | 纯字符串变换 |
| `EnumUtil` | `base/util` | 留 `base/util` | 纯反射 |
| `CacheConsts`、`CharConsts` | `base` 根 | `base/consts/` | 已有 `AuthConsts`，命名统一 |
| `DatabaseInitializer` | `base` 根 | `base/config/` | 启动期基础设施，与 `StartupInfoListener` 同处 |

约束落实：`base/util` 只剩无状态纯函数；建议给 `PackageLayoutTest` 增加一条“`base/util` 不得出现 `@Component` / `@Service`”的守卫，防止再次腐化。同步更新两个 LayerBoundaryTest 的硬编码路径。

### 5.4 Review 发现与修复

#### 5.4.1 邮件双实现（重点）

现状事实：
- `base/support/mail/MailSenderProvider` 声明 `boolean send(to, subject, text)`；`JavaMailSenderProvider` 用 `ObjectProvider<JavaMailSender>` + `@Value("${mail.from:}")`，只要 `JavaMailSender` 存在就发送，**完全不检查 `mail.enabled`**，使用 `SimpleMailMessage`。
- `security/service/EmailService` 有 `sendCode` / `sendMail` / `verifyCode` / `clearCode`；`EmailServiceImpl` 自己实现 `providedSender()`：先查 `MailProperties.isEnabled()`，再取 `JavaMailSender`；`sendInternal` 用 `MimeMessageHelper` + UTF-8；`buildFrom` 有 `mail.from` → SMTP username → `no-reply@localhost` 三级回退。
- `EmailServiceImpl.sendMail` 无生产调用方，只有测试调用；真正被业务使用的是密码重置 `PasswordResetServiceImpl.java:107` 走的 `MailSenderProvider`（经由 `JavaMailSenderProvider`）。
- 结果：`mail.enabled=false` 但配了 `spring.mail.host` 时，密码重置仍能真实发信——kill switch 被绕过；两套 from 解析与两套 SMTP 发送逻辑重复。

决定：
1. **唯一 SMTP 出口 = `JavaMailSenderProvider`**。`base/support/mail` 是邮件能力的归属；把它作为 `MailSenderProvider` 的唯一实现。
2. `JavaMailSenderProvider` 注入 `MailProperties`（从 `security/config` 迁到 `base/support/mail/`），在 `send()` 里**先检查 `mailProperties.isEnabled()`**，再取 `JavaMailSender`；把 `SimpleMailMessage` 换成 `MimeMessageHelper` + UTF-8，并复用 `mail.from` → SMTP username → `no-reply@localhost` 的 from 解析。删除 `@Value("${mail.from:}")`。
3. `MailSenderProvider.send` 的 javadoc 更新为：`mail.enabled=false` 或 `spring.mail.host` 未配置时返回 `false`，不抛异常。
4. `EmailServiceImpl` 删除 `providedSender` / `sendInternal` / `buildFrom` 以及对 `JavaMailSender`、`ObjectProvider`、`MimeMessageHelper` 的直接依赖；`sendMail` 改为直接委托 `MailSenderProvider.send(...)`（security 依赖 base，方向合法）。`sendCode` 也走同一个 port，验证码的存储/校验逻辑仍留在 security。若 `sendCode` 在 port 返回 `false` 时仍需记录“已生成未发送”日志，保留该日志但不要再判断 sender。
5. 属性类 `MailProperties` 迁到 `base/support/mail/`，保持 `*Properties` 命名与构造器绑定。
6. 测试：保留并改写 `EmailService` 的 `sendMail` 测试为委托行为验证；新增/调整 `JavaMailSenderProvider` 测试覆盖 `mail.enabled=false` + 存在 `JavaMailSender` 时不发送；补密码重置路径在关闭开关时不发信的回归测试。

#### 5.4.2 CacheService 方法命名

`base/service/CacheService` 及实现中：
- `atomAdd` → `addSetMember`；`atomMembers` → `getSetMembers`
- `expire` → `setTtl`
- `increment` → `incrementAndGet`
保留重载与签名，只改名；同步改调用方与测试。

#### 5.4.3 缓存常量重复与文件分散

- `CaffeineCacheServiceImpl.java:53-55` 自己定义缓存名/TTL，改为引用 `CacheConsts.GENERAL_CACHE` / `GENERAL_TTL_CACHE`。
- `CacheConsts` 移入 `base/consts/`（见 5.3）；`CacheConfig`、`CaffeineCacheServiceImpl`、`RedisCacheServiceImpl` 统一从那里引用。
- 检查两个实现是否有各自重复的缓存名字符串，合并到常量类。

#### 5.4.4 `security/service/impl` 职责混杂

- `QrTicketService` 无接口且不是 service 语义 → 迁 `security/adapter`。
- `OAuth2UserServiceImpl` 实现 Spring `OAuth2UserService` → 更名 `OAuth2UserAdapter` 并迁 `security/oauth2`。
- `RedisQrEventBroadcaster` 是 Redis 基础设施 → 迁 `security/adapter`。
- `CaptchaServiceImpl` 同时实现 `CaptchaService` 和 `QrEventSink` → 拆出独立的 `QrEventSink` 实现迁 `security/adapter`，验证码服务只保留验证码职责；事件投递方式不变。

#### 5.4.5 未使用的 untyped `get(String)`

确认无生产调用后删除 `CacheService.get(String)` 及其实现，避免与泛型 `get(key, type)` 混淆。若仍有调用，先迁移调用方再删。

## 6. Builder check 补充决定

独立工程师评审提出 5 个会改变计划的歧义，均由本设计直接定案，不再回问：

- **D1（测试兼容性）**：属性类保留无参构造与 setter，约 61 处测试实例化/赋值方式不变；Spring 侧优先构造器装配，但不对测试中 mutate 的类强制 `@ConstructorBinding`。理由：第 3 节已把测试实例化列为硬约束，若改成全不可变 record，改动量和工作性质都会变。
- **D2（`QrLoginProperties` 与 `CorsProperties`）**：属性类不再注入其他 Bean；`isOriginAllowed` 之类的来源校验逻辑从属性类移到 `security/guard` 的独立服务，由该服务同时接收两个属性对象。理由：构造器绑定不负责 Bean 注入，混在一起会让属性类无法独立实例化。
- **D3（`QrEventSink` 拆分后的 emitter 归属）**：`qrEmitters` map 与 `subscribeQrCode` / `deliverConfirmed` 随 `QrEventSink` 实现一起迁到 `security/adapter`；`CaptchaServiceImpl` 只保留验证码职责，不再实现该接口。测试原来通过继承 `CaptchaServiceImpl` 覆盖 `createQrEmitter`，改为覆盖新适配器的同名 seam；事件投递机制与本地 fallback 行为不变。
- **D4（未显式点名的类）**：属性 holder 随消费者所属切片——`JwtProperties`、`CredentialProperties` → `security/jwt`；`QrLoginProperties`、`OAuth2Properties` → `security/oauth2`；`AuthCookieProperties`、`RateLimitProperties`、`CorsProperties` → `security/guard`；`LicenseProperties` 留在 `security/license`。真正的 `@Configuration`（`CorsConfig`、`RateLimitConfig`、`OriginCheckCsrfConfig`、`RedisQrEventConfig` 等）统一留/迁到 `security/config`；`CurrentUserProviderInstaller` 是“把上层实现装进 base provider”的适配代码，迁到 `security/adapter`，并同步更新 `BaseLayerBoundaryTest` 的硬编码路径。工具类随消费者：`XssUtil`、`RateLimiterService` → `security/guard`；`SecurityUtil` → `security/adapter`（对 Spring Security 的适配）。
- **D5（范围）**：`FileStorageProperties` 与 `RegisterProperties` 本轮不动（见 5.2），`system` 模块不纳入本次重构。
- **D6（`provider` 命名）**：`base/port` → `base/provider`；`CurrentUserProvider`、`UserCountProvider` 迁入。`MailSenderPort` → `MailSenderProvider`、`JavaMailSenderPort` → `JavaMailSenderProvider`（仍在 `base/support/mail/`）。理由：项目没有完整 hexagonal 分层，`port` 会误导；`holder` 只描述静态槽位机制且会按实现手法分组、重演 `util` 的混乱（项目已有 4 个静态 holder，应按能力分散）。`provider` 与两个 `*Provider` 类名一致，表达“base 开口、上层提供”。

## 7. 追加审计发现与处理

### 7.1 其他包（cms / system / monitor）

| 优先级 | 发现 | 决定 |
|---|---|---|
| 高 | `cms` 直接依赖 `security`：`DashboardController`、`ArticleServiceImpl`、`CommentServiceImpl`、`SensitiveServiceImpl`、`InteractionServiceImpl` 用 `SecurityUtil` / `XssUtil`；`ModuleDependencyGuardTest.java:61-67` 没有 cms 规则，这条边不可见 | `SecurityUtil` 的身份/角色读取改为 `base/provider/CurrentUserProvider`（槽位已提供 admin/authority supplier）；`XssUtil` 保留在 `security/guard`，**显式允许 cms→guard 这一条边**并把它写进 guard，避免继续隐式依赖 |
| 高 | `system/service/impl/PasswordResetServiceImpl.java:68,76,118` 用全限定名调用 `security.service.TokenService`，`ModuleDependencyGuardTest` 只扫 `import` 行，绕过了禁止边 | **去除代码中的 FQN，而不是给 guard 加 FQN 检测**：新增 `base/provider/TokenRevocationProvider`（base 开口、security 实现），`PasswordResetServiceImpl` 改调该 provider，`system` 不再引用任何 `security` 类型；`PasswordResetServiceImplTest.java:51-53` 的 `TokenService` import 同步改为 provider |
| 高 | `monitor/config/InvokeInfoConfig.java` 同时是 `@Configuration`（`@EnableAsync` + `taskExecutor` Bean）和 `@ConfigurationProperties(prefix="invoke")` | 拆成 `InvokeInfoProperties`（绑定字段）+ `InvokeInfoConfig`（异步配置与 `taskExecutor` Bean），只改名会留下混合职责；同步更新 `PropertiesValidationSpec.java:44,118-127`（注：你写的 `InvodeInfoConfig` 按 `InvokeInfoConfig` 拼写修正） |
| 中 | `system/service/impl/SystemUserCountProvider` 只是 `base/provider/UserCountProvider` 的适配器，不是业务 service | 迁到 `system/adapter/`，无测试硬编码路径，改动便宜 |
| 中 | 守卫测试硬编码路径：`PackageLayoutTest.java:55-56,75-76`、`ComponentWiringSpec.java:81-99`、`BaseLayerBoundaryTest.java:57,82,85`、`MonitorLayerBoundaryTest.java:43,68`、`ModuleDependencyGuardTest.java:59,64-67` | 全部随移动同步更新；`ModuleDependencyGuardTest` 的模块根列表要覆盖新增顶层包，避免新包逃过扫描 |
| 低 | `monitor/service/LoginEventListener` 是事件监听器（cms 同类在 `cms/event`）；`monitor/support/AuditLossMetrics` 是带 Micrometer counter 的 `@Component`；`cms/service/ArticleViewResolver` 是视图装配器 | 本轮不做，避免扩大改动面；记录在案 |

### 7.2 配置读取入口

事实：共 12 个 `@ConfigurationProperties`，全部通过 `@Component` / `@Configuration` 被组件扫描注册，没有漏注册；**没有** `@ConfigurationPropertiesScan` 或主代码 `@EnableConfigurationProperties`。另有 3 处 `@Value`、2 处 `Environment.getProperty`、7 处 `@ConditionalOnProperty`。命名混用：7 个 `*Config` vs 5 个 `*Properties`。

一个 section 多个读取入口的实锤：

| 配置 | 多个读取点 | 处理 |
|---|---|---|
| `mail.from` / `mail.enabled` | `JavaMailSenderProvider:47` 的 `@Value` vs `MailProperties:35` → `EmailServiceImpl:117,139-140` | 按 5.4.1 合并为单一入口 |
| `cors.*` | `CorsProperties:38` 绑定 + `QrLoginConfig:57-58,92` 注入 Bean + `CorsConfig` 消费 | 按 D2 把来源校验逻辑移出属性类 |
| `license` | `LicenseConfig:41`（ttl/paths）与 `LicenseValidator:54` 的 `@Value("${license.public-key:}")`，`LicenseConfig` 没有 publicKey 字段 | 把 `publicKey` 并入 `LicenseProperties`，删除 `@Value`，该 section 只留一个入口 |
| `cache.type` | 6 处 `@ConditionalOnProperty` 分布在 5 个类：`CacheConfig:74,94`、`CaffeineCacheServiceImpl:50`、`RedisCacheServiceImpl:45`、`RedisQrEventConfig:37`、`RedisQrEventBroadcaster:48` | 本轮只把 key 名收敛为常量；不合并条件逻辑（会改变 Bean 注册时序，风险大） |
| `file.storage.mode` | `FileStorageProperties:37` 与 `LocalStorageServiceImpl:47` 的条件注解 | 条件注解发生在 Bean 创建前，无法改用注入值；保留并加一致性测试 |

其他事实：
- 孤儿配置键：`application.yaml:50-51` 的 `auth.oauth2.captcha-error-times` / `captcha-expire-minutes` 没有读取方（`OAuth2Config` 只绑定 `callbackBaseUrl`）。
- 仅 Java 声明、YAML 无块：`invoke.*`、`auth.rate-limit.*`、`server.trusted-proxies`。
- `QrLoginConfig.java:57-58` 用 `@Autowired` 注入 `CorsProperties`（见 D2）。

### 7.3 已有配置但代码 hardcode / 配置无效

按严重度排序，均为“YAML 有值但 Java 不使用或重复写死”的实证：

| 严重度 | 发现 | 决定 |
|---|---|---|
| 高 | `auth.oauth2.*` 整段是死配置：`OAuth2Config.java:38-41` 只绑定 `callbackBaseUrl` 且该 Bean 从未被注入；`captcha-error-times` / `captcha-expire-minutes` 无字段，`.env.sample:30` 的 `OAUTH2_CALLBACK_URL` 也无效 | 本轮删除该无用 Bean、3 个 YAML 键与 `.env.sample` 对应行；确需绝对回调地址时再按真实需求引入 |
| 高 | 登出硬编码 `Authorization` / `Bearer `：`AuthServiceImpl.java:491-492`，而 `JwtTokenProvider.java:153-155` 正确读 `auth.jwt.header` / `token-prefix`。改配置后登出找不到 token，`revokeToken` 被跳过，token 仍有效 | 删除 `extractToken()`，`logout()`（`:255`）改为调用 `tokenProvider.extractTokenFromRequest(request)` |
| 高 | OAuth 回调路径写死在 `SecurityConfig.java:140,142`，`application-oauth.yaml:33` 的 `redirect-uri` 改了会导致回调落到 `denyAll` 链 | 本轮用共享常量 + 启动时校验 YAML 与常量一致；不引入 `ClientRegistrationRepository` |
| 中 | `GlobalExceptionHandler.java:101,107,113,119,125,137,143,149` 直接返回中文字面量，而 `i18n/messages*.properties:51-53` 已有对应 key | 改为 `LocaleUtil.getValue(...)`，补齐缺失的 6 个 key |
| 中 | `LicenseInterceptor.java:166` 的 `"系统未授权，请配置有效License"` 写死，`i18n/messages*:122` 已有 `error.license.no_license` | 改为 `LocaleUtil.getValue("error.license.no_license")` |
| 中 | `spring.sql.init.*`（dev:35 / prod:47）声明了却被忽略；`DatabaseInitializer.java:52-53` 写死两个相对路径 | 删除无效果的 YAML 键，并在 `reference/system-design.md` 写明 `DatabaseInitializer` 是唯一初始化入口 |
| 中 | profile 名 `oauth` 写死在 `SecurityConfig.java:137` 与 `OAuth2Controller.java:49`，YAML `on-profile: oauth` 改名会造成部分生效 | 视为固定契约，启动时校验活动 profile，避免静默部分失败 |
| 低 | Java 默认值与 YAML 不一致：`CorsProperties:43`、`QrLoginConfig:46`（9089 vs 3001）、`CredentialConfig:57`（5 vs 15）、`StartupInfoListener:48`（9080）、`MetricsServiceImpl:128`，`.env.sample:36` 又是第三套 origin 列表 | 把 Java 默认值改成与 shipped YAML 完全一致，并统一 `.env.sample` |
| 低 | `license.excluded-paths` 的 6 项在 `LicenseConfig:52-53` 与 `LicenseInterceptor:116-117` 各有一份 fallback | fallback 只保留在 `LicenseConfig`，`init()` 始终读它 |

明确检查过、无问题的：`license.public-key`、JWT TTL/issuer/header/prefix 的其它读取点、邮件 from 的回退链、缓存名与 TTL（无对应 YAML 键）、logback 字面量、multipart / management / server.port。

## 8. 留给实现者

设计已fixed的部分不再重新讨论；以下内容由实现计划阶段决定并在计划中写明：

- 具体每个文件的新增/删除顺序与编译可通过的中间状态（建议自底向上：先 base 常量与 support，再 security 切片）。
- import 批量修改方式（IDE 重构 vs 脚本）与验证命令（`mvn test` 范围、是否有模块构建顺序）。
- 重命名 `*Properties` 的兼容策略：是否保留临时废弃别名。默认不保留，直接全量改。
- `reference/system-design.md` 的更新时机与校验方式。
- 是否需要在 `PackageLayoutTest` 中加入 5.3 建议的新守卫规则（默认加入）。
