# Inkwash Site

English · [中文](README.zh-CN.md)

<p align="center">
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Vue%203-%E2%9C%93-4FC08D?style=flat-square&logo=vuedotjs&logoColor=white" alt="Vue 3"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Vite-rolldown-646CFF?style=flat-square&logo=vite&logoColor=white" alt="Vite"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Element%20Plus-%E2%9C%93-409EFF?style=flat-square" alt="Element Plus"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/pnpm-9-F69220?style=flat-square&logo=pnpm&logoColor=white" alt="pnpm 9"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Node-%E2%89%A522.12-339933?style=flat-square&logo=nodedotjs&logoColor=white" alt="Node"/></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-informational?style=flat-square" alt="License GPL-3.0"/></a>
</p>

`inkwash-site` is **Inkwash**'s frontend: a pnpm workspace monorepo containing the **admin SPA**,
the **web portal SPA**, and the `@inkwash/share` package they both share. The backend API is in
[`inkwash-api`](../inkwash-api/README.md); the project overview is in [`../README.md`](../README.md).

## Tech Stack

| Category    | Components                                                             |
| ----------- | ---------------------------------------------------------------------- |
| Framework   | Vue 3 + Vite (rolldown) + Element Plus + Pinia + Vue Router + Vue I18n |
| Charts      | Apache ECharts                                                         |
| CSS         | Tailwind v4 + SCSS (optional modern-compiler)                          |
| Lint/format | oxlint / oxfmt                                                         |
| Testing     | Vitest (unit) + Playwright (E2E)                                       |
| Toolchain   | pnpm 9 + Node.js ≥ 22.12                                               |

## Features

- **Two apps, one system**: `admin` (back office) and `web` (user portal) share the same foundation — one login state,
  one API layer, one set of i18n copy.
- **Dynamic permission UI**: after admin login, routes register dynamically from the backend menu API; button-level
  permissions are controlled by the `v-hasPerm` / `v-hasRole` directives and `usePermission()` — actions you lack
  permission for are not shown.
- **Worry-free login state**: HttpOnly Cookie tokens plus an axios singleton with `single-flight` silent refresh —
  on a 401 it auto-refreshes once and replays the original request.
- **Internationalization**: bilingual zh/en (`packages/share/src/locale`), with zh-CN / en switchable (remembered in localStorage).
- **Rich text and uploads**: Markdown rendering and editing, file uploads, ECharts dashboard charts.

### inkwash-admin — back office administration

- **Audience:** system administrators, content editors, operations staff.
- **Highlights:** server-driven navigation (the route tree comes from `GET /system/menus/user` — add one permission to
  a role and the page appears); two layouts (`layout-left` / `layout-top`); breadcrumbs; multi-tab navigation
  (context menu + `keep-alive` caching); RBAC-driven pages (users / user groups / roles / permissions / menus); the CMS
  workflow (list / edit / review / publish, categories, tags, comments, sensitive words); audit and monitoring views with
  live Actuator metrics; role-differentiated dashboards; `v-hasPerm` / `v-hasRole` button-level permission control; a
  Markdown editor (md-editor-v3) with image upload; notification bell; five themes (`chinese-red`, `sky-blue`,
  `natural-green`, `harvest-yellow`, `ink-dark`); i18n (`zh-CN` / `en`).

### inkwash-web — content portal

- **Audience:** content readers, registered authors. Browsing requires no login.
- **Highlights:** responsive layout — below 768 px it collapses into a drop-down mobile nav and the "mine" sidebar
  becomes a drawer; public article list and detail pages rendered with `markdown-it` + DOMPurify; 4 login methods
  (password + CAPTCHA / QR code / SMS / GitHub OAuth2); interaction on both list and detail pages
  (comments / likes / favorites / shares); creation center (md-editor-v3, drafts, submit for review);
  personal space (my articles / favorites / likes / comments, each entry leading into the matching filtered list);
  profile, account security, preferences, and notifications.
  Markdown rendering is `markdown-it` sanitized with DOMPurify — **no** syntax highlighting, TOC, KaTeX, or Mermaid plugins.

### @inkwash/share — the shared package

