# JoyLink｜Switch 卡带租赁平台

JoyLink 是单店运营的 Switch 卡带租赁平台，提供游戏查询、在线租赁、订单履约和运营管理功能。

## 当前规格

- [需求基线 1.0](docs/requirements.md)：项目目标、范围和核心规则。
- [SRS 1.0](docs/requirements/srs.md)：开发与测试的行为依据。
- [验收场景 1.0](docs/requirements/acceptance.md)：测试设计与功能演示。
- [文档导航](docs/README.md)：配套事项、运行说明和历史资料入口。

## 当前实现

本分支已移除旧后端业务代码，按模块建立目录，并补齐启动入口、基础配置及目标 12 表的 Entity、Mapper。基础应用可启动并提供健康检查和 OpenAPI；账户与租赁业务尚未实现，前端目前仍沿用旧接口约定，不能完成业务联调。

初始化 SQL 与目录演示数据已按 12 表设计更新，仅供新空库使用；已有数据库未迁移。基础配置与持久层测试不代表已通过新 SRS 的登录、建单预占、幂等或后台业务任务验收。具体入口与边界见 [后端说明](backend/README.md)及[数据库说明](database/README.md)。

## 目标业务流程

浏览与查询 → 租赁车 → 创建订单并预扣库存 → 模拟支付 → 发货及邮件通知 → 确认收货 → 提交整单归还 → 管理员确认完成。

## 运行入口

| 目录 | 说明 |
| --- | --- |
| [deploy](deploy/README.md) | Docker 开发数据库、完整联调环境、健康检查和数据加载。 |
| [backend](backend/README.md) | 后端环境、配置与启动说明。 |
| [frontend](frontend/README.md) | 前端启动与构建说明。 |
| [database/fixtures](database/fixtures/README.md) | 本地联调数据说明。 |

现有代码按 SRS 1.0 逐步对齐，功能完成情况以实际验证为准。旧需求、设计、接口及开发过程统一收录于[历史文档归档](docs/archive/README.md)，仅供讨论与追溯。
