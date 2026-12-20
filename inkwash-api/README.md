# Inkwash API

<p align="center">
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/spring%20boot-4.1.2-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot 4.1.2"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Java-25-orange?style=flat-square&logo=openjdk&logoColor=white" alt="Java 25"/></a>
  <a href="#"><img src="https://img.shields.io/badge/MyBatis-%E2%9C%93-blue?style=flat-square" alt="MyBatis"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/H2%20%7C%20MySQL%208-%E2%9C%93-blueviolet?style=flat-square" alt="Databases"/></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-informational?style=flat-square" alt="License GPL-3.0"/></a>
</p>

English · [中文](README.zh-CN.md)

`inkwash-api` is the backend of **Inkwash**, an ink-wash styled content management system: a single-deployable multi-module Spring Boot 4 service that provides all REST APIs — user permissions, content management, audit/monitoring, and offline commercial licensing. The two frontend SPAs (admin + web) live in [`inkwash-site`](../inkwash-site/README.md).

## Tech Stack

| Category | Components | Version / notes |
| --- | --- | --- |
| Framework | Spring Boot | 4.1.2 |
| Language | Java | 25 |
| ORM | MyBatis | Annotation SQL, both schemas fully hand-written |
| JSON | Jackson 3 (`tools.jackson`) |  |
| Security | Spring Security + JJWT | HS384, method-level authorization |
| Database | MySQL 8 | Production; H2 in-memory database (development and testing) |
| Cache | Redis | Production (sessions / permission cache / token blacklist); Caffeine in development |
| Testing | JUnit 5 + Mockito + Spring Boot Test | 900+ test cases |
| Build | Maven Wrapper (mvnw) + Spring REST Docs | Docs and tests in one pipeline |

## Features