- **Audience:** an internal shared library used by `inkwash-admin` and `inkwash-web` via the `workspace:*` protocol.
- **Contents:** the axios instance (with 401 single-flight refresh and auth-error events), API modules, Pinia stores,
  utility modules, shared components (`UserAvatar`, `AvatarUploader`), the `vue-i18n` instance (with both language
  bundles), and the Vite config factory.
- **Pure JavaScript, not TypeScript.** There are no `.d.ts` or type definition files anywhere in this workspace;
- **One account across both apps:** admin and web share the same JWT; profile, preferences, and notifications sync
  across both; role differences apply per app (e.g. USER sees only a restricted dashboard in admin, but has full
  authoring capability in web).

## Quick Start

**Prerequisites**: Node.js ≥ 22.12, pnpm 9 (`corepack enable` turns it on), and a running backend API (see `inkwash-api`).

```bash
pnpm install          # install dependencies
pnpm dev:web          # web portal SPA → http://localhost:9089
pnpm dev:admin        # admin SPA → http://localhost:9090
```

## Configuration

**There are no `.env` files in this repository.**

The dev server auto-proxies `/api`, `/uploads`, `/oauth2`, and `/.well-known` to the backend
(default `http://localhost:9080`; override with the `VITE_API_URL` environment variable).

| Environment variable | Default                                           | Purpose                                                                   |
| -------------------- | ------------------------------------------------- | ------------------------------------------------------------------------- |
| `VITE_API_URL`       | `/api` (dev proxy target `http://localhost:9080`) | axios backend base URL, the SSE stream URL, and the Vite dev proxy target |

The app title comes from the backend (`GET /system/meta`), not an environment variable. The GitHub OAuth2 entry point
is the relative path `/oauth2/authorization/github`, forwarded to the backend by the dev proxy — so the GitHub login
tab needs no configuration on the frontend side.

The dev proxy in `packages/share/vite-config-factory.js` forwards `/api` and `/uploads` (`changeOrigin: true`)
plus `/oauth2` + `/.well-known` (`changeOrigin: false`).

## Repository Structure

```text
inkwash-site/
├── packages/
│   ├── admin/          # Admin SPA: dynamic menus, permission-aware routing, system/content/monitoring UIs
│   ├── web/            # Web portal SPA: article browsing/search/comments/interactions, login & signup, personal space
│   └── share/          # Shared package @inkwash/share: axios singleton, auth store, API layer, i18n, utilities & components
├── pnpm-workspace.yaml
└── package.json        # root scripts
```

## Root Scripts at a Glance

| Script                                                     | Purpose                                                                        |
| ---------------------------------------------------------- | ------------------------------------------------------------------------------ |
| `pnpm dev:web` / `pnpm dev:admin`                          | Start the web / admin hot-reload dev servers                                   |
| `pnpm build:web` / `pnpm build:admin` / `pnpm build:share` | Production builds / shared package build                                       |
| `pnpm test:unit --run`                                     | Vitest unit tests (including component tests; `--run` avoids watch mode)       |
| `pnpm test:e2e`                                            | Playwright end-to-end tests (config is in place; no e2e cases in the repo yet) |
| `pnpm lint` / `pnpm lint:fix`                              | Static checks (auto-fixable)                                                   |
| `pnpm format`                                              | Unified code formatting                                                        |
| `pnpm clean`                                               | Remove all node_modules and build outputs                                      |

## How Login and Permissions Work

- Tokens live in **HttpOnly Cookies** (unreadable by browser-side JS), issued and refreshed by the backend; the
  frontend bootstraps the login state through `/auth/me` as a fallback.
- Admin menus and buttons load dynamically from backend APIs (`/system/menus/user` plus the permission list); the
  frontend composes `module:resource:action` from `perm.authority` to control button-level visibility.
- Frontend permissions are **interaction polish only**: the real security boundary is always the backend's method-level
  annotations and the `SecurityFilterChain`.

## Documentation

- [System design document](../reference/system-design.md) — normative design baseline
- [Contribution guide](../CONTRIBUTING.md)
- Project overview: [`../README.md`](../README.md)

## License

This project is released under [GPL-3.0](../LICENSE). For commercial use, contact the author for licensing at
different tiers (see the commercial license notes in the root README).
