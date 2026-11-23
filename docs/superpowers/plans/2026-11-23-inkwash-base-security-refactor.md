# Inkwash base/security 包结构与代码质量重构 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 按 `base`/`security` 重构设计重排包结构、统一属性类命名，并修掉邮件双实现、缓存命名、配置 hardcode 等已确认问题。

**Architecture:** 自底向上改：先 base 的常量/support/provider 与邮件出口，再缓存与属性类，再 security 功能切片，最后跨模块边界与配置 hardcode。每步保持可编译、可测试；包移动用 IDE 重构同步 import，禁止手改包名字符串遗漏引用。

**Tech Stack:** Spring Boot 4、Java、Jackson 3、MyBatis、Maven（无根 pom，模块 `inkwash-api`）、JUnit。

**Spec:** `docs/superpowers/specs/2026-11-23-inkwash-base-security-refactor-design.md`（含 5–8 节全部已定案决定）

## Global Constraints

- `base` 不得 import 项目自己的 `security` 类型；`security` 可依赖 `base`。
- 属性类保留无参构造 + setter，约 61 处测试直接实例化不得破坏；不改为 `@Configuration` 内部类。
- `@ConfigurationProperties(prefix)` 与 YAML 键不变（除 7.3 明确删掉的死配置）。
- 不改对外 HTTP 契约、状态码、错误体语义；不新增依赖。
- `handler` 包只放 MyBatis `TypeHandler`；`convert`、`advice` 角色由 `PackageLayoutTest` 守卫。
- 所有硬编码路径的守卫测试必须随文件移动同步更新，不允许删断言。
- 命令统一用 `mvn -f inkwash-api/pom.xml ...`（仓库无根 pom）。

## Review Focus

- 改 `auth.jwt.header` / `token-prefix` 后登出仍能撤销 token → Task 9 的 logout 提取测试。
- `mail.enabled=false` 但 `spring.mail.*` 存在时绝不真实发信 → Task 3 的 kill-switch 测试。
- 改 OAuth `redirect-uri` 或 profile 名时启动失败而非静默 403 → Task 9 的启动校验测试。
- 改 i18n properties 后异常消息随 locale 变化 → Task 9 的 LocaleUtil 测试。
- 删掉 YAML 键后 Java 默认值与 shipped YAML 一致 → Task 10 的默认值一致性测试。

---

### Task 1: base 目录重排（常量、util 收窄、support 切片）

**Files:**
- Move: `base/CacheConsts.java`, `base/CharConsts.java` → `base/consts/`
- Move: `base/DatabaseInitializer.java` → `base/config/`
- Move: `base/util/MaskUtil.java`, `DataMaskSerializer.java` → `base/support/mask/`
- Move: `base/util/CryptoUtil.java` → `base/support/crypto/`
- Move: `base/util/LocaleUtil.java` → `base/support/i18n/`
- Move: `base/util/SensitiveMatcher.java` → `base/support/sensitive/`
- Move: `base/util/SortValidator.java`, `ClientInfoUtil.java` → `base/web/`
- Move: `base/config/ClientInfoConfig.java` → `base/web/`
- Keep in `base/util/`: `PageUtil`, `SlugUtil`, `EnumUtil`
- Modify: all callers in `cms/**`, `system/**`, `monitor/**`, `security/**`
- Test: `base/PackageLayoutTest.java`, `base/domain/BaseLayerBoundaryTest.java`, `base/domain/MonitorLayerBoundaryTest.java`

**Interfaces:**
- Produces: `base/web/ClientInfoUtil`, `base/web/SortValidator`, `base/support/*` 的原有 public 静态方法签名（不变）。

- [ ] **Step 1: 写一个守卫测试断言 `base/util` 只含无状态纯函数，且上述目标文件存在**

在 `base/PackageLayoutTest.java` 增加断言：`base/util` 目录下文件集合恰为 `PageUtil.java`、`SlugUtil.java`、`EnumUtil.java`；目标路径文件存在。

- [ ] **Step 2: 运行该测试确认失败**

Run: `mvn -f inkwash-api/pom.xml -Dtest=PackageLayoutTest test`
Expected: FAIL（文件尚未移动）

- [ ] **Step 3: 用 IDE 重构/脚本移动文件并同步全部 import**

