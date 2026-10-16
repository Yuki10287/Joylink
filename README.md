# JoyLink｜Switch 卡带租赁平台

JoyLink 是单店运营的 Switch 卡带租赁平台，提供游戏查询、在线租赁、订单履约和运营管理功能。

## 当前规格

- [需求基线 1.1](docs/requirements.md)：项目目标、范围和核心规则。
- [SRS 1.1](docs/requirements/srs.md)：开发与测试的行为依据。
- [验收场景 1.1](docs/requirements/acceptance.md)：测试设计与功能演示。
- [文档导航](docs/README.md)：配套事项、运行说明和历史资料入口。

## 当前实现

后端已按目标 12 表实现账户、目录库存、租赁订单、邮件 HTTP API 接入及运营查询，并提供统一响应、安全控制与 OpenAPI。前端仍沿用旧接口约定，尚未完成新后端对接。

初始化 SQL 与目录演示数据已按 12 表设计更新，仅供新空库使用；已有数据库未迁移。后端验证使用一次性 MySQL 和本地模拟邮件服务，不调用真实邮件平台；前后端完整验收与真实平台联调需要分别进行。具体入口与边界见 [后端说明](backend/README.md)及[数据库说明](deploy/mysql/README.md)。

## 目标业务流程

浏览与查询 → 租赁车 → 创建订单并预扣库存 → 模拟支付 → 发货及邮件通知 → 确认收货 → 提交整单归还 → 管理员确认完成。

## 运行入口

| 目录 | 说明 |
| --- | --- |
| [deploy](deploy/README.md) | Docker 开发数据库、完整联调环境、健康检查和数据加载。 |
| [backend](backend/README.md) | 后端环境、配置与启动说明。 |
| [frontend](frontend/README.md) | 前端启动与构建说明。 |
| [deploy/mysql](deploy/mysql/README.md) | 共享建表脚本与本地演示数据。 |

现有代码按 SRS 1.1 逐步对齐，功能完成情况以实际验证为准。旧需求、设计、接口及开发过程统一收录于[历史文档归档](docs/archive/README.md)，仅供讨论与追溯。
