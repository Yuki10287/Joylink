# JoyLink｜Switch 卡带租赁平台

**版本：** 1.8 · **更新日期：** 2026-12-07

JoyLink 是单店运营的 Switch 卡带租赁平台，提供游戏查询、在线租赁、订单履约和运营管理功能。Web 顾客端与管理端共用一个 Vue 工程，后端采用 Spring Boot 模块化单体，业务数据保存在 MySQL。

## 业务范围

顾客可以浏览卡带、维护资料和地址、管理租赁车、下单及处理本人订单。管理员负责目录与库存、订单履约、发货邮件、客户资料维护及运营查询；可在客户详情查看真实租赁订单和上线后积累的浏览记录。支付与退款均为模拟操作。

浏览与查询 → 租赁车 → 建单并预扣库存 → 模拟支付 → 发货及邮件通知 → 确认收货 → 整单归还 → 管理员确认完成。

## 规格与设计

- [需求基线](docs/requirements.md)：项目目标、范围和核心规则。
- [SRS](docs/requirements/srs.md)：正式业务行为。
- [验收场景](docs/requirements/acceptance.md)：具体场景与预期结果。
- [系统架构](docs/design/system-architecture.md)：技术选择、模块职责、依赖和部署边界。
- [文档导航](docs/README.md)：详细设计、界面约定和历史资料。

## 开发与运行

| 文档 | 内容 |
| --- | --- |
| [部署说明](deploy/README.md) | 本机配置、Docker 环境、启动与停止、持久化目录。 |
| [后端说明](backend/README.md) | 代码组织、接口文档、管理员初始化与测试命令。 |
| [前端说明](frontend/README.md) | 页面入口、工程组织、开发与构建。 |
| [数据库说明](deploy/mysql/README.md) | 建表、演示数据导入及开发库重建。 |

## 持续集成与部署

[GitHub Actions 工作流](.github/workflows/CICD.yml) 在推送和 PR 创建或更新时检测变更范围，按需运行以下检查：

| 检查名称 | 内容 |
| --- | --- |
| `Backend tests and package` | Java 17；执行 `bash backend/test-mysql.sh`，使用 Maven Wrapper 和一次性 MySQL 8.0 运行后端测试并打包。 |
| `Frontend tests and build` | Node.js 24；执行 `npm ci`、Vitest 测试和 `npm run build`（已包含 TypeScript 检查）。 |

`frontend/` 下的非 Markdown 文件触发前端检查；`backend/` 下的非 Markdown 文件及 `deploy/mysql/**/*.sql`（包含索引增量）、`deploy/dev/*.sql` 触发后端检查；修改工作流本身时检查两端。纯文档改动只执行变更检测。

推送到 `main` 且本次触发的检查全部通过后，使用现有 Dockerfile 构建并发布受影响组件的镜像；PR 和其他分支只执行检查。镜像地址如下，仓库所有者名称转换为小写：

- `ghcr.io/<仓库所有者>/joylink-backend:latest`
- `ghcr.io/<仓库所有者>/joylink-frontend:latest`

发布使用 GitHub 自动提供的 `GITHUB_TOKEN`。镜像发布成功后，工作流通过 SSH 进入服务器的 `~/joylink`，仅拉取并更新本次发布的前端或后端容器，等待健康检查通过。SSH Secrets 和服务器准备步骤见[自动部署配置](deploy/README.md#自动部署cd)。结果查看 Actions 日志；通过检查不代表完成全部业务验收。
