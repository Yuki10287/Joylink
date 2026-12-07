# 文档导航

**版本：** 1.22 · **更新日期：** 2026-12-07

## 当前规格

| 文档 | 用途 |
| --- | --- |
| [需求基线 1.6](requirements.md) | 项目目标、范围和核心规则。 |
| [SRS 1.18](requirements/srs.md) | 系统业务行为与非功能要求。 |
| [验收场景 1.18](requirements/acceptance.md) | 具体场景、操作和预期结果。 |
| [配套事项与决策索引 1.4](requirements/open-questions.md) | 交付准备、需求决策及其追溯关系。 |

## 系统设计

| 文档 | 用途 |
| --- | --- |
| [系统架构设计 1.11](design/system-architecture.md) | 技术选择、模块职责与依赖、部署边界及架构决策。 |
| [界面设计约定 1.5](../DESIGN.md) | 已确认的配色、布局、文案、动效和交互原则，以及顾客端与管理端的应用边界。 |
| [数据库模型、事务与并发设计 1.7](design/database-transactions.md) | 表结构、数据归属、事务、锁与幂等规则。 |
| [公共响应与异常规范](design/response-and-error-contract.md) | 响应字段、分页、错误码、字段校验提示及异常处理范围；不包含具体 API 设计。 |
| [操作记录服务](design/operation-log-service.md) | 业务事务内追加记录、管理员只读查询、调用字段与隐私边界。 |

HTTP 接口由代码生成，可通过 Swagger UI 或仓库中的 [OpenAPI YAML（契约 1.7）](generated/openapi.yaml)查看。访问入口与导出方式见[后端接口文档说明](../backend/README.md#接口文档)；不另行维护 Markdown 接口清单。需求、设计和 API 契约分别维护版本。

## 运行说明

- [开发、联调与服务器部署](../deploy/README.md)
- [后端](../backend/README.md)
- [前端](../frontend/README.md)
- [数据库初始化与演示数据](../deploy/mysql/README.md)
- [邮件 HTTP API 接入](integrations/mail-api.md)：第三方协议、私有配置、管理员操作与不消耗额度的本地测试边界。

运行说明随对应代码维护，业务行为按当前 SRS 实现和验收。

## 编码与验证约束

[通用编码与验证约束](reviews/coding-constraints.md)规定分层、框架使用、事务、安全及测试要求。可重复执行的验证命令见各模块运行说明，设计文档不记录实现进度或单次测试结果。

## 历史资料

[归档索引](archive/README.md)只保留早期需求基线、旧数据库设计和重写前的后端 API 汇总，用于理解旧模型与接口。讨论与开发过程可从 Git 历史查阅。