逐个 `git mv` 上表文件，改 `package` 声明，批量更新所有 import（含 `base/config/ClientInfoConfig` 与 `ClientInfoUtil` 的成对移动）。不改任何方法体。

- [ ] **Step 4: 更新守卫测试的硬编码路径**

`BaseLayerBoundaryTest.java:57,82,85`、`MonitorLayerBoundaryTest.java:43,68` 中旧的 `base/util/CurrentUserProvider.java` 暂改为下个任务的目标 `base/provider/CurrentUserProvider.java`（本任务结束前测试可先失败于该文件不存在，Step 6 后通过）。

- [ ] **Step 5: 全量编译与测试**

Run: `mvn -f inkwash-api/pom.xml test`
Expected: PASS（除 provider 路径断言，随 Task 2 完成）

- [ ] **Step 6: Commit**

`git add -A && git commit -m "refactor(base): split util into support/web/consts"`

### Task 2: provider 包、令牌吊销 provider 与 installer 归位

**Files:**
- Move: `base/port/UserCountProvider.java` → `base/provider/`
- Move: `base/util/CurrentUserProvider.java` → `base/provider/`（若 Task 1 尚未移，则直接移入）
- Create: `base/provider/TokenRevocationProvider.java`
- Create: `security/adapter/SecurityTokenRevocationProvider.java`（implements 上面的接口，委托现有 `TokenService.revokeToken`）
- Move: `security/config/CurrentUserProviderInstaller.java` → `security/adapter/`
- Move: `system/service/impl/SystemUserCountProvider.java` → `system/adapter/`
- Modify: `system/service/impl/PasswordResetServiceImpl.java:68,76,118`（去 FQN）
- Test: `PasswordResetServiceImplTest.java:51-53`, `BaseLayerBoundaryTest.java`, `MonitorLayerBoundaryTest.java`

**Interfaces:**
- Consumes: `security.service.TokenService.revokeToken(String)`（现有签名）
- Produces: `base.provider.TokenRevocationProvider.revoke(String token): void`；`base.provider.CurrentUserProvider.install(...)` 既有静态槽位不变。

- [ ] **Step 1: 写失败测试：PasswordResetServiceImpl 不得引用任何 security 类型，且吊销委托给 TokenRevocationProvider**

在 `PasswordResetServiceImplTest` 中用 `@MockitoBean TokenRevocationProvider`，断言重置成功后调用 `revoke(anyString())`；同时用源码扫描断言 `PasswordResetServiceImpl.java` 不含 `top.ruilink.inkwash.security` 字符串。

- [ ] **Step 2: 运行确认失败**

Run: `mvn -f inkwash-api/pom.xml -Dtest=PasswordResetServiceImplTest test`
Expected: FAIL（接口不存在）

- [ ] **Step 3: 建接口与适配器，改调用点**

按 Interfaces 实现；删除三处 FQN，改为构造器注入 `TokenRevocationProvider`；移动 installer 与 `SystemUserCountProvider`；测试 import 同步改。

- [ ] **Step 4: 更新两个 LayerBoundaryTest 的 provider / installer 路径断言**

- [ ] **Step 5: 全量测试**

Run: `mvn -f inkwash-api/pom.xml test`
Expected: PASS

- [ ] **Step 6: Commit**

`git add -A && git commit -m "refactor: introduce base provider seam and remove security FQN"`

### Task 3: 邮件单一出口与 mail.enabled kill switch

**Files:**
- Move: `security/config/MailProperties.java` → `base/support/mail/MailProperties.java`
- Modify: `base/support/mail/MailSenderProvider.java`（javadoc）、`base/support/mail/JavaMailSenderProvider.java`
- Modify: `security/service/impl/EmailServiceImpl.java`（删除 `providedSender`/`sendInternal`/`buildFrom` 及 SMTP 依赖）
- Test: `EmailServiceImpl` 现有测试、`JavaMailSenderProvider` 测试、`PasswordResetServiceImplTest`

**Interfaces:**
- Consumes: `MailProperties.isEnabled()`, `getFrom()`
- Produces: `MailSenderProvider.send(String to, String subject, String text): boolean`，`mail.enabled=false` 或 sender 缺失时返回 `false`。

