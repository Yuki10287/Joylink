# JoyLink｜Switch 卡带租赁平台

**版本：** 1.2 · **更新日期：** 2026-10-17

JoyLink 是单店运营的 Switch 卡带租赁平台，提供游戏查询、在线租赁、订单履约和运营管理功能。Web 顾客端与管理端共用一个 Vue 工程，后端采用 Spring Boot 模块化单体，业务数据保存在 MySQL。

## 业务范围

顾客可以浏览卡带、维护资料和地址、管理租赁车、下单及处理本人订单。管理员负责目录与库存、订单履约、发货邮件和运营查询。支付与退款均为模拟操作。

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
