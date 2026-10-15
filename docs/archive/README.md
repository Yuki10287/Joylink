# 历史文档归档

这里集中保存旧需求、旧设计、原型说明及开发记录，仅供讨论与追溯。当前开发与验收使用[需求基线 1.0](../requirements.md)、[SRS 1.0](../requirements/srs.md)和[验收附录](../requirements/acceptance.md)。

## 需求讨论

| 文档 | 内容 |
| --- | --- |
| [早期需求基线](requirements/requirements-before-v1.0.md) | 1.0 定稿前的功能设想。 |
| [历史 SRS](requirements/srs-v0.31.md) | 逐项讨论阶段的规格。 |
| [历史问题记录](requirements/open-questions-v0.31.md) | 方案、确认过程与决策沿革。 |

## 旧设计与接口

| 文档 | 内容 |
| --- | --- |
| [数据库设计](design/database-design.md) | 早期表结构、订单状态及事务设计。 |
| [旧版后端 API 汇总](design/legacy-backend-api.md) | 按删除旧代码前的 `374546c` 源码核对的 26 个业务接口、请求响应和错误码。 |
| [游戏目录接口](design/catalog-api.md) | 目录查询与筛选约定。 |
| [认证接口](design/auth-api.md) | 账户与会话约定。 |
| [地址接口](design/address-api.md) | 地址及默认地址约定。 |
| [租赁车接口](design/cart-api.md) | 旧租期及租赁车约定。 |
| [订单接口](design/order-api.md) | 旧版建单、订单查询、发货、邮件及确认收货约定。 |
| [模拟支付接口](design/payment-api.md) | 早期支付记录及库存处理约定。 |
| [支付宝沙箱原型说明](design/alipay-sandbox.md) | 范围外独立原型的历史运行说明；代码保留于本地 prototype/。 |

旧设计中仍保留固定租期、支付时扣库存、独立支付记录等历史方案，其含义以记录当时的上下文理解。

## 过程与环境记录

| 文档 | 内容 |
| --- | --- |
| [项目讨论记录](records/development-history.md) | 早期讨论、路径与实现过程。 |
| [开发记录](records/development-log.md) | 当时记录的实现与验证结果。 |
| [AI 使用记录](records/ai-usage-log.md) | 当时各阶段的辅助记录。 |
| [环境检查](records/environment.md) | 历史机器与工具环境。 |
| [原首页快照](records/readme-before-archive.md) | 本次整理前的进度、方案和文档入口。 |

main 的 2026-10-12 浏览器验收截图保留在 [evidence](records/evidence/)；按当时的旧业务规则理解，不作为 SRS 1.0 的验收证据。

归档保留原日期和正文，调整了目录、文件链接及历史标识。历史环境、测试结果和进度按其记录日期理解。
