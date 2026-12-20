<div align="center">

# Inkwash

**A batteries-included modular monolith with a pluggable CMS module, complete permission management, and offline licensing**

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-informational?style=flat-square)](LICENSE)
[![Spring Boot 4.1](https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F?style=flat-square&logo=springboot&logoColor=white)]()
[![Java 25](https://img.shields.io/badge/Java-25-orange?style=flat-square&logo=openjdk&logoColor=white)]()
[![Vue 3](https://img.shields.io/badge/Vue-3.x-4FC08D?style=flat-square&logo=vuedotjs&logoColor=white)]()
[![pnpm 9](https://img.shields.io/badge/pnpm-9-F69220?style=flat-square&logo=pnpm&logoColor=white)]()
[![Node ≥22.12](https://img.shields.io/badge/Node-%E2%89%A522.12-339933?style=flat-square&logo=nodedotjs&logoColor=white)]()
[![Commercial support](https://img.shields.io/badge/commercial-support_available-dorange?style=flat-square)](COMMERCIAL-LICENSE.md)
[![PRs welcome](https://img.shields.io/badge/PRs-welcome-brightgreen?style=flat-square)](CONTRIBUTING.md)

</div>

English · [中文](README.zh-CN.md)

> **Inkwash** is an open source content management system built for **self-hosting on private servers**:
> the backend is a Spring Boot 4 modular monolith serving all REST APIs, the frontend is two Vue 3 SPAs
> ("web portal + admin console"), and an **offline commercial licensing CLI** rounds out the software delivery loop.
>
> - 🖋 Building your own blog / portfolio / team site? Open the frontend and you have a content portal, with content review and interaction management in the back office;
> - 🏢 Doing secondary development or a commercial delivery? RBAC permissions go down to individual buttons, and the code is cleanly partitioned by business domain (`base / security / system / monitor / cms`);
> - 💿 Issuing licenses for a commercial edition? `inkwash-cmd` generates an RSA-signed license file offline, bound to machine fingerprints and user quotas, with no online service involved at any point.

## What It Can Do

**Content and Interaction**

- 🖋 Markdown article writing with in-editor preview, categories / tags, review-and-publish workflow;
- 💬 Threaded comments (nested replies), likes / favorites / shares, sensitive-word filtering;
- 🌏 Internationalization: frontend copy and backend error messages share one i18n system (zh-CN / en switchable).

**Permissions and Security**

- 🧭 Fine-grained permission model: user groups (tree inheritance) / roles / permissions / menus — the permission string `module:resource:action` drives both backend method annotations and frontend button visibility;
- 🔐 Multiple login methods: password + CAPTCHA + lockout after consecutive failures, SMS codes, QR-code login, GitHub OAuth2 (optional profile — not configured, not enabled);
- 🛡 A modern token setup: JWTs stored in HttpOnly Cookies, refresh tokens rotate automatically with replay detection, access tokens can be revoked immediately;
- 📊 Auditing out of the box: login trails, operation journals that automatically record module / URL / duration, JVM and system metrics, Actuator health checks.

**Delivery and Operations**

- 💿 Offline commercial licensing: the RSA-signed `license.dat` verifies signature, machine fingerprint binding, **expiration date**, and the user quota;
- 🗄 One-switch dual database: zero-dependency H2 in-memory database for development / testing, MySQL 8 for production, with the two schemas guarded by a parity test;
- 🧩 Modular monolith architecture: one JAR starts the full service; `base / security / system / monitor / cms` have clearly divided responsibilities and the dependency direction is locked by architecture guard tests — simple, yet evolvable by domain;
- 🧪 Engineered foundation: 900+ backend tests, frontend unit tests, shared package via pnpm monorepo.

## Architecture Overview

![Architecture overview](reference/diagrams/architecture.png)

## Up and Running in Three Steps

**Environment**: JDK 25, Node.js ≥ 22.12 + pnpm 9 (`corepack enable` turns it on), no MySQL / Redis needed.

```bash
# 1. Clone the code
git clone https://github.com/rui-link/inkwash.git
cd inkwash

# 2. Start the backend (dev mode uses the H2 in-memory database + Caffeine automatically, zero external dependencies)
cd inkwash-api
./mvnw spring-boot:run

# Once started: API at http://localhost:9080 · Swagger UI at /swagger-ui.html · OpenAPI JSON at /v3/api-docs · H2 console at /h2-console · Actuator health at /actuator/health

# 3. Start the frontend (automatically proxies /api and /uploads to port 9080)
cd ../inkwash-site
pnpm install
pnpm dev:web                    # Web portal → http://localhost:9089
# In another terminal
pnpm dev:admin                  # Admin console → http://localhost:9090
```

> **Built-in accounts**: the dev database ships with two users, `system` and `admin` (see [`database/init-data.sql`](inkwash-api/database/init-data.sql)). The default passwords exist for instant out-of-the-box use — **make sure the password has been changed** before going live.
>
> | User | Password |
> |---|---|
> | `admin` | `Super99*` |
> | `system` | `Super99*` |

For application configuration (MySQL + Redis, environment variables, license public key injection) see [`inkwash-api`](inkwash-api/README.md#environment-configuration). For container deployment, continue below.

## Docker Deployment (Production)

`compose.yaml` only orchestrates runtime: it has no `build` sections and expects the four images to exist already. Build artifacts on the host/CI first, then build minimal images that run as the non-root `player` user (UID/GID 10001).

### 1. Prerequisites

- JDK 25, Node.js ≥ 22.12 + pnpm 9, Docker Engine 24+, Docker Compose v2.24+ (`env_file.required`).
- External MySQL 8 and Redis reachable **from inside the containers**. A container's `localhost` is itself; use `host.docker.internal` or a real service hostname in `.env`.
- Environment file:

  ```bash
  cp inkwash-api/.env.sample inkwash-api/.env
  ```

  Fill at least `MYSQL_URL` / `MYSQL_USERNAME` / `MYSQL_PASSWORD`, `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD`, `AUTH_JWT_SECRET` (`openssl rand -base64 48`, ≥ 48 bytes), and `LICENSE_PUBLIC_KEY`. `MYSQL_URL` is **required** (no default) and must enable TLS (e.g. `useSSL=true&sslMode=VERIFY_CA`); `ProdStartupGuard` rejects URLs containing `useSSL=false`. For plain-HTTP local testing also set `AUTH_COOKIE_SECURE=false`. `inkwash-api/.env` is git-ignored — never commit it.

### 2. Build artifacts (outside Docker)

```bash
# Backend → inkwash-api/target/inkwash-0.5.3.jar
cd inkwash-api && ./mvnw -B -ntp -Pprod -DskipTests clean package && cd ..

# Frontend → inkwash-site/packages/{web,admin}/dist
cd inkwash-site
pnpm install --frozen-lockfile
pnpm --filter inkwash-web build
pnpm --filter inkwash-admin exec vite build --base=/admin/
cd ..
```

The admin `--base=/admin/` must stay paired with the `/admin/` prefix rewrite in `inkwash-site/nginx/gateway.conf`.

### 3. Build images

```bash
docker build -t inkwash-api:0.5.3     inkwash-api
docker build -t inkwash-web:0.5.3     --target web     inkwash-site
docker build -t inkwash-admin:0.5.3   --target admin   inkwash-site
docker build -t inkwash-gateway:0.5.3 --target gateway inkwash-site
```

The API image copies the existing fat jar into `/app/application.jar` and runs it directly; the site images only copy the prebuilt `dist` folders. No compiler, Node, or Maven runs inside the images.

### 4. Start and verify

```bash
docker compose config           # validate compose and resolved paths
docker compose up -d             # start from the prebuilt images
docker compose ps               # all four services should be healthy
docker compose logs -f api
```

- Web portal: <http://localhost/>
- Admin console: <http://localhost/admin/>
- API: <http://localhost/api/...>

Stop with `docker compose down` — **do not add `-v`**, or the uploads and log volumes will be deleted.

### 5. Runtime notes

- **Non-root everywhere**: API and all three nginx services run as `player` (10001). Nginx listens on 8080, with pid and temp paths under a tmpfs `/tmp`.
- **API is not published to the host**: only the gateway exposes `:80`. For a one-off check, `docker compose exec api curl -fsS http://127.0.0.1:9080/actuator/health/readiness`.
- **Writable paths**: all services use `read_only: true`; API uploads and logs are named volumes mounted at `/app/uploads` and `/app/logs`. Uploads are local-volume storage, so this compose file is **single-instance only**; horizontal scaling requires shared/object storage.
- **Gateway rate limiting & trusted IP**: `gateway.conf` enforces a shared `limit_req` (60 r/m, burst 20, by `$remote_addr`) on `/api/auth/*`; the gateway has a fixed backend IP `172.28.0.10`, matching `server.trusted-proxies` in `application-prod.yaml`. For other topologies override `SERVER_TRUSTED_PROXIES` with the real gateway IP/CIDR.
- **Logs**: prod writes async rolling files to `logs/inkwash.log` — 10MB per file, 15 days, 150MB total — plus stdout for `docker compose logs`.
- **Health checks**: gateway waits for `api` readiness before accepting traffic; prod readiness includes Redis (3s timeout, login/refresh state is Redis-only and not DB-backed); stop gap is 40s for graceful shutdown.
- **OpenAPI / Swagger UI**: springdoc 3.2.1 (Jackson 3) generates `/v3/api-docs` and `/swagger-ui.html` in `dev`, permitted by a dev-only security chain. `application-prod.yaml` disables both endpoints and `gateway.conf` does not proxy them.
- **Secrets**: injected at runtime via `inkwash-api/.env`; nothing secret is baked into an image.

### 6. Troubleshooting

| Symptom | Check |
| --- | --- |
| `gateway` never starts | `docker compose ps` — is `api` healthy? `docker compose logs api` for DB/Redis/JWT errors |
| `/api/...` returns 404 | The gateway must keep the `/api` prefix (backend routes already include it) |
| `/admin/` assets 404 | Admin `dist` must be built with `--base=/admin/` and gateway rewrite must be active |
| Upload returns 413 | Raise both `client_max_body_size` in `gateway.conf` and `spring.servlet.multipart.*` |
| `api` refuses to start with `useSSL=false` | Set a TLS-enabled `MYSQL_URL` (no `useSSL=false`) |
| `/api/auth/*` returns 429 quickly | Shared gateway limit (`60r/m`, `burst=20`); adjust `limit_req` in `gateway.conf` or wait |
| Health check fails after startup | Readiness depends on MySQL/Redis; fix the external dependency or raise `start_period` |

## User Interface

**Admin console** — navigation is server-driven. Multi-tab, `keep-alive`, two switchable layouts, five themes
(`ink-dark` is a true dark mode, not an inverted light theme).

<img src="reference/images/inkwash-01.png" width="800" alt="Admin dashboard">

<div align="center">Dashboard — differentiated by role: editors see the pending-review count, administrators see the total user count</div>

<img src="reference/images/inkwash-03.png" width="800" alt="Review workflow">

<div align="center">Review — approve / reject with a review note</div>

**Web portal** — reading needs no login; responsive down to 360px.

<img src="reference/images/inkwash-05.png" width="800" alt="Web portal desktop">

<div align="center">Web portal — comment, like, favorite, share once logged in</div>

<img src="reference/images/inkwash-06.png" width="240" alt="Web portal mobile">

<div align="center">Mobile at 360px</div>

> **SMS needs a provider bean.** `POST /api/auth/sms/code` validates the request and generates a 6-digit code, then dispatches it through
> [`SmsSenderProvider`](inkwash-api/src/main/java/top/ruilink/inkwash/base/support/sms/SmsSenderProvider.java). Without a configured bean
> (`isConfigured() == true`) the endpoint returns **503** instead of silently claiming a code was sent. The login page keeps the tab but greys it out
> with a "not yet available" label until a provider is wired in.

## Tech Stack

**Backend** — Java 25 · Spring Boot 4.1.2 · MyBatis 4.1.0 annotation-driven SQL · Jackson 3 ·
jjwt 0.13.0 (HS384) · H2 (dev) / MySQL (prod) · Caffeine (dev) / Redis (prod) ·
hutool-captcha · AspectJ · JUnit 5 + Mockito

**Frontend** — Vue 3.5 · Vite 8 · Element Plus 2.14 · Tailwind CSS 4 · Pinia 4 · Vue Router 5 ·
vue-i18n 11 · ECharts 6 · markdown-it 14 · md-editor-v3 6 · cropperjs · axios ·
Vitest 4 · Playwright · oxlint + oxfmt

**CLI** — Java 25 · Picocli 4.7.7 · Jackson 3 · Jansi

> The `dev` profile is loaded by default — **running tests requires no Docker**.

## Configuration

| Variable | Required | Purpose |
|---|:---:|---|
| `AUTH_JWT_SECRET` | **required in prod** | HS384 signing key. ≥ 48 bytes and not a placeholder, otherwise startup fails |
| `MYSQL_URL` | **required in prod** | JDBC URL with TLS enabled; no insecure default, `useSSL=false` rejected at startup |
| `MYSQL_PASSWORD` | **required in prod** | Production datasource |
| `REDIS_PASSWORD` | **required in prod** | Production cache (3s timeout; login/refresh state is not DB-backed) |
| `SERVER_TRUSTED_PROXIES` | optional | Trusted gateway IP/CIDR for client IP resolution; defaults to compose gateway `172.28.0.10` |
| `LICENSE_PUBLIC_KEY` | optional | RSA public key that validates `license.dat` |
| `OAUTH2_GITHUB_CLIENT_ID` / `_SECRET` | optional | Enables the GitHub login tab |
| `VITE_API_URL` | optional | Frontend API base URL |

> **Never commit credentials.** The root `.gitignore` excludes `*.pem` globally; `license.dat` and private keys stay out of git the same way (except the dev license bundled with the repository — see [`inkwash-api`](inkwash-api/README.md#environment-configuration)).

Need a higher user quota? Request a license for your host:

```bash
cd inkwash-cmd && mvn clean package -DskipTests
java -jar target/inkwash-cmd-0.5.3.jar machine-code    # 32-char hexadecimal fingerprint of this machine
```

Send that fingerprint to **dyllons@163.com** and you will receive a signed `license.dat`.
Drop it into the API's external configuration path and restart — you're running.

## Repository Structure

```
inkwash/
├── inkwash-api/                Spring Boot 4 backend monolith (all REST APIs)
├── inkwash-cmd/              Offline commercial licensing CLI (issue / verify / machine code)
├── inkwash-site/                Vue 3 frontend monorepo (admin + web + share)
├── docs/                       Architecture / code review reports and deployment docs
├── reference/
│   ├── system-design.md           System design document (normative)
│   ├── diagrams/                  Exported design diagrams
│   └── images/                    Product screenshots
└── LICENSE                         GPL-3.0
```

Sub-project READMEs: [inkwash-api](inkwash-api/README.md) ·
[inkwash-cmd](inkwash-cmd/README.md) · [inkwash-site](inkwash-site/README.md)

## Pluggable Mechanism

`cms` (articles, comments, categories, tags, interactions, review) and the platform layer
(`base` / `security` / `system` / `monitor`) only have **one-way dependencies**. Delete the entire
`cms` directory and the remaining four packages still pass `./mvnw clean package`.

| If you want to… | Use… |
|---|---|
| **Ship a content platform today** | Run the whole thing — `cms` already implements articles, the workflow, comments, and categories/tags |
| Build **your own product on a battle-tested core** | Keep only the four platform packages. They know nothing about articles; write your own modules |

`cms` is a **reference implementation of a business module**. Read it, copy it, or delete it entirely.

Four tests turn red the moment you step over the line — [`BaseLayerBoundaryTest`](inkwash-api/src/test/java/top/ruilink/inkwash/base/domain/BaseLayerBoundaryTest.java)
blocks `base → security` imports, [`PackageLayoutTest`](inkwash-api/src/test/java/top/ruilink/inkwash/base/PackageLayoutTest.java)
keeps package responsibilities separated, [`ComponentWiringSpec`](inkwash-api/src/test/java/top/ruilink/inkwash/base/ComponentWiringSpec.java)
blocks "compiles, explodes at runtime" package moves, and [`SchemaParityTest`](inkwash-api/src/test/java/top/ruilink/inkwash/base/SchemaParityTest.java)
stops the H2 and MySQL schemas from drifting.

## Contributing

Share your ideas by opening an issue first — for large architecture changes please discuss before
writing code, and read the [contribution guide](CONTRIBUTING.md) before starting.

- 📖 [Contribution guide](CONTRIBUTING.md) — collaboration workflow, code style, architecture constraints, testing requirements, and the PR checklist;
- 🐞 Found a security issue? Please **do not** open a public issue: follow the responsible-disclosure convention in the "Security Vulnerabilities" section of the contribution guide.

## Sponsor This Project

Inkwash is an open source project maintained by an indie developer in spare time. If it helps you, you're welcome to
support me through the channels below. Your support lets me invest more time in maintenance and new features.

> **The payment QR codes below are for donations only.** They are **not** a way to buy a license, a paid tier,
> or any commercial rights.

| Alipay | WeChat |
|:---:|:---:|
| <img src="https://raw.githubusercontent.com/rui-link/inkwash/4c7c977b933f0020c6e7b6dfeea89e680b1bbe58/.github/sponsor/alipay.png" width="240" alt="Alipay QR code"> | <img src="https://raw.githubusercontent.com/rui-link/inkwash/4c7c977b933f0020c6e7b6dfeea89e680b1bbe58/.github/sponsor/wechat.png" width="240" alt="WeChat QR code"> |

Or just leave a ⭐️ Star — every star keeps me updating! 🚀

## License

Inkwash is released under **the GNU General Public License v3.0** — full text in [`LICENSE`](LICENSE).

If you want an exemption from the GPL-3.0 copyleft obligations, Inkwash offers a
[COMMERCIAL LICENSE](COMMERCIAL-LICENSE.md) — contact `dyllons@163.com` for terms.

Using Inkwash under GPL-3.0 as-is — **including commercial use** — requires no permission whatsoever.

| If you want to… | Under GPL-3.0, use… | Your obligations |
|---|---|---|
| Use, modify, and deploy Inkwash, **for commercial purposes included** | **GPL-3.0** | Your own modifications must be released under GPL-3.0. No user-count cap, no feature limits, no permission required |
| Skip the "must open-source your changes" copyleft duty | [Commercial license](COMMERCIAL-LICENSE.md) | No copyleft duty. The granted scope is defined by the signed agreement |

> **No warranty.** Whichever path you take, **no software warranty is provided** — Sections 15–16 of GPL-3.0
> (disclaimer and liability limitations) continue to apply. The commercial license grants no implied warranty either;
> it is a usage license, not a promise of fitness or availability. See the disclaimer in
> [`COMMERCIAL-LICENSE.md`](COMMERCIAL-LICENSE.md).

The `license.dat` shipped with a commercial license is **a record of entitlement, not DRM**. Verification happens in
your own process, using the public key distributed with the source (signature, machine binding, **expiration date**, and user quota).
Anyone can read that verification code — we do not claim it stops tampering.

## Acknowledgements

[Spring Boot](https://spring.io/projects/spring-boot) · [Spring Security](https://spring.io/projects/spring-security) ·
[MyBatis](https://mybatis.org/mybatis-3/) · [Element Plus](https://element-plus.org/) ·
[Tailwind CSS](https://tailwindcss.com/) · [Pinia](https://pinia.vuejs.org/) ·
[Vue Router](https://router.vuejs.org/) · [ECharts](https://echarts.apache.org/) ·
[md-editor-v3](https://github.com/VueDevTools/md-editor-v3) ·
[Caffeine](https://github.com/ben-manes/caffeine) · [JUnit 5](https://junit.org/junit5/)
