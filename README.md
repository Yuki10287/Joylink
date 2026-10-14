# JoyLink｜Switch 卡带租赁平台

JoyLink 是单店运营的 Switch 卡带租赁平台，提供游戏查询、在线租赁、订单履约和运营管理功能。

## 当前规格

- [需求基线 1.0](docs/requirements.md)：项目目标、范围和核心规则。
- [SRS 1.0](docs/requirements/srs.md)：开发与测试的行为依据。
- [验收场景 1.0](docs/requirements/acceptance.md)：测试设计与功能演示。
- [文档导航](docs/README.md)：配套事项、运行说明和历史资料入口。

## 当前实现

**本分支状态：**为后端重写移除了旧 Java 源码、Mapper XML 和测试代码，配置、Maven/Docker 工程文件、SQL 与前端保留。新后端尚未编写，当前不能启动或完成前后端联调；以下实现与运行说明记录清理前的状态。

已整合 main 的统一会话检查、支付重试修复、订单分页、管理员发货、SMTP 邮件及手动重试、顾客确认收货和网站导航。后端沿用 rebuild 的模块目录、MyBatis-Plus、YAML 和 Docker 配置；旧接口及开发证据继续保存在历史归档。

当前实现仍使用旧版 16 表、邮箱登录、3/7/14 天租期和支付时扣库存。下述流程及 SRS 1.0 是待逐步落实的目标，不代表这些新规则已经实现；Spring Security/CSRF、确认幂等、建单预占及后台任务仍待相应业务切片完成。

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