- [ ] **Step 1: 写失败测试：`mail.enabled=false` 但 `JavaMailSender` Bean 存在时不发送**

在 `JavaMailSenderProvider` 测试中构造 `new MailProperties()` 并 `setEnabled(false)`，注入 mock `ObjectProvider<JavaMailSender>` 返回一个 mock sender，断言 `send(...)` 返回 `false` 且 `verify(sender, never()).send(...)`。

- [ ] **Step 2: 运行确认失败**

Run: `mvn -f inkwash-api/pom.xml -Dtest=JavaMailSenderProviderTest test`
Expected: FAIL（当前实现未检查开关）

- [ ] **Step 3: 实现唯一 SMTP 出口**

`JavaMailSenderProvider` 构造器改收 `MailProperties`，`send()` 先检查 `isEnabled()`；把 `SimpleMailMessage` 换成 `MimeMessageHelper` + UTF-8；from 解析改为 `mail.from` → `JavaMailSenderImpl.username` → `no-reply@localhost`；删 `@Value`。

- [ ] **Step 4: 让 EmailServiceImpl 委托**

`sendMail` 直接 `return mailSenderProvider.send(to, subject, text)`；`sendCode` 同样走 provider；删除 `ObjectProvider<JavaMailSender>` 等依赖与私有方法；更新现有 `sendMail` 测试为委托验证。

- [ ] **Step 5: 补密码重置回归测试**

断言 `mail.enabled=false` 时 `PasswordResetServiceImpl` 不发信（走 provider 返回 false）。

- [ ] **Step 6: 全量测试并 Commit**

Run: `mvn -f inkwash-api/pom.xml test`
`git add -A && git commit -m "fix(mail): single SMTP exit and honor mail.enabled"`

### Task 4: CacheService 命名与常量去重

**Files:**
- Modify: `base/service/CacheService.java`, `base/service/impl/CaffeineCacheServiceImpl.java`, `base/service/impl/RedisCacheServiceImpl.java`
- Modify: `base/consts/CacheConsts.java`（Task 1 已移动）
- Test: 现有 CacheService 相关测试

**Interfaces:**
- Produces: `addSetMember`, `getSetMembers`, `setTtl`, `incrementAndGet`；删除无参 `get(String)`（确认无调用后）。

- [ ] **Step 1: 重命名方法并同步调用方**

按 Interfaces 全量改名，保留参数/返回类型；`CaffeineCacheServiceImpl.java:53-55` 的本地常量替换为 `CacheConsts.GENERAL_CACHE` / `GENERAL_TTL_CACHE`。

- [ ] **Step 2: 写测试断言两个实现使用同一缓存名与 TTL**

Run: `mvn -f inkwash-api/pom.xml -Dtest='*Cache*' test`
Expected: PASS

- [ ] **Step 3: Commit**

`git add -A && git commit -m "refactor(cache): clarify method names and dedupe constants"`

### Task 5: 属性类统一命名与 binding 形态

**Files:**
- Rename in place（跨包按 D4 归位）：`JwtTokenConfig`→`security/jwt/JwtProperties`；`CredentialConfig`→`security/jwt/CredentialProperties`；`QrLoginConfig`→`security/oauth2/QrLoginProperties`；`OAuth2Config`→`security/oauth2/OAuth2Properties`；`AuthCookieConfig`→`security/guard/AuthCookieProperties`；`LicenseConfig`→`security/license/LicenseProperties`；`RateLimitProperties`→`security/guard/`；`CorsProperties`→`security/guard/`
- Modify: `QrLoginProperties`（移除 `@Autowired CorsProperties` 与 `isOriginAllowed`，见 Task 6）
- Test: `PropertiesBindingSpec`, `PropertiesValidationSpec`, 所有直接实例化的测试

**Interfaces:**
- Produces: 全部 `*Properties` 类保留无参构造与 setter；`prefix` 不变。

- [ ] **Step 1: 批量重命名并同步所有 import 与 new 表达式**

注意约 61 处测试直接实例化；不改断言逻辑。

- [ ] **Step 2: 运行属性相关测试**

Run: `mvn -f inkwash-api/pom.xml -Dtest='Properties*' test`
Expected: PASS

