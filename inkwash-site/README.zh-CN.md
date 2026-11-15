# Inkwash Site

<p align="center">
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Vue%203-%E2%9C%93-4FC08D?style=flat-square&logo=vuedotjs&logoColor=white" alt="Vue 3"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Vite-rolldown-646CFF?style=flat-square&logo=vite&logoColor=white" alt="Vite"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Element%20Plus-%E2%9C%93-409EFF?style=flat-square" alt="Element Plus"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/pnpm-9-F69220?style=flat-square&logo=pnpm&logoColor=white" alt="pnpm 9"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Node-%E2%89%A522.12-339933?style=flat-square&logo=nodedotjs&logoColor=white" alt="Node"/></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-informational?style=flat-square" alt="License GPL-3.0"/></a>
</p>

中文 · [English](README.md)

`inkwash-site` 是 **Inkwash** 的前端：一个 pnpm workspace monorepo，包含 **管理端 SPA（admin）**、**用户端 SPA（web）** 和两端共享的 `@inkwash/share` 包。后端 API 见 [`inkwash-api`](../inkwash-api/README.zh-CN.md)，项目总览见[`../README.zh-CN.md`](../README.zh-CN.md)。

## 技术栈

| 分类        | 组件                                                                   |
| ----------- | ---------------------------------------------------------------------- |
| 框架        | Vue 3 + Vite (rolldown) + Element Plus + Pinia + Vue Router + Vue I18n |
| 图表        | Apache ECharts                                                         |
| CSS         | Tailwind v4 + SCSS（可选 modern-compiler）                             |
| Lint/格式化 | oxlint / oxfmt                                                         |
| 测试        | Vitest（单元）+ Playwright（E2E）                                      |
| 工具链      | pnpm 9 + Node.js ≥ 22.12                                               |

## 功能特性

- **双端同源**：`admin`（后台管理）与 `web`（用户门户）由同一套体系支撑，统一登录态、统一 API 封装、统一国际化文案。
- **动态权限界面**：管理端登录后按后端菜单接口动态注册路由；按钮级权限由 `v-hasPerm` / `v-hasRole` 指令与 `usePermission()` 控制，无权限的操作不显示。
- **登录态无忧**：HttpOnly Cookie 令牌配合 axios 单例 `single-flight` 无感刷新，401 自动 refresh 一次后原请求自动重放。
- **国际化**：中英双语（`packages/share/src/locale`），zh-CN / en 环境可切换（localStorage 记忆）。
- **富文本与上传**：Markdown 渲染编辑、文件上传、ECharts 图表仪表盘。

### inkwash-admin —— 后台管理

- **角色：** 系统管理员、内容编辑、运维人员。
- **亮点：** 服务端驱动的导航（路由树由 `GET /system/menus/user` 生成 —— 给角色加一个权限，
  页面就出现了）；两种布局（`layout-left` / `layout-top`）；面包屑；多标签页导航（右键菜单 +
  `keep-alive` 缓存）；RBAC 驱动的页面（用户 / 用户组 / 角色 / 权限 / 菜单）；CMS 工作流
  （列表 / 编辑 / 审核 / 发布、分类、标签、评论、敏感词）；带实时 Actuator 指标的审计与监控视图；
  按角色区分的仪表盘；`v-hasPerm` / `v-hasRole` 按钮级权限控制；Markdown 编辑器（md-editor-v3）
  支持图片上传；通知铃铛；五套主题（`chinese-red`、`sky-blue`、`natural-green`、
  `harvest-yellow`、`ink-dark`）；i18n（`zh-CN` / `en`）。

### inkwash-web —— 内容门户

- **角色：** 内容读者、注册作者。浏览无需登录。
- **亮点：** 响应式布局 —— 768 px 以下折叠为下拉式移动导航，「我的」区域侧栏变为抽屉；
  公开的文章列表与详情页，用 `markdown-it` + DOMPurify 渲染；4 种登录方式
  （密码+验证码 / 二维码 / 短信 / GitHub OAuth2）；列表页与详情页均可互动
  （评论 / 点赞 / 收藏 / 分享）；创作中心（md-editor-v3、草稿、提交审核）；
  个人空间（我的文章 / 收藏 / 点赞 / 评论，每一项都能点进对应的筛选列表）；
  资料、账号安全、偏好与通知。
  Markdown 渲染是 `markdown-it` 加 DOMPurify 消毒 —— **没有**代码高亮、目录、KaTeX 或 Mermaid 插件。

### @inkwash/share —— 共享软件包

