# 参与 Inkwash 贡献

中文 · [English](CONTRIBUTING.md)

感谢你考虑为 Inkwash 贡献代码。本项目是一个模块化单体 —— 后端 Spring Boot 4，前端 Vue 3 ——
其设计包含若干刻意为之、且代价高昂难以回退的决策。

**本文件是一份规范性（normative）文档**，描述项目「应当如何被修改」。若当前代码与之存在偏差，
那是代码的缺陷，而不是继续复制偏差的许可。

本文只讲**协作规则**：怎么提、怎么写、什么不能碰。环境搭建、启动方式与配置项以
[根 README](README.zh-CN.md) 与各子项目 README 为准，这里不重复。

## 如何阅读本文件

下面每条规则都带一个标记。它们告诉你你的 PR 实际上会发生什么 —— 这比我们「希望」发生什么更重要：

| 标记 | 含义 |
|---|---|
| 🔒 **强制** | 有工具或测试会拦下你的改动。不修就不会合并。 |
| 📋 **约定** | 无机器校验，但评审会要求你遵守。 |
| ⏳ **尚未建立** | 计划中，但当前无任何自动化。没有任何东西会拦住你。 |

如果你发现自己想违反其中一条，请在动手写代码**之前**开 issue。带着讨论而来的设计变更是受欢迎的；
作为 diff 里一个意外出现的变更则不是。

## 目录

