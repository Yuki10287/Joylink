# 文档导航

**版本：** 1.10 · **更新日期：** 2026-10-17

## 当前规格

| 文档 | 用途 |
| --- | --- |
| [需求基线 1.5](requirements.md) | 项目目标、范围和核心规则。 |
| [SRS 1.12](requirements/srs.md) | 开发与测试的行为依据，含默认地址、必填封面和简介。 |
| [验收场景 1.12](requirements/acceptance.md) | 73 个具体场景及预期结果；新增 AC-85/86。 |
| [配套事项与决策索引 1.3](requirements/open-questions.md) | 交付准备、需求追溯和编号管理，决策至 DEC-043。 |

## 系统设计

| 文档 | 用途 |
| --- | --- |
| [系统架构设计 1.5](design/system-architecture.md) | 总体架构与技术选型，含安全、后台任务、公开封面存储、部署拓扑及 ADR。 |
| [界面设计约定 1.0](../DESIGN.md) | 已确认的配色、布局、文案、动效和交互原则，以及顾客端与管理端的应用边界。 |
| [数据库模型、事务与并发设计 1.6](design/database-transactions.md) | 12 表模型、默认地址和游戏资料字段、数据归属、事务、锁与幂等规则。 |
| [公共响应与异常规范](design/response-and-error-contract.md) | 响应字段、分页、错误码、字段校验提示及异常处理范围；不包含具体 API 设计。 |
| [操作记录服务](design/operation-log-service.md) | 业务事务内追加记录、管理员只读查询、调用字段与隐私边界。 |

HTTP 接口文档由 Springdoc 从代码生成，可通过 Swagger UI 查看，也可使用仓库中的 [OpenAPI YAML（契约 1.3）](generated/openapi.yaml)。访问入口与导出方式见[后端接口文档说明](../backend/README.md#接口文档)；不另行维护 Markdown 接口清单。需求、设计和 API 契约按各自内容修订，版本号不代表应用发布版本或验收通过状态。

## 运行说明

- [Docker 开发与联调](../deploy/README.md)
- [后端](../backend/README.md)
- [前端](../frontend/README.md)
- [数据库初始化与演示数据](../deploy/mysql/README.md)
- [邮件 HTTP API 接入](integrations/mail-api.md)：第三方协议、私有配置、管理员操作与不消耗额度的本地测试边界。

运行说明随对应代码维护，业务行为按当前 SRS 实现和验收。

## 编码与验证约束

[通用编码与验证约束](reviews/coding-constraints.md)规定分层、框架使用、事务、安全及测试要求。可重复执行的验证命令见各模块运行说明，设计文档不记录实现进度或单次测试结果。

## 历史资料

[归档索引](archive/README.md)只保留早期需求基线、旧数据库设计和重写前的后端 API 汇总，用于理解旧模型与接口。已清理的讨论草稿、开发日志和阶段验证记录可从 Git 历史查阅。