- [ ] **Step 3: Commit**

`git add -A && git commit -m "refactor(config): rename property holders to *Properties"`

### Task 6: security 功能切片与 QrEventSink 拆分

**Files:**
- Move: JWT filter 等 → `security/jwt/`；xss/csrf/ratelimit 过滤器 → `security/guard/`；`OAuth2LoginSuccessHandler`, `OAuth2UserServiceImpl`→`OAuth2UserAdapter` → `security/oauth2/`；`QrTicketService`, `RedisQrEventBroadcaster`, 新 `QrEventSink` 实现 → `security/adapter/`
- Create: `security/guard/OriginCheckService.java`（接收 `QrLoginProperties` + `CorsProperties`，承载 `isOriginAllowed`）
- Modify: `CaptchaServiceImpl`（不再 implements `QrEventSink`，职责只留验证码）
- Move: 真正的 `@Configuration`（`CorsConfig`, `RateLimitConfig`, `OriginCheckCsrfConfig`, `RedisQrEventConfig`）→ `security/config/`
- Test: 相关 handler/filter/SSE 测试

**Interfaces:**
- Consumes: Task 5 的两个 `*Properties`
- Produces: `security.guard.OriginCheckService.isOriginAllowed(String): boolean`；`security.adapter.QrEventSink` 的 emitter map 与 `subscribeQrCode` / `deliverConfirmed`（测试通过新适配器的 `createQrEmitter` seam 覆盖）。

- [ ] **Step 1: 迁移文件与 import，保持行为不变**

按上表 git mv；`QrLoginProperties` 删除 Bean 注入与来源校验方法。

- [ ] **Step 2: 写测试锁定来源校验与 SSE 投递行为**

断言 `OriginCheckService` 对 `allowed-origins` 内外来源的判定与原 `QrLoginConfig.isOriginAllowed` 一致；SSE 测试改为覆盖新适配器 seam，断言确认事件仍投递到同一 emitter。

- [ ] **Step 3: 全量测试并 Commit**

Run: `mvn -f inkwash-api/pom.xml test`
`git add -A && git commit -m "refactor(security): feature slices and split qr event sink"`

### Task 7: monitor 配置拆分与 cms 边界

**Files:**
- Modify: `monitor/config/InvokeInfoConfig.java` → 拆为 `InvokeInfoProperties` + `InvokeInfoConfig`
- Modify: `cms/api/DashboardController.java`, `cms/service/impl/{ArticleServiceImpl,CommentServiceImpl,SensitiveServiceImpl,InteractionServiceImpl}.java`：`SecurityUtil` 身份读取改 `base/provider/CurrentUserProvider`
- Modify: `cms/service/impl/ArticleServiceImpl.java:494` `getCurrentUsername()` 所需 supplier 在 `CurrentUserProviderInstaller` 中补装
- Modify: `base/domain/ModuleDependencyGuardTest.java`（加 cms 规则，显式允许 cms→security.guard 的 XssUtil 依赖）
- Test: `PropertiesValidationSpec.java:44,118-127`, `ComponentWiringSpec.java:81-99`

**Interfaces:**
- Produces: `monitor.config.InvokeInfoProperties`（prefix `invoke` 绑定字段）；`monitor.config.InvokeInfoConfig`（`@EnableAsync` + `taskExecutor` Bean）；`CurrentUserProvider.getCurrentUsername()` 可用。

- [ ] **Step 1: 写失败测试断言 `taskExecutor` Bean 与属性绑定分离**

在 `PropertiesValidationSpec` 中断言 `InvokeInfoProperties` 带 `@ConfigurationProperties("invoke")` 且不含 `@Bean` 方法，`InvokeInfoConfig` 含 `@EnableAsync` 与 `taskExecutor` Bean。

- [ ] **Step 2: 运行确认失败并根据 Interfaces 拆分**

Run: `mvn -f inkwash-api/pom.xml -Dtest=PropertiesValidationSpec test`

- [ ] **Step 3: 改 cms 身份读取并补 supplier**

- [ ] **Step 4: 全量测试并 Commit**

Run: `mvn -f inkwash-api/pom.xml test`
`git add -A && git commit -m "refactor: split invoke config and fix cms layer boundary"`