1. [行为准则](#1-行为准则)
2. [动手之前 —— 授权](#2-动手之前--授权)
3. [开发环境](#3-开发环境)
4. [贡献流程](#4-贡献流程)
5. [提交信息](#5-提交信息)
6. [代码风格](#6-代码风格)
7. [架构约束与守卫测试](#7-架构约束与守卫测试)
8. [测试要求](#8-测试要求)
9. [数据库与国际化变更](#9-数据库与国际化变更)
10. [PR 检查清单](#10-pr-检查清单)
11. [安全漏洞](#11-安全漏洞)
12. [尚未自动化的部分](#12-尚未自动化的部分)
13. [许可证](#13-许可证)

---

## 1. 行为准则

⏳ **尚未建立** —— 目前还没有独立的 `CODE_OF_CONDUCT.md`。在项目活跃度足以支撑之前，下列条款直接
生效；届时会迁出为独立文件。

Inkwash 采纳[贡献者公约 v2.1](https://www.contributor-covenant.org/version/2/1/code_of_conduct/code_of_conduct.md)。
概括而言：彼此尊重；预设善意；只评论代码，不针对人；禁止骚扰与人身攻击；接受维护者拒绝你的
贡献是可能的。

举报不当行为请联系 `dyllons@163.com`，举报内容仅维护者可见。我们会为举报人保密。

---

## 2. 动手之前 —— 授权

📋 **约定** · ⏳ **尚未建立**（无 CLA bot）

本项目为**双许可证**：对所有人适用 [GPL-3.0](LICENSE)，同时为无法承担 GPL 传染性义务的机构提供
[商业授权](COMMERCIAL-LICENSE.md)。

你的贡献即视为：

- 以 **GPL-3.0** 授权，且
- 项目可另行按 `COMMERCIAL-LICENSE.md` 中的商业条款提供该贡献。

**动手前请先与你的雇主确认。** 部分雇主要求事先书面批准开源贡献，或要求你保留某些权利。若你的
雇主有此要求，请在写代码**之前**在 issue 中提出。提前理清，远比事后拆解一个已合并的提交容易。

你保留自己贡献的著作权。本项目目前**不要求**签署 CLA。⏳ 计划接入 CLA bot（可能是
`cla-assistant`），因为双许可证结构当前建立在「维护者是唯一版权人」这一假设上 —— 而外部代码一旦
合入，该假设即不再成立。若日后引入 CLA，会提前公告，且不会追溯适用于已合并的工作。

---

## 3. 开发环境

工具链版本、启动命令与配置项见[根 README「三步跑起来」](README.zh-CN.md#三步跑起来)与各子项目
README（[api](inkwash-api/README.zh-CN.md)、[cmd](inkwash-cmd/README.zh-CN.md)、
[site](inkwash-site/README.zh-CN.md)）。本节只列三条协作专属注意：

- 两个后端子项目（`inkwash-api`、`inkwash-cmd`）都自带 Maven wrapper，无需系统级 `mvn`。
- `pnpm test:unit` 是裸 `vitest`，默认进入 watch 模式，CI 式调用会让命令一直挂住；**始终带 `--run`**。
- 开发与测试默认 `dev` profile（H2 + Caffeine），**不要引入让测试依赖 Docker / Testcontainers 的方案**
  （见 [D10](#7-架构约束与守卫测试)）。

---

## 4. 贡献流程

1. **任何非小事，先开 issue。** 设计变更尤其如此 —— 见[§7](#7-架构约束与守卫测试)。
2. **Fork** 本仓库。
3. 从 `main` 切出**分支**：
   ```bash
   git checkout -b feature/my-change
   ```
   前缀使用 `feature/`、`fix/`、`docs/` 或 `refactor/`。
4. **完成改动。** 一次只做一件事。按[§10](#10-pr-检查清单)跑完验证。
5. **发起 PR**，目标分支 `main`。说明改了什么、为什么改，并关联 issue。
6. **响应评审。** 预计一到两轮往返。本项目规模不大，评审基本是对话式的。

**报告你发现的问题，而不是你假设的问题。** 提交缺陷报告时，请附上 Spring profile（`dev` 或
`prod`）、浏览器，以及准确的接口路径。三项齐全的报告才可定位处理；缺了就只是猜测。

---

## 5. 提交信息

📋 **约定** · ⏳ **尚未建立**（无 commitlint，无 git hooks）

使用 [Conventional Commits](https://www.conventionalcommits.org/) 规范：

```
<type>(<scope>): <subject>
```

**type** —— `feat`、`fix`、`docs`、`style`、`refactor`、`perf`、`test`、`build`、`ci`、`chore`

**scope** —— 按项目划分，而非按目录：

| scope | 涵盖 |
|---|---|
| `api` | `inkwash-api` |
| `cmd` | `inkwash-cmd` |
| `site` | `inkwash-admin`、`inkwash-web` |
| `share` | `@inkwash/share` |
| `deps` | 依赖与工具链升级 |
| `docs` | 仅文档 |
| `repo` | `.github/`、`.gitignore`、根配置 |

示例：

```
feat(cms): add article retraction reason field
fix(security): reject expired licence before token refresh
docs(api): correct ArticleState transition table in README
refactor(share): extract common axios interceptor
test(api): cover SortValidator whitelist rejection
```

subject 用祈使句、小写、不加句号，长度控制在 72 字符以内。

**保持提交历史干净。** 一个提交只做一件逻辑上的事。不要把格式化与行为变更混在一起。若某个提交单独看
毫无意义，推送前用 `git rebase -i` 整理掉。

---

## 6. 代码风格

📋 **约定** · 前端部分 🔒 **强制**（由 `oxlint` 与 `oxfmt` 保障）

### 通用

- **UTF-8**，LF 换行。行尾不留空白字符。
- 遵循周边代码风格。当同一文件中出现两种风格时，以此为裁决依据。

### 后端 —— Java

- 使用 **4 空格**缩进。
- 标识符用 `camelCase`，类型用 `PascalCase`。
- SQL 一律 **MyBatis 注解 SQL**（`@Select`/`@Insert`…），不引入 XML mapper。
- 异常用 `BusinessException`（携 HttpStatus + i18n 消息键），消息键同时补进两份 `messages*.properties`。
- 包布局：Controller/参数/视图放 `api`，应用服务放 `service`，SQL 放 `mapper`，实体与状态机放 `domain`。
- **每个新增源文件都要带 GPL 头部。** 从同包下任意文件原样复制：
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
  主源码中几乎每个文件都有，测试文件则少见 —— 与你正在编辑的文件保持一致。
- Javadoc 的 `@author` 与 `@since` 沿用现有写法。`@author` 填你自己的名字，`@since` 填你引入该 API
  时的版本号。
- 中文注释在本代码库中是正常且被预期的。请用周边注释所用的语言来写。

### 前端 —— JavaScript（非 TypeScript）

本 workspace 中没有 `.d.ts` 文件，也没有任何类型定义。请勿在无关的改动中把 TypeScript 引入既有
package。

由 [oxfmt](inkwash-site/.oxfmtrc.json) 🔒 **强制** —— 推送前执行 `pnpm format`。
要点：2 空格缩进、120 列、单引号、必需的分号与尾随逗号、LF 换行。
测试位于与 `src/` 平行的 `tests/` 目录树，而不是与源码放在一起：

```
packages/share/src/utils/format.js
packages/share/tests/utils/format.spec.js   ← 在这里
```

---

## 7. 架构约束与守卫测试

🔒 **强制**（架构测试会让你的构建失败）

规范性设计文档是 [`reference/system-design.md`](reference/system-design.md)：包角色见 §2.1，
依赖规则见 §2.3，关键决策（ADR）见 §4.3。

**模块边界不是装饰。** 后端按业务域分包，依赖方向单向且由测试锁定：

| 包 | 职责 | 禁止依赖 |
|---|---|---|
| `base` | 共享基础设施、跨模块契约 | 任何业务模块（含 `security`） |
| `security` | 认证、授权门禁、License 校验 | `monitor`、`cms` |
| `system` | 用户、用户组、角色、权限、菜单、偏好、公告 | `security` |
| `monitor` | 登录日志、操作审计、指标、健康探针 | `security`、`system`、`cms` |
| `cms` | 参考业务模块 —— 文章、评论、互动 | `monitor` |

`cms` 的存在是为了演示业务模块应有的形态。**你可以整体删除这个包，其余部分依然能构建。**
若要添加业务功能，请在 `cms` **旁边**新建包，而不是伸进 `system`。平台层必须始终对你的业务无知。

跨模块复用一律走 **port / 窄口契约**，而不是直接 import：当前用户经 `base.util.CurrentUserProvider`；
用户总数经 `base.port.UserCountProvider`；发信经 `base.support.mail.MailSenderPort`；登录事件契约在
`base.event`；共享视图在 `base.api.view`。

代价最高的四条 ADR：

| 编号 | 约束 | 若你改动它 |
|---|---|---|
| **D7** | 权限串为 `module:resource:action` | 整个权限体系与全部 `@PreAuthorize` 注解需重写 |
| **D9** | 手写 MyBatis 注解 SQL —— **不用** MyBatis-Plus | 失去方言分支能力；H2 与 MySQL 的日期算子语义不同 |
| **D10** | H2 与 MySQL schema 强制等价 | 测试将开始依赖 Testcontainers 与 Docker |
| **D14** | 事件在事务内同步发布（审计写库除外） | 改为 `AFTER_COMMIT` 会失去原子性，**这不是行为等价改动** |

### 守卫测试

🔒 **强制** —— 它们在 `./mvnw test` 下运行：

| 测试 | 何时失败 |
|---|---|
| `base/domain/BaseLayerBoundaryTest` | `base` 下任何文件 import 了 `security` |
| `base/domain/ModuleDependencyGuardTest` | 违反依赖矩阵中的 import 禁令 |
| `base/domain/MonitorLayerBoundaryTest` | `monitor` 越界依赖业务模块 |
| `base/PackageLayoutTest` | 违反 §2.1 的包职责分离 |
| `base/ComponentWiringTest` | 包迁移能编译通过但破坏了 Spring 上下文装配 |
| `base/SchemaParityTest` | H2 与 MySQL 的 schema 发生漂移 |
| `monitor/api/MethodSecurityPolicyTest` | 接口缺少方法级安全注解 |
| `security/config/CorsWildcardGuardTest` | CORS 允许通配符来源 |

新增模块或引入新的跨模块契约时，把对应禁令**补进 `ModuleDependencyGuardTest`**，而不是只靠口头约定。
`BaseLayerBoundaryTest` 会直接告诉你怎么改：在 `base` 侧声明抽象，由 `security` 反向装配，
而不是向上 import。

---

## 8. 测试要求

后端与前端单元测试均为 🔒 **强制**。命令见 [§10](#10-pr-检查清单)。

- 修缺陷要补一个「不打这个补丁就会失败」的测试（先写 RED，再改实现）。
- 新增接口要补 slice 测试（`@WebMvcTest`）；涉及数据库再加 `@MybatisTest`。
- `cms` 中新增的状态流转要补领域层测试 —— 状态守卫位于领域对象中，在那里验证成本最低。
- 集成测试与单元测试在同一个 `test` 阶段运行（Surefire 已纳入 `*Spec.java`），没有单独的 `verify` 步骤。
- 测试**不得依赖 Docker / Testcontainers**（D10）。
- 规模现状：后端 900+ 用例，前端 40+ spec。
- ⏳ **E2E 尚未建立**：`playwright.config.js` 已就位，但 `e2e/` 目录与用例还不存在。

---

## 9. 数据库与国际化变更

这两类改动最容易「只改一半」，评审会重点看：

**数据库**

1. `database/mysql-schema.sql` 与 `database/h2-schema.sql` **必须同批同步修改**，`SchemaParityTest`
   会校验表/列/索引完全一致。
2. 权限种子（`database/init-data.sql` 的 `sys_permission`）是前后端权限串的唯一事实源
   （`module:resource:action`）；改它需要同步文档与前端资源标签清单。
3. 数据库**不使用外键**，删除/更新关联由应用层显式处理。
4. 涉及表结构的 PR，请在描述里附 `SchemaParityTest` + 相关Spec的本地运行结果。

**国际化**

1. 后端错误消息键存于两份 `messages*.properties`（zh-CN / en），**新增键必须两份都补**；缺失时回退
   英文键是违规。
2. 前端文案在 `packages/share/src/locale`（zh-CN / en），同样双份必补。
3. 用户可见文案禁止硬编码进组件模板（用 `$t`）。

---

## 10. PR 检查清单

**提交前运行（改动哪个项目跑哪个）：**

```bash
# 后端：含 schema 一致性、架构守卫、权限种子校验
cd inkwash-api && ./mvnw test

# cmd：自带 wrapper
cd inkwash-cmd && ./mvnw test

# 前端：静态检查 + 格式化 + 单元测试 + 全部包构建
cd inkwash-site && pnpm lint && pnpm format && pnpm test:unit --run && pnpm -r build
```

自查清单：

- [ ] 上述命令全部通过
- [ ] 新增源文件都带了 GPL 头部
- [ ] Java 用 4 空格缩进；JS/Vue 用 2 空格
- [ ] diff 中没有密钥、凭据或真实授权文件
- [ ] 提交信息符合 [§5](#5-提交信息)
- [ ] 一个 PR 一件事，并说明改了什么、为什么改
- [ ] 如有相关 issue，已关联
- [ ] 触碰了数据库 schema / i18n / 架构边界时，双份同步与守卫测试结果已附在 PR 描述中

**密钥与敏感信息红线**（无论测试、截图还是日志，一律不得进入仓库或 PR）：

- 签发私钥 / 公钥 PEM 文件（`*.pem`，已在 `.gitignore`）；
- `AUTH_JWT_SECRET`、`MYSQL_PASSWORD`、`REDIS_PASSWORD`、`LICENSE_PUBLIC_KEY`、
  `INKWASH_PRIVATE_KEY`、`INKWASH_PUBLIC_KEY` 等环境变量值；
- GitHub OAuth 客户端凭据；生产环境的 IP / 域名 / 内部路径。
- 随包 `inkwash-api/src/main/resources/license.dat` 是供开箱即用的试用授权：**不要替换、不要重签后提交**，
  除非你在做授权体系演进并已在 issue 里对齐方案。

推送前确认没有暂存私有内容：

```bash
git status --short
git diff --cached --stat
```

请不要改动 `.github` 目录下的文件（`CODEOWNERS` 负责评审路由，改动会绕过既定流程）。

---

## 11. 安全漏洞

⏳ **尚未建立** —— 目前还没有独立的 `SECURITY.md`。

**请不要为安全漏洞开公开 issue。** 请私下联系 `dyllons@163.com`，并附上：受影响的版本或 commit、
所在组件（`inkwash-api`、`inkwash-cmd`、`inkwash-site`）、复现步骤，以及你观察到的实际影响。

请给维护者留出合理的修复发布时间，再进行公开披露。请勿针对他人部署进行测试，也请勿访问你无权
访问的数据。

---

## 12. 尚未自动化的部分

📋 一份诚实的清单，以免评审时有任何一项让你措手不及。全部为 ⏳。

- **没有 CI。** 仓库中没有任何 GitHub Actions workflow。不会有任何东西在你的 PR 上自动运行。
  请本地执行[检查清单](#10-pr-检查清单)。
- **没有 commit lint。** 提交信息靠人工评审。
- **没有 git hooks。** 没有 pre-commit 格式化，没有 husky。
- **没有 PR 模板。** 也没有 issue 模板。
- **`CODEOWNERS` 并不阻止合并。** `.github/CODEOWNERS` 会把 `.github/`、Java、XML、Gradle/TOML、YAML、
  兜底的全部其余路径以及 `.github/sponsor/*.png` 的评审请求路由给 @rui-link；它只是*发起*评审，不会拦截合并。

---

## 13. 许可证

**GNU General Public License v3.0** —— 完整文本见 [`LICENSE`](LICENSE)。
面向无法承担 GPL 传染性义务的机构的商业条款见
[`COMMERCIAL-LICENSE.md`](COMMERCIAL-LICENSE.md)。

贡献内容以 GPL-3.0 接受，项目可另行按商业条款提供。贡献前请先阅读
[§2](#2-动手之前--授权)。

---

以上任何章节都不涵盖的问题？开 issue 即可。