- **Roles and permissions**: a five-level model of users / user groups (tree) / roles / permissions / menus; the permission string `module:resource:action` drives both method annotations and menu buttons.
- **Multiple login methods**: password + CAPTCHA + consecutive-failure lockout; SMS codes, on-device QR login, GitHub OAuth2 (opt-in via the `oauth` profile, [see below](#environment-configuration)).
- **Token security**: a JWT-based dual-token scheme over HttpOnly Cookies; refresh tokens rotate automatically by `jti + family` with replay detection; access tokens can be revoked immediately via the blacklist.
- **Offline commercial licensing**: the RSA-signed `license.dat` verifies signature, machine fingerprint, and the user quota at startup; `inkwash-cmd` issues it offline, with the public key deployed in configuration.
- **Content platform**: articles with categories and tags, threaded comments, likes/favorites/shares, sensitive-word filtering, a full review-to-publish workflow, and public-area interaction statistics.
- **Monitoring and auditing**: login trails, operation journals (module, URL, parameters and duration recorded automatically), JVM/system metrics exposure.
- **Internationalization**: bilingual zh/en copy with backend error key mapping (RFC 7807 problem details + i18n).
- **Out of the box**: the `dev` mode has zero external dependencies (H2 in-memory database + Caffeine local cache) — clone and run; production upgrades smoothly to MySQL 8 / Redis.

## Module Structure

A single Maven project partitioned by business domain, with inter-module dependency direction constrained by architecture guard tests.
The five "modules" below are Java packages under `top.ruilink.inkwash`, decoupled through interfaces:
if you want to build features beyond CMS, keep `base` + `security` + `system` + `monitor` and simply delete `cms`.

| Module | Responsibilities |
| --- | --- |
| `base` | Common entities, enums, exceptions, utilities, global exception handling, cache wrappers, file uploads, architecture guard tests |
| `security` | JWT authentication, multi-strategy login (multiple methods + token rotation), permission adapters, XSS protection, SMTP mail, license verification |
| `system` | Users, accounts, user groups, roles, permissions, menus, notifications, plus identity management built on method-level `@PreAuthorize` |
| `monitor` | Login auditing, operation auditing, system metrics, health checks, license status |
| `cms` | Articles, categories, tags, comments, interactions, sensitive-word filtering, a role-based workflow (author / editor / administrator) |

## Requirements

- JDK 25+
- Maven 3.9+ (or use the bundled `./mvnw` / `.\mvnw.cmd` wrapper scripts)

Dev mode needs only the H2 in-memory database + Caffeine cache — no MySQL, no Redis.

## Environment Configuration

This README lists only high-frequency items; the full list is in the `application*.yaml` comments.

| Environment variable | Description | Example |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | Activate profiles: `dev` (default, zero-dependency development) / `prod` / `oauth`; comma-combinable | `prod,oauth` |
| `AUTH_JWT_SECRET` | JWT signing key, **must be set in production** (≥ 48 bytes, HS384) | a strong random key |
| `MYSQL_URL` / `MYSQL_USERNAME` / `MYSQL_PASSWORD` | Production database connection | `jdbc:mysql://host:3306/inkwash…` |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | Production Redis connection | `redis.internal` |
| `AUTH_COOKIE_SECURE` | Defaults to `true` in production (Cookie Secure is hard-enabled) | `false` (intranet debugging only) |
| `CORS_ALLOWED_ORIGINS` | CORS + CSRF Origin whitelist (comma-separated) | `https://a.com,https://b.com` |
| `QR_LOGIN_WEB_URL` | QR-code login callback page | `https://host.example/qr-login` |
| `LICENSE_PUBLIC_KEY` | License RSA public key (Base64, overrides the built-in default) | see the `inkwash-cmd` issuing notes |
| `OAUTH2_GITHUB_CLIENT_ID` / `OAUTH2_GITHUB_CLIENT_SECRET` | Enables GitHub login only under the `oauth` profile (optional — unset means not enabled, entry never hidden) | GitHub OAuth App |
| SMTP (`spring.mail.*`) | Production mail delivery; credentials via environment variables such as `${SMTP_PASSWORD}` | see the `application-prod.yaml` comments |

Production runs MySQL 8 only. The H2 development database runs in `MODE=MySQL` and `SchemaParityTest` keeps both schemas aligned.

## Running — Dev Mode (H2 In-Memory Database)

```bash
cd inkwash-api
./mvnw spring-boot:run        # Windows: .\mvnw.cmd spring-boot:run
```

- The default configuration is `dev`: an in-memory H2 database, with table structures and seed data applied from `database/` at startup.
- API base: `http://localhost:9080`
- H2 console: `http://localhost:9080/h2-console`
- Actuator: `http://localhost:9080/actuator/health` and `http://localhost:9080/actuator/info`

## Running — Production Mode (MySQL)

```bash
cd inkwash-api
./mvnw clean package -DskipTests
java -jar target/inkwash-0.5.3.jar --spring.profiles.active=prod
```

## Database Initialization

| Script | Purpose |
| --- | --- |
| [`database/h2-schema.sql`](database/h2-schema.sql) | Development/testing H2 in-memory schema |
| [`database/mysql-schema.sql`](database/mysql-schema.sql) | Production MySQL 8 schema (tables + indexes) |
| [`database/init-data.sql`](database/init-data.sql) | Initial roles, permissions, menus, and built-in accounts |

The database **uses no foreign keys** (consistency is maintained by the application layer);

in the `dev` configuration, `base/DatabaseInitializer.java` runs at startup and applies
`database/h2-schema.sql` then `database/init-data.sql`. The production configuration sets `spring.sql.init.mode: never`,
so you import them yourself:

```bash
mysql -u root -p inkwash < database/mysql-schema.sql
mysql -u root -p inkwash < database/init-data.sql
# optional demo data
mysql -u root -p inkwash < database/demo-data.sql
```

The 24 tables fall into four schema groups: `sys_*` (RBAC, notifications, preferences), `mon_*` (login records, operation journals),
`media_file`, and `cms_*` (articles, categories/tags, comments, interactions, sensitive words).

What `init-data.sql` seeds:

- Roles: `ROLE_SYSTEM`, `ROLE_ADMIN`, `ROLE_EDITOR`, `ROLE_USER` (92 permissions in total)
- User groups: `Systems`, `Admins`, `Editors`, `Users`
- Accounts: `admin` and `system`, both with the password `Super99*`

> **Security notice:** these are public, development-only defaults — before any production use, **change the passwords on first login**. In `prod`, `ProdStartupGuard` refuses to start if `MYSQL_URL` disables TLS (`useSSL=false`).

## Testing and Release

```bash
# Full test suite (includes database schema parity checks, architecture guards, permission seed validation)
./mvnw test

# Build the executable JAR
./mvnw clean package
```

Test sources (JUnit 5 + Mockito, with H2-MySQL-mode `@MybatisTest` slices,
plus `*Spec` integration tests and GreenMail for the mail path). No Testcontainers or Docker required.

## Documentation

- [System design document](../reference/system-design.md) — normative design baseline (module division, dependency rules, runtime views, architecture decisions)
- [Contribution guide](../CONTRIBUTING.md) — branches, commits, code style, design constraints (the documentation version is normative)
- Frontend project: [`inkwash-site/README.md`](../inkwash-site/README.md)
- Offline issuing tool: [`inkwash-cmd/README.md`](../inkwash-cmd/README.md)
- Project overview: [`../README.md`](../README.md)

## License

This project is released under [GPL-3.0](../LICENSE). For commercial use, contact the author for licensing at
different tiers (see the commercial license notes in the root README).
