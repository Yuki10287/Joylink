# 文档导航

## 当前规格

| 文档 | 用途 |
| --- | --- |
| [需求基线 1.1](requirements.md) | 项目目标、范围和核心规则。 |
| [SRS 1.1](requirements/srs.md) | 开发与测试的行为依据。 |
| [验收场景 1.1](requirements/acceptance.md) | 具体测试场景及预期结果。 |
| [配套事项与决策索引](requirements/open-questions.md) | 交付准备、需求追溯和编号管理。 |

## 系统设计

| 文档 | 用途 |
| --- | --- |
| [系统架构设计](design/system-architecture.md) | 总体架构与技术选型，含安全、后台任务、部署拓扑及 ADR。 |
| [数据库模型、事务与并发设计](design/database-transactions.md) | 12 表模型、数据归属、事务、锁与幂等规则。 |
| [公共响应与异常规范](design/response-and-error-contract.md) | 响应字段、分页、错误码、字段校验提示及异常处理范围；不包含具体 API 设计。 |
| [操作记录服务](design/operation-log-service.md) | 业务事务内追加记录、管理员只读查询、调用字段与隐私边界。 |

HTTP 接口文档由 Springdoc 从代码生成 OpenAPI，通过 Swagger UI 查看；不另行维护 Markdown 接口清单。访问入口见[后端接口文档说明](../backend/README.md#接口文档)。

## 运行说明

- [Docker 开发与联调](../deploy/README.md)
- [后端](../backend/README.md)
- [前端](../frontend/README.md)
- [数据库初始化与演示数据](../deploy/mysql/README.md)
- [邮件 HTTP API 接入](integrations/mail-api.md)：第三方协议、私有配置、管理员操作与不消耗额度的本地测试边界。

运行说明随对应代码维护，业务行为按 SRS 1.1 实现和验收。

## 验证记录

- [2026-10-16 后端实现核对](verification/2026-10-16-backend-completion.md)：需求对应实现、MySQL/本地邮件 HTTP 测试、真实 JAR 重启检查及验收边界。
- [2026-10-14 工程重构](verification/2026-10-14-engineering-refactor.md)：枚举、分层、MyBatis-Plus、前端 TypeScript/模块拆分，以及数据库迁移暂缓依据。
- [2026-10-14 main 代码整合](verification/2026-10-14-main-integration.md)：此前整合范围、实际测试及尚未实现的目标规则。

## 代码约束与评估

- [通用编码与协作约束](reviews/coding-constraints.md)：近期编码要求，适用于新功能和日常修改。
- [JoyLink 旧代码不足](reviews/legacy-code-assessment.md)：代码证据、当前状态与评价边界。

## 历史资料

[归档索引](archive/README.md)统一收录旧需求、旧设计、接口约定和过程记录，仅供讨论与追溯。原始参考材料和独立原型分别保留在本地 refs/ 与 prototype/。