### Task 8: 配置多入口收敛

**Files:**
- Modify: `security/license/LicenseProperties.java`（加 `publicKey` 字段）、`LicenseValidator.java:54`（删 `@Value`）、`LicenseInterceptor.java:166`（改 `LocaleUtil.getValue`）
- Modify: `base/config/CacheConfig.java` 等 5 类（cache.type key 常量化）；`LocalStorageServiceImpl` 条件注解与 `FileStorageProperties` 一致性测试
- Modify: `application.yaml:50-51`、`.env.sample:30`（删死配置）
- Test: `PropertiesValidationSpec.java:149-162`, 新增一致性测试

**Interfaces:**
- Produces: `license` section 单入口 `LicenseProperties`；死配置键全部移除。

- [ ] **Step 1: 写失败测试：LicenseProperties 绑定 publicKey 且 LicenseValidator 无 @Value**

- [ ] **Step 2: 运行确认失败**

Run: `mvn -f inkwash-api/pom.xml -Dtest=PropertiesValidationSpec test`

- [ ] **Step 3: 实现单入口、删死配置、补一致性测试**

- [ ] **Step 4: 全量测试并 Commit**

### Task 9: hardcode 行为修复（安全与 i18n）

**Files:**
- Modify: `security/service/impl/AuthServiceImpl.java:255,491-492`（用 `JwtTokenProvider.extractTokenFromRequest`）
- Modify: `security/config/SecurityConfig.java:137,140,142`（OAuth 回调常量 + 启动校验）
- Modify: `base/advice/GlobalExceptionHandler.java:101-149`、`security/license/LicenseInterceptor.java:166`（LocaleUtil）
- Modify: `base/DatabaseInitializer.java`、`application-dev.yaml:35`、`application-prod.yaml:47`（删无效 `spring.sql.init.*`）
- Test: 各对应单元测试

**Interfaces:**
- Consumes: `JwtTokenProvider.extractTokenFromRequest(HttpServletRequest): String`
- Produces: 无新接口。

- [ ] **Step 1: 写失败测试：改 header/prefix 配置后 logout 仍撤销 token**

用 `@TestPropertySource(properties={"auth.jwt.header=X-Token","auth.jwt.token-prefix=Token "})`，构造对应请求头，断言 `verify(tokenService).revokeToken(...)`。

- [ ] **Step 2: 运行确认失败**

Run: `mvn -f inkwash-api/pom.xml -Dtest=AuthServiceTest test`
Expected: FAIL

- [ ] **Step 3: 修 logout 提取、OAuth 回调校验、i18n 替换、无效配置删除**

- [ ] **Step 4: 全量测试并 Commit**

### Task 10: 默认值对齐、文档更新与收尾

**Files:**
- Modify: `CorsProperties:43`, `QrLoginProperties:46`（原 QrLoginConfig）, `CredentialProperties:57`, `StartupInfoListener:48`, `MetricsServiceImpl:128`, `.env.sample:36`, `reference/system-design.md`
- Test: 新增默认值一致性测试

**Interfaces:** 无。

- [ ] **Step 1: 写测试断言 Java 默认值与 application.yaml 中对应值逐字一致**

- [ ] **Step 2: 运行确认失败并对齐**

Run: `mvn -f inkwash-api/pom.xml -Dtest=ConfigDefaultsAlignmentTest test`

- [ ] **Step 3: 更新 `reference/system-design.md` 的包角色、邮件单一出口、`DatabaseInitializer` 唯一初始化入口**

- [ ] **Step 4: 全量测试并 Commit**

Run: `mvn -f inkwash-api/pom.xml test`
`git add -A && git commit -m "docs: align defaults and update system design"`

## Self-Review

- 设计 5.1–5.4、6 节 D1–D6、7.1–7.3 的要求均已落到 Task 1–10。
- Review Focus 五条分别由 Task 9（logout、OAuth、i18n）、Task 3（mail）、Task 10（默认值）的测试覆盖。
- 类型一致性：`MailSenderProvider`、`TokenRevocationProvider`、`OriginCheckService`、`InvokeInfoProperties` 在产生任务与使用任务中名称一致。
- 的比例：计划描述决策与验证点，不抄写实现；详细签名以 Interfaces 块为准。
