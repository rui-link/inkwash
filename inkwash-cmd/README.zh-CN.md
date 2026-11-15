# Inkwash CMD

<p align="center">
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Java-25-orange?style=flat-square&logo=openjdk&logoColor=white" alt="Java 25"/></a>
  <a href="https://github.com/rui-link/inkwash"><img src="https://img.shields.io/badge/Picocli-4.7.7-4051B5?style=flat-square" alt="Picocli 4.7.7"/></a>
  <a href="#"><img src="https://img.shields.io/badge/%E7%A6%BB%E7%BA%BF%E7%AD%BE%E5%8F%91-%E2%9C%93-green?style=flat-square" alt="离线签发"/></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-informational?style=flat-square" alt="License GPL-3.0"/></a>
</p>

中文 · [English](README.md)

`inkwash-cmd` 是 **Inkwash** 的离线授权工具：一个跨平台 Java 命令行程序，负责生成 RSA 密钥对、签发 `license.dat` 授权文件、校验授权以及打印本机机器码。它与 [`inkwash-api`](../inkwash-api/README.zh-CN.md) 共享 License 数据格式与验签逻辑。

## 技术栈

| 组件 | 版本 / 说明 |
|-----------|------------------|
| Java | 25 |
| CLI 框架 | Picocli 4.7.7 |
| JSON | Jackson（tools.jackson）3.x |
| 输出 | Jansi 2.4.3（ANSI 颜色） |
| 日志 | SLF4J（api + simple） |

## 功能特性

- **离线工作流**：签发机不联网，目标机器无网络也可以完成授权交付。
- **机器码绑定**：对授权文件绑定目标机器指纹（软绑定），防止一份授权无限复制。
- **多版本体系**：`personal`（30 用户）/ `professional`（100 用户）/ `enterprise`（不限）/ `trial`（10 用户）。
- **验签即交付**：`validate` 使用交付公钥验签，与后端 API 同规则。

## 构建

```bash
cd inkwash-cmd
mvn clean package -DskipTests
```

生成可执行 JAR `target/inkwash-cmd-0.5.1.jar`（需要安装 JDK 25 与 Maven ）。

## 子命令

| 子命令 | 作用 | 主要参数（源码 `@Option` 逐字核对） |
| --- | --- | --- |
| `--help` | 打印使用说明 | 无参数 |
| `keygen` | 生成 RSA 密钥对并写 PEM 文件 | `-k/--private-key-file <PATH>`、`--public-key-file <PATH>`、`--force` |
| `generate` | 读取私钥并签发 license 信封 `{content, signature}` | 详情见 [授权签发](#授权签发) |
| `validate` | 校验授权文件，输出 `signatureValid`、时间维度、机器码匹配等结果 | `--license <FILE>`、`--public-key-file <PATH>`（或 `INKWASH_PUBLIC_KEY`）、`-m/--machine <CODE>` |
| `machine-code`（别名 `info`） | 打印本机机器码（32 位连续 hex） | 无参数 |

## 授权签发

```bash
# 1. 查目标机器的机器码（发给客户执行，或由运维报告）
java -jar inkwash-cmd-0.5.1.jar machine-code

# 2. 管理员在**离线签发机**上签发授权（示例：professional 版、绑定客户机器码）
java -jar inkwash-cmd-0.5.1.jar generate \
  --holder "Company." \
  --email user@example.com \
  --edition professional \
  --machine <32位hex机器码> \
  --private-key-file inkwash-private-key.pem \
  --output license.dat
```

其他关键参数（全部命令行可达）：

| 参数 | 说明 |
| --- | --- |
| `-t/--type PERMANENT \| TRIAL` | 授权类型 |
| `-d/--days <N>` | 写入 `expirationDate` 的有效期天数（仅记录；0 = 永久；TRIAL 默认 30；**运行时不强制校验**） |
| `-u/--users <N>` | 最大用户数（0 = 按 edition 默认） |
| `-s/--subject` | 授权主体名（默认 `Inkwash`） |
| `--output <FILE>` | 写入文件而非标准输出；默认拒绝覆盖已有文件，需显式 `--force` |
| `--force` | 允许 `--output` 覆盖已有文件 |
| `--json` | 输出单个机读 JSON 对象（holder、日期、modules、`keyId`、license/output），便于签发审计 |
| `--features` | 功能白名单（逗号分隔，运行时当前为记录字段，见下节边界） |
| `--machine-auto` | 绑定**签发机本机**机器码（适合本地演示） |
| `INKWASH_PRIVATE_KEY` / `INKWASH_PUBLIC_KEY` | 环境变量方式传密钥，替代 `--*-file` 参数 |

### 环境变量与优先级

- **传密钥只有两种方式**：`--private-key-file` / `--public-key-file` 路径参数，或环境变量 `INKWASH_PRIVATE_KEY` / `INKWASH_PUBLIC_KEY`（Base64 secrets，非 PEM 文件路径）。两者同时给出时**`--*-file` 路径参数优先**。
- 后端部署侧是另一套名字：`inkwash-api` 通过 `LICENSE_PUBLIC_KEY` 环境变量覆盖内置公钥（Spring 属性 `license.public-key`），与 CLI 无关。

## 授权校验边界

- `license.dat` 的**到期时间（`expirationDate`）为记录字段**：当前版本不在启动时强制校验（设计决策，CLI 端与 API 端同一规则）。如需到期策略，交付前以合同交付约定为准。
- `validate` 校验的是“**能被调用方提供公钥验证通过**”，无法证明“由官方签发”；把信任回归锚在被交付方使用的公钥指纹上（流程见上）。
- 机器码为指纹哈希软绑定，可用于正式授权交付场景的成本控制（不承诺对抗硬件伪造）。`system`/`cms`/`monitor` 的接口授权由 API 端的公钥安装 + License 拦截器执行。

## 启用授权校验

- 在 API 主机上设置 `LICENSE_PUBLIC_KEY`，使其能够校验你的签名。
- 将已签署的 `license.dat` 放到 API 类路径上（`inkwash-api/src/main/resources/license.dat`）。
  仓库内置了一份本地开发授权；请用你自己签署的文件替换后重启 API 即可。

## 安全须知

**密钥是授权体系的唯一价值承载，如果泄漏，任何人不花钱都可以生成同款授权文件。**

1. **私钥绝不在签发机以外的任何机器**：签发机建议离线/隔离环境；`keygen` 写入 PEM 后会尝试收紧文件权限为属主只读（POSIX 平台），生成结果**必须离线备份，绝不提交进 git** —— 根 `.gitignore` 已按 `*.pem` 全局拒绝入库。
2. `INKWASH_PRIVATE_KEY` 这类环境变量有被 shell 历史与进程列表读取的风险，交付脚本优先用 `--private-key-file`。
3. `keygen` 默认输出路径 `./inkwash-private-key.pem`（相对当前工作目录），**不要在任何 git 工作区内执行 keygen**。
4. 对外交付时只提供 `license.dat` 与公钥（`INKWASH_PUBLIC_KEY` 或公钥 PEM），**切勿**把私钥传给客户。运行时按需将公钥覆盖部署到后端（`LICENSE_PUBLIC_KEY` 环境变量，见 `inkwash-api/README.zh-CN.md`）。

## License

本项目基于 [GPL-3.0](../LICENSE) 发布。商业使用可以通过联系作者获得不同等级的授权（见根 README 的商业授权说明）。
