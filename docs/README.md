# 文档导航

## 当前规格

| 文档 | 用途 |
| --- | --- |
| [需求基线 1.0](requirements.md) | 项目目标、范围和核心规则。 |
| [SRS 1.0](requirements/srs.md) | 开发与测试的行为依据。 |
| [验收场景 1.0](requirements/acceptance.md) | 具体测试场景及预期结果。 |
| [配套事项与决策索引](requirements/open-questions.md) | 交付准备、需求追溯和编号管理。 |

## 系统设计

| 文档 | 用途 |
| --- | --- |
| [系统架构设计](design/system-architecture.md) | 总体架构与技术选型，含安全、后台任务、部署拓扑及 ADR。 |
| [公共响应与异常规范](design/response-and-error-contract.md) | 响应字段、分页、错误码、字段校验提示及异常处理范围；不包含具体 API 设计。 |
| [认证与账户基础接口](design/auth-and-account-api.md) | 注册、登录、退出、本人资料、改密、CSRF、会话版本与管理员初始化。 |
| [地址管理接口](design/address-api.md) | 本人多地址维护、字段校验、归属与操作记录。 |
| [目录与库存接口](design/catalog-and-inventory-api.md) | 公开目录、分类和游戏管理、总库存调整及内部占用与释放。 |
| [租赁车、下单与支付取消接口](design/checkout-and-order-api.md) | 确认内容绑定、建单快照、模拟支付、取消、到期扫描与订单查询。 |
| [操作记录服务](design/operation-log-service.md) | 业务事务内追加记录、调用字段与隐私边界。 |

## 运行说明

- [Docker 开发与联调](../deploy/README.md)
- [后端](../backend/README.md)
- [前端](../frontend/README.md)
- [数据库初始化与演示数据](../deploy/mysql/README.md)

运行说明随对应代码维护，业务行为按 SRS 1.0 实现和验收。

## 验证记录

- [2026-10-14 工程重构](verification/2026-10-14-engineering-refactor.md)：枚举、分层、MyBatis-Plus、前端 TypeScript/模块拆分，以及数据库迁移暂缓依据。
- [2026-10-14 main 代码整合](verification/2026-10-14-main-integration.md)：此前整合范围、实际测试及尚未实现的目标规则。

## 代码约束与评估

- [通用编码与协作约束](reviews/coding-constraints.md)：近期编码要求，适用于新功能和日常修改。
- [JoyLink 旧代码不足](reviews/legacy-code-assessment.md)：代码证据、当前状态与评价边界。

## 历史资料

[归档索引](archive/README.md)统一收录旧需求、旧设计、接口约定和过程记录，仅供讨论与追溯。原始参考材料和独立原型分别保留在本地 refs/ 与 prototype/。