- **角色：** 内部共享库，`inkwash-admin` 与 `inkwash-web` 通过 `workspace:*` 协议使用。
- **内容：** axios 实例（含 401 单飞刷新与授权错误事件）、 API 模块、Pinia store、工具模块、共享组件
  （`UserAvatar`、`AvatarUploader`）、`vue-i18n` 实例（含两套语言包），以及 Vite 配置工厂。
- **纯 JavaScript，不是 TypeScript。** 本 workspace 中没有任何 `.d.ts` 或类型定义文件；
- **统一账号：** admin 与 web 共用同一个 JWT；个人资料、偏好与通知在两端同步；角色差异按端生效
  （例如 USER 在 admin 端只能看到受限的仪表盘，但在 web 端拥有完整创作权限）。

## 快速开始

**环境要求**：Node.js ≥ 22.12、pnpm 9（`corepack enable` 即可启用）、后端 API 服务（见 `inkwash-api`）。

```bash
pnpm install          # 依赖安装
pnpm dev:web          # 用户端 SPA → http://localhost:9089
pnpm dev:admin        # 管理端 SPA → http://localhost:9090
```

## 配置

本仓库中**没有任何 `.env` 文件**。

开发服务器会自动代理 `/api`、`/uploads`、`/oauth2`、`/.well-known` 到后端（默认 `http://localhost:9080`，可用环境变量 `VITE_API_URL` 覆盖）。

| 环境变量       | 默认值                                         | 用途                                                   |
| -------------- | ---------------------------------------------- | ------------------------------------------------------ |
| `VITE_API_URL` | `/api`（开发代理目标 `http://localhost:9080`） | axios 的后端基址、SSE 流地址，以及 Vite 开发代理的目标 |

应用标题来自后端（`GET /system/meta`），不是环境变量。GitHub OAuth2 的入口是相对路径
`/oauth2/authorization/github`，由开发代理转发到后端 —— 因此 GitHub 登录页签在前端侧无需任何配置。

`packages/share/vite-config-factory.js` 中的开发代理会转发 `/api`、`/uploads`
（`changeOrigin: true`）以及 `/oauth2` + `/.well-known`（`changeOrigin: false`）。

## 仓库结构

```text
inkwash-site/
├── packages/
│   ├── admin/          # 管理端 SPA：动态菜单、权限路由、系统/内容/监控管理界面
│   ├── web/            # 用户端 SPA：文章浏览/搜索/评论/互动、登录注册、个人中心
│   └── share/          # 共享包 @inkwash/share：axios 单例、auth store、API 封装、i18n、工具与组件
├── pnpm-workspace.yaml
└── package.json        # 根脚本
```

## 根脚本一览

| 脚本                                                       | 作用                                                       |
| ---------------------------------------------------------- | ---------------------------------------------------------- |
| `pnpm dev:web` / `pnpm dev:admin`                          | 分别启动 web / admin 热更新开发服务器                      |
| `pnpm build:web` / `pnpm build:admin` / `pnpm build:share` | 生产构建 / 共享包构建                                      |
| `pnpm test:unit --run`                                     | Vitest 单元测试（含组件测试；`--run` 避免进入 watch）      |
| `pnpm test:e2e`                                            | Playwright 端到端测试（配置已就位，当前仓库尚无 e2e 用例） |
| `pnpm lint` / `pnpm lint:fix`                              | 代码静态检查（可自动修复）                                 |
| `pnpm format`                                              | 统一代码格式化                                             |
| `pnpm clean`                                               | 清除全部 node_modules 与构建产物                           |

## 登录与权限机制简介

- 令牌在 **HttpOnly Cookie**（浏览器端 JS 不可读），由后端统一签发与刷新，前端通过 `/auth/me` 兜底构建登录态。
- 管理端菜单与按钮从后端接口动态加载（`/system/menus/user` 及权限列表），前端按 `perm.authority` 拼接 `module:resource:action` 控制按钮级可见性。
- 前端权限只是**交互优化**：真实安全边界始终由后端方法级注解与 `SecurityFilterChain` 把关。

## 文档

- [系统设计文档](../reference/system-design.md) —— 规范性设计基线
- [中文贡献指南](../CONTRIBUTING.zh-CN.md)
- 项目总览：[`../README.zh-CN.md`](../README.zh-CN.md)

## License

本项目基于 [GPL-3.0](../LICENSE) 发布。商业使用可以通过联系作者获得不同等级的授权（见根 README 的商业授权说明）。
