# Inkwash 架构图说明

本目录保存系统设计文档（[`reference/system-design.md`](../system-design.md)）引用的 PNG 导出图。
draw.io 源文件由维护者本地保管，不随仓库发布；需要修改图时请通过 issue 讨论。

## 文件清单

| 文件 | 图名 | 用途 |
| --- | --- | --- |
| `architecture.png` | 总体架构（系统上下文优化版） | 系统边界、角色、前端、后端、数据与外部依赖的整合视图 |
| `01-system-context.png` | 系统上下文图 | 系统边界、角色、前端、后端、数据与外部依赖 |
| `02-module-architecture.png` | 模块架构与依赖规则 | 五个后端模块的职责、依赖方向与架构守卫 |
| `03-request-pipeline.png` | 请求处理链路 | 一次 API 请求从过滤器到方法鉴权、异常出口的顺序 |
| `04-auth-sequence.png` | 登录与刷新时序 | 四类登录策略、Token 签发/轮换、登录事件与刷新流程 |
| `05-permission-model.png` | 权限模型 | user → group → role → permission 授权链路与权限串映射 |
| `06-article-state.png` | 文章状态机 | CMS 文章六种状态、流转动作与触发角色 |
| `07-deployment.png` | 部署拓扑 | 生产与开发两套运行环境 |
| `08-data-er.png` | 核心数据 ER | 24 张表按四个数据域的组织与核心关联 |

## 编辑约定

- 画布均为 10px 网格，移动元素时保持网格对齐，避免连线出现斜折。
- 颜色语义：蓝 = 请求/身份，橙 = 业务/过滤，绿 = 认证/成功，紫 = MVC/数据，黄 = License/菜单，红 = 权限/异常。
- 连线标签统一放在线上方或右侧，并使用白色背景，避免与图形文字重叠。
- 改图后同步重新导出 PNG 覆盖本目录，并在同一 PR 中更新 `system-design.md` 的图引用与相关文字。

## 导出

使用 draw.io CLI 导出（`--disable-gpu` 避免偶发 GPU 缓存错误导致导出静默失败）：

```powershell
& "draw.io.exe" --disable-gpu -x -f png --width 1600 -o "reference/diagrams/01-system-context.png" "<图源>.drawio"
```

本目录是发布用导出集；产品截图（`reference/images/inkwash-*.png`）为人工截取维护，不随本目录导出。
