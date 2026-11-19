# Contributing to Inkwash

English · [中文](CONTRIBUTING.zh-CN.md)

Thanks for considering contributing to Inkwash. This project is a modular monolith — Spring Boot 4 on the
backend, Vue 3 on the frontend — and its design contains several deliberate decisions that are expensive
to reverse.

**This is a normative document**: it describes how the project *should* be changed. If the current code
diverges from it, that is a bug in the code, not permission to copy the divergence.

This document covers **collaboration rules only**: how to propose, how to write, what not to break.
Environment setup, startup commands, and configuration live in the [root README](README.md) and the
sub-project READMEs — they are not repeated here.

## How to Read This Document

Every rule below carries a marker. They tell you what will actually happen to your PR — which matters more
than what we *hope* will happen:

| Marker | Meaning |
|---|---|
| 🔒 **Enforced** | A tool or test will block your change. It does not merge until fixed. |
| 📋 **Convention** | Nothing checks it automatically, but review will ask for it. |
| ⏳ **Not yet in place** | Planned, with no automation today. Nothing will stop you. |

If you find yourself wanting to break one of these rules, open an issue **before** writing code. A design
change that arrives with discussion is welcome; the same change arriving as a surprise in a diff is not.

## Table of Contents

1. [Code of Conduct](#1-code-of-conduct)
2. [Before You Start — Licensing](#2-before-you-start--licensing)
3. [Development Environment](#3-development-environment)
4. [Contribution Workflow](#4-contribution-workflow)
5. [Commit Messages](#5-commit-messages)
6. [Code Style](#6-code-style)
7. [Architecture Constraints and Guard Tests](#7-architecture-constraints-and-guard-tests)
8. [Testing Requirements](#8-testing-requirements)
9. [Database and Internationalization Changes](#9-database-and-internationalization-changes)
10. [PR Checklist](#10-pr-checklist)
11. [Security Vulnerabilities](#11-security-vulnerabilities)
12. [What Is Not Automated](#12-what-is-not-automated)
13. [License](#13-license)

---

## 1. Code of Conduct

⏳ **Not yet in place** — there is no standalone `CODE_OF_CONDUCT.md` yet. Until the project is active
enough to justify one, the terms below apply directly; they will move to their own file at that point.

Inkwash adopts the
[Contributor Covenant v2.1](https://www.contributor-covenant.org/version/2/1/code_of_conduct/code_of_conduct.md).
In short: be respectful; assume good faith; critique code, not people; harassment and personal attacks are
not tolerated; accept that maintainers may decline your contribution.

Report unacceptable behavior to `dyllons@163.com`; reports are visible to maintainers only, and we keep
reporters confidential.

---

## 2. Before You Start — Licensing

📋 **Convention** · ⏳ **Not yet in place** (no CLA bot)

The project is **dual-licensed**: [GPL-3.0](LICENSE) for everyone, plus a
[commercial license](COMMERCIAL-LICENSE.md) for organizations that cannot take on GPL copyleft obligations.

By contributing, you agree that your contribution is:

- licensed under **GPL-3.0**, and
- also available to the project under the commercial terms in `COMMERCIAL-LICENSE.md`.

**Check with your employer first.** Some employers require prior written approval for open source
contributions, or require you to retain certain rights. If yours does, raise it in the issue **before**
writing code. Sorting it out up front is far easier than untangling an already-merged commit.

You retain copyright over your contribution. The project currently **does not require** a CLA. ⏳ A CLA bot
(likely `cla-assistant`) is planned, because the dual-license structure currently rests on the assumption
that the maintainer is the sole copyright holder — an assumption that stops holding once external code is
merged. If a CLA is introduced, it will be announced in advance and will not apply retroactively to
already-merged work.

---

## 3. Development Environment

Toolchain versions, startup commands, and configuration are documented in the
[root README "Up and Running in Three Steps"](README.md#up-and-running-in-three-steps) and the sub-project
READMEs ([api](inkwash-api/README.md), [cmd](inkwash-cmd/README.md), [site](inkwash-site/README.md)).
Only three collaboration-specific notes belong here:

- Both backend projects (`inkwash-api`, `inkwash-cmd`) bundle the Maven wrapper — no system-wide `mvn`
  needed.
- `pnpm test:unit` is a bare `vitest`, which enters watch mode by default and will hang a CI-style
  invocation; **always pass `--run`**.
- Development and tests default to the `dev` profile (H2 + Caffeine). **Do not introduce anything that makes
  tests depend on Docker / Testcontainers** (see [D10](#7-architecture-constraints-and-guard-tests)).

---

## 4. Contribution Workflow

1. **For anything non-trivial, open an issue first.** Design changes especially — see
   [§7](#7-architecture-constraints-and-guard-tests).
2. **Fork** the repository.
3. **Branch** off `main`:
   ```bash
   git checkout -b feature/my-change
   ```
   Use the `feature/`, `fix/`, `docs/`, or `refactor/` prefix.
4. **Make the change.** One thing at a time. Run the verification in [§10](#10-pr-checklist).
5. **Open a PR** against `main`. State what changed and why, and link the issue.
6. **Respond to review.** Expect one or two rounds. The project is small; review is conversational.

**Report what you found, not what you assume.** When filing a bug, include the Spring profile (`dev` or
`prod`), the browser, and the exact endpoint path. A report with all three is actionable; without them it is
a guess.

---

## 5. Commit Messages

📋 **Convention** · ⏳ **Not yet in place** (no commitlint, no git hooks)

Follow [Conventional Commits](https://www.conventionalcommits.org/):

```
<type>(<scope>): <subject>
```

**type** — `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`

**scope** — by project, not by directory:

| scope | Covers |
|---|---|
| `api` | `inkwash-api` |
| `cmd` | `inkwash-cmd` |
| `site` | `inkwash-admin`, `inkwash-web` |
| `share` | `@inkwash/share` |
| `deps` | Dependency and toolchain upgrades |
| `docs` | Documentation only |
| `repo` | `.github/`, `.gitignore`, root configuration |

Examples:

```
feat(cms): add article retraction reason field
fix(security): reject expired licence before token refresh
docs(api): correct ArticleState transition table in README
refactor(share): extract common axios interceptor
test(api): cover SortValidator whitelist rejection
```

Use the imperative mood, lowercase, no trailing period, and keep the subject within 72 characters.

**Keep history clean.** One commit does one logical thing. Do not mix formatting with behavior changes.
If a commit makes no sense on its own, squash it with `git rebase -i` before pushing.

---

## 6. Code Style

📋 **Convention** · the frontend part is 🔒 **Enforced** (by `oxlint` and `oxfmt`)

### General

- **UTF-8**, LF line endings. No trailing whitespace.
- Follow the surrounding style. When two styles appear in the same file, use it as the tiebreaker.

### Backend — Java

- Use **4-space** indentation.
- `camelCase` for identifiers, `PascalCase` for types.
- SQL is always **MyBatis annotation SQL** (`@Select`/`@Insert`…); no XML mappers.
- Use `BusinessException` (with HttpStatus + an i18n message key) for errors, and add the key to both
  `messages*.properties` files.
- Package layout: controllers/params/views in `api`, application services in `service`, SQL in `mapper`,
  entities and state machines in `domain`.
- **Every new source file carries the GPL header.** Copy it verbatim from any file in the same package:
  ```java
  /*
   * This file is part of Inkwash.
   * Copyright (C) 2026 ruilink team.
   *
   * This program is free software: you can redistribute it and/or modify
   * it under the terms of the GNU General Public License as published by
   * the Free Software Foundation, either version 3 of the License, or
   * (at your option) any later version.
   *
   * This program is distributed in the hope that it will be useful,
   * but WITHOUT ANY WARRANTY; without even the implied warranty of
   * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
   * GNU General Public License for more details.
   *
   * You should have received a copy of the GNU General Public License
   * along with this program.  If not, see <https://www.gnu.org/licenses/>.
   */
  ```
  Nearly every main-source file has it; test files often do not — match the file you are editing.
- Follow the existing Javadoc `@author` / `@since` style. Put your own name in `@author` and the version in
  which you introduced the API in `@since`.
- Chinese comments are normal and expected in this codebase. Write comments in the language used around
  them.

### Frontend — JavaScript (not TypeScript)

There are no `.d.ts` files or type definitions in this workspace. Do not introduce TypeScript into an
existing package as part of an unrelated change.

Enforced by [oxfmt](inkwash-site/.oxfmtrc.json) 🔒 — run `pnpm format` before pushing. Key points: 2-space
indentation, 120-column width, single quotes, required semicolons and trailing commas, LF line endings.
Tests live in a `tests/` tree **parallel to `src/`**, not next to the source:

```
packages/share/src/utils/format.js
packages/share/tests/utils/format.spec.js   ← here
```

---

## 7. Architecture Constraints and Guard Tests

🔒 **Enforced** (architecture tests will fail your build)

The normative design document is [`reference/system-design.md`](reference/system-design.md): package roles
in §2.1, dependency rules in §2.3, and key decisions (ADRs) in §4.3.

**Module boundaries are not decoration.** The backend is partitioned by business domain; dependencies are
one-way and locked down by tests:

| Package | Responsibility | Forbidden dependencies |
|---|---|---|
| `base` | Shared infrastructure, cross-module contracts | any business module (including `security`) |
| `security` | Authentication, authorization gate, license verification | `monitor`, `cms` |
| `system` | Users, groups, roles, permissions, menus, preferences, notices | `security` |
| `monitor` | Login trails, operation audits, metrics, health probes | `security`, `system`, `cms` |
| `cms` | Reference business module — articles, comments, interactions | `monitor` |

`cms` exists to demonstrate what a business module should look like. **You can delete the whole package and
the rest still builds.** To add business features, create a new package **next to** `cms` instead of
reaching into `system`. The platform layer must stay ignorant of your business.

Cross-module reuse always goes through a **port / narrow-interface contract**, never a direct import: the
current user via `base.util.CurrentUserProvider`; the user count via `base.port.UserCountProvider`; mail via
`base.support.mail.MailSenderPort`; the login event contract in `base.event`; shared views in
`base.api.view`.

The four most expensive ADRs:

| ID | Constraint | If you change it |
|---|---|---|
| **D7** | Permission strings are `module:resource:action` | The whole permission system and every `@PreAuthorize` annotation must be rewritten |
| **D9** | Hand-written MyBatis annotation SQL — **not** MyBatis-Plus | You lose dialect branching; H2 and MySQL differ in date-function semantics |
| **D10** | H2 and MySQL schemas are forced to be equivalent | Tests start depending on Testcontainers and Docker |
| **D14** | Events are published synchronously inside the transaction (audit writes excepted) | Switching to `AFTER_COMMIT` loses atomicity — **this is not a behavior-equivalent change** |

### Guard Tests

🔒 **Enforced** — they run under `./mvnw test`:

| Test | Fails when |
|---|---|
| `base/domain/BaseLayerBoundaryTest` | anything under `base` imports `security` |
| `base/domain/ModuleDependencyGuardTest` | an import ban in the dependency matrix is violated |
| `base/domain/MonitorLayerBoundaryTest` | `monitor` depends on a business module |
| `base/PackageLayoutTest` | the package-role separation in §2.1 is violated |
| `base/ComponentWiringSpec` | a package move compiles but breaks Spring context wiring |
| `base/SchemaParityTest` | the H2 and MySQL schemas drift |
| `monitor/api/MethodSecurityPolicyTest` | an endpoint lacks method-level security annotations |
| `security/config/CorsWildcardGuardTest` | CORS allows wildcard origins |

When adding a module or a new cross-module contract, **add the corresponding ban to
`ModuleDependencyGuardTest`** rather than relying on a verbal agreement. `BaseLayerBoundaryTest` tells you
how to fix violations: declare an abstraction on the `base` side and have `security` wire the implementation
back in, instead of importing upward.

---

## 8. Testing Requirements

Backend and frontend unit tests are both 🔒 **Enforced**. Commands are in [§10](#10-pr-checklist).

- A bug fix needs a test that fails without the patch (write RED first, then change the implementation).
- A new endpoint needs a slice test (`@WebMvcTest`); add `@MybatisTest` when the database is involved.
- New state transitions in `cms` need domain-layer tests — state guards live in domain objects, so that is
  the cheapest place to verify them.
- Integration and unit tests run in the same `test` phase (Surefire includes `*Spec.java`); there is no
  separate `verify` step.
- Tests **must not depend on Docker / Testcontainers** (D10).
- Current scale: 900+ backend cases and 40+ frontend specs.
- ⏳ **E2E is not established**: `playwright.config.js` is in place, but the `e2e/` directory and its cases
  do not exist yet.

---

## 9. Database and Internationalization Changes

These two change types are the easiest to do "only halfway", and review watches them closely:

**Database**

1. `database/mysql-schema.sql` and `database/h2-schema.sql` **must be changed in the same batch**;
   `SchemaParityTest` validates that tables/columns/indexes are identical.
2. The permission seeds (`sys_permission` in `database/init-data.sql`) are the single source of truth for
   the frontend/backend permission strings (`module:resource:action`); changing them requires syncing the
   documentation and the frontend resource label list.
3. The database **uses no foreign keys**; deletes/updates handle associations explicitly in the application
   layer.
4. PRs involving table structure must attach local runs of `SchemaParityTest` + the related Specs.

**Internationalization**

1. Backend error message keys live in the two `messages*.properties` files (zh-CN / en); **new keys must be
   added to both** — falling back to the English key is a violation.
2. Frontend copy lives in `packages/share/src/locale` (zh-CN / en), with the same both-files rule.
3. User-visible copy must not be hard-coded into component templates (use `$t`).

---

## 10. PR Checklist

**Run before submitting (whichever project you touched):**

```bash
# Backend: includes schema parity, architecture guards, permission seed validation
cd inkwash-api && ./mvnw test

# cmd: has its own wrapper
cd inkwash-cmd && ./mvnw test

# Frontend: lint + format + unit tests + build of all packages
cd inkwash-site && pnpm lint && pnpm format && pnpm test:unit --run && pnpm -r build
```

Self-check:

- [ ] All commands above pass
- [ ] Every new source file carries the GPL header
- [ ] Java uses 4-space indentation; JS/Vue uses 2 spaces
- [ ] The diff contains no keys, credentials, or real license files
- [ ] Commit messages follow [§5](#5-commit-messages)
- [ ] One PR does one thing, with what/why explained
- [ ] Related issue linked
- [ ] When database schema / i18n / architecture boundaries were touched, the both-file sync and guard
      test results are attached to the PR description

**Secrets red lines** (never in the repository or a PR — in tests, screenshots, or logs alike):

- Issuing private keys / public key PEM files (`*.pem`, already in `.gitignore`);
- Environment variable values such as `AUTH_JWT_SECRET`, `MYSQL_PASSWORD`, `REDIS_PASSWORD`,
  `LICENSE_PUBLIC_KEY`, `INKWASH_PRIVATE_KEY`, `INKWASH_PUBLIC_KEY`;
- GitHub OAuth client credentials; production IPs / domains / internal paths.
- The bundled `inkwash-api/src/main/resources/license.dat` is a trial license for out-of-the-box use:
  **do not replace it and do not re-sign and commit it**, unless you are evolving the licensing system with
  an agreed plan in an issue.

Before pushing, confirm nothing private is staged:

```bash
git status --short
git diff --cached --stat
```

Do not modify files under `.github/` (`CODEOWNERS` routes reviews; changing it bypasses the established
process).

---

## 11. Security Vulnerabilities

⏳ **Not yet in place** — there is no standalone `SECURITY.md` yet.

**Do not open a public issue for a security vulnerability.** Contact `dyllons@163.com` privately with: the
affected version or commit, the component (`inkwash-api`, `inkwash-cmd`, `inkwash-site`), reproduction
steps, and the actual impact you observed.

Give maintainers a reasonable window to ship a fix before public disclosure. Do not test against other
people's deployments, and do not access data you are not authorized to access.

---

## 12. What Is Not Automated

📋 An honest list, so nothing in review catches you off guard. All ⏳.

- **No CI.** There are no GitHub Actions workflows. Nothing runs automatically on your PR. Run the
  [checklist](#10-pr-checklist) locally — maintainers will ask.
- **No commit lint.** Commit messages are reviewed manually.
- **No git hooks.** No pre-commit formatting, no husky.
- **No PR template.** No issue template either.
- **`CODEOWNERS` does not block merges.** `.github/CODEOWNERS` routes review requests for `.github/`, Java,
  XML, Gradle/TOML, YAML, a catch-all `*` for everything else, and `.github/sponsor/*.png` to @rui-link;
  it only *requests* review — it never forces it.

---

## 13. License

**GNU General Public License v3.0** — full text in [`LICENSE`](LICENSE).
Commercial terms for organizations that cannot take on GPL copyleft obligations are in
[`COMMERCIAL-LICENSE.md`](COMMERCIAL-LICENSE.md).

Contributions are accepted under GPL-3.0, and the project may also offer them under the commercial terms.
Read [§2](#2-before-you-start--licensing) before contributing.

---

Something not covered by any section above? Just open an issue.
