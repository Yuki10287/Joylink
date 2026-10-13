# JoyLink 数据库设计

> 历史资料，仅供讨论与追溯；开发与验收以 [SRS 1.0](../../requirements/srs.md) 为准。原位置：docs/database-design.md。

版本：v0.1（2026-09-18）

状态：已确认的第一版逻辑设计；第一版建表脚本已于 2026-09-18 在本机 MySQL 8.0.46 完成首次初始化和结构核验。

## 1. 设计边界

数据库面向单店经营的 Switch 卡带租赁主流程：用户选择统一租期、提交订单、模拟支付、平台发货、用户确认收货、申请归还、管理员确认归还。第一版不保存单张实体卡带编号，不接入真实支付或快递接口，也不记录返程物流。

采用以下已确认约定：

- 使用邮箱登录；访客不建立账户记录。
- 一款游戏只有一个主分类，但可以支持多种语言。
- 每名顾客只有一个活动租赁车，整个租赁车和订单共用 3、7 或 14 天租期。
- 同一款游戏在同一租赁车和订单中最多出现一次。
- “管理员确认归还”后订单直接进入 `COMPLETED`，不再增加独立的“已归还”状态。
- 用户行为、管理员操作和系统行为统一记录在 `operation_log`，通过 `log_type` 区分。

## 2. 表及职责

| 表 | 作用 | 关键约束 |
| --- | --- | --- |
| `user_account` | 顾客和管理员账户 | 邮箱唯一；角色和状态受限；只保存密码哈希 |
| `user_address` | 顾客常用收货地址 | 从属于账户；默认地址唯一性由业务事务保证 |
| `category` | 游戏主分类 | 名称唯一；使用启用状态代替随意物理删除 |
| `game` | 游戏目录与租赁价格 | 单分类；非负日租金和押金；上下架及软删除 |
| `supported_language` | 可筛选的语言字典 | 语言代码和名称唯一 |
| `game_language` | 游戏与语言的多对多关系 | `(game_id, language_id)` 唯一 |
| `game_inventory` | 按游戏款式统计库存 | `0 <= available_quantity <= total_quantity` |
| `rental_cart` | 顾客的活动租赁车 | 每人唯一；租期只能为 3、7 或 14 天 |
| `rental_cart_item` | 租赁车中的游戏 | `(cart_id, game_id)` 唯一；没有数量字段 |
| `rental_order` | 订单头、金额、状态和关键时间 | 订单号唯一；金额非负且应付额等于租金加押金 |
| `order_shipping_address` | 下单时的收货地址快照 | 每个订单一份；不再外键关联原地址 |
| `rental_order_item` | 游戏名称和价格快照 | `(order_id, game_id)` 唯一 |
| `payment_record` | 模拟支付、取消退款和退押金结果 | 每个订单每种业务记录唯一；使用稳定业务幂等号 |
| `email_record` | 待发送的业务邮件及真实结果 | 每个订单每种邮件唯一；记录重试次数和最后错误 |
| `order_status_history` | 订单状态变化轨迹 | 保存前后状态、操作者、原因和时间 |
| `operation_log` | 用户、管理员及系统日志 | 不得写入密码、Session、SMTP 授权码等敏感值 |

统计报表直接从订单和订单明细聚合，不建立可被手工修改的统计结果表。

## 3. 主要关系

```mermaid
erDiagram
    USER_ACCOUNT ||--o{ USER_ADDRESS : owns
    USER_ACCOUNT ||--o| RENTAL_CART : owns
    RENTAL_CART ||--o{ RENTAL_CART_ITEM : contains
    GAME ||--o{ RENTAL_CART_ITEM : selected

    CATEGORY ||--o{ GAME : classifies
    GAME ||--o| GAME_INVENTORY : has
    GAME ||--o{ GAME_LANGUAGE : supports
    SUPPORTED_LANGUAGE ||--o{ GAME_LANGUAGE : describes

    USER_ACCOUNT ||--o{ RENTAL_ORDER : places
    RENTAL_ORDER ||--o| ORDER_SHIPPING_ADDRESS : snapshots
    RENTAL_ORDER ||--o{ RENTAL_ORDER_ITEM : contains
    GAME ||--o{ RENTAL_ORDER_ITEM : snapshots
    RENTAL_ORDER ||--o{ PAYMENT_RECORD : records
    RENTAL_ORDER ||--o{ EMAIL_RECORD : sends
    RENTAL_ORDER ||--o{ ORDER_STATUS_HISTORY : traces
```

图中的 `0..1` 表示数据库通过唯一键保证“至多一条”；游戏库存、订单地址快照等必需从表由创建业务对象的事务负责同时写入。

## 4. 订单状态机

正常主线：

`PENDING_PAYMENT → PENDING_SHIPMENT → SHIPPED → RENTING → RETURN_REQUESTED → COMPLETED`

取消旁路：

- `PENDING_PAYMENT → CANCELLED`：不涉及库存和退款。
- `PENDING_SHIPMENT → CANCELLED`：在同一事务中恢复库存、生成模拟退款记录并取消订单。
- 从 `SHIPPED` 开始不允许取消，只能进入归还流程。

状态与关键时间对应关系：

| 操作 | 新状态 | 必须写入的时间 |
| --- | --- | --- |
| 创建订单 | `PENDING_PAYMENT` | `created_at` |
| 模拟支付成功 | `PENDING_SHIPMENT` | `paid_at` |
| 管理员发货 | `SHIPPED` | `shipped_at` |
| 顾客确认收货 | `RENTING` | `received_at`、`return_due_at` |
| 顾客申请归还 | `RETURN_REQUESTED` | `return_requested_at` |
| 管理员确认归还 | `COMPLETED` | `completed_at` |
| 取消订单 | `CANCELLED` | `cancelled_at` |

`return_due_at = received_at + rental_days`。活动订单是否逾期由当前时间、截止时间和状态动态计算；完成订单是否曾逾期可由 `completed_at > return_due_at` 判断。因此不把 `OVERDUE` 作为订单主状态，也不重复保存容易不一致的逾期标记。

## 5. 数据库约束与业务事务

数据库直接保证：

- 邮箱、订单号、分类名、语言代码、支付请求号等唯一。
- 租期只能为 3、7 或 14 天。
- 金额不能为负，应付额等于租金加押金。
- 可租库存不能小于零或大于总库存。
- 同一游戏不能在同一租赁车或订单中重复出现。
- 状态字段只能使用脚本中列出的合法值。

以下跨表规则必须由后端事务保证，不能只依赖前端或单个 `CHECK`：

1. 创建待支付订单时保存游戏、价格和地址快照，但不扣库存。
2. 模拟支付时按 `game_id` 固定顺序锁定所有库存行；全部库存充足后，扣减库存、写支付成功记录并把订单改为 `PENDING_SHIPMENT`，三者必须一起成功或回滚。
3. 取消已支付未发货订单时，只有一次状态条件更新可以成功；恢复库存、模拟退款和订单取消必须在同一事务完成。
4. 管理员确认归还时，只有一次从 `RETURN_REQUESTED` 到 `COMPLETED` 的更新可以成功；恢复库存和模拟退押金与状态更新同一事务完成。
5. 调整总库存时先计算差额 `delta = new_total_quantity - old_total_quantity`，再同步执行 `available_quantity += delta`，保持已租出数量 `total_quantity - available_quantity` 不变；结果不得小于零。
6. 后端根据数据库中的价格和租期重新计算金额，不接受前端提交的金额作为最终结果。
7. 设置默认地址时先锁定对应 `user_account` 行，再在同一事务中取消原默认地址并设置新默认地址，避免两个并发请求产生多个默认地址。
8. 创建游戏时，游戏和唯一库存行必须在同一事务中完成；创建订单时，订单头、地址快照、订单明细和初始状态历史也必须一起完成。

`payment_record.request_no` 是一次支付、取消退款或退押金业务的稳定幂等号。失败重试更新同一记录并增加 `attempt_count`，不能为每次重试生成新请求号。

订单和库存表包含 `version` 字段，可用于乐观锁；支付、取消和归还仍须锁定订单并使用明确的合法前置状态，防止重复扣减或返还库存。第一版不增加库存流水表，后续如需逐笔库存审计，再通过数据库迁移加入。

## 6. 快照、删除和历史数据

- 修改游戏名称、租金或押金不会改变既有订单，因为订单明细保存下单快照。
- 修改或删除常用地址不会改变既有订单，因为订单保存独立地址快照。
- 已被订单引用的游戏不做物理删除，使用下架和 `deleted_at` 软删除。
- 分类如果仍被游戏引用就不能物理删除，可改为停用。
- 订单、订单明细、支付记录、邮件记录和状态历史均不提供普通物理删除操作。

## 7. 邮件、日志与统计

- 发货确认邮件是课程必做项。发货事务只创建唯一的 `PENDING` 邮件记录，提交后再调用 SMTP；发送成功或失败后更新状态、重试次数和最后错误。
- SMTP 调用不能与 MySQL 事务组成真正的原子操作。邮件失败不回滚已经完成的发货，但必须显示失败并允许重试；不得把待发送状态冒充为已发送。
- 第一版按单实例任务处理邮件，只承诺可追踪、可重试并尽量避免重复，不宣称分布式并发下严格的“仅发送一次”。
- 支付成功和归还确认邮件沿用同一记录结构，进度不足时优先保证发货邮件。
- `operation_log.detail_json` 只保存必要的业务摘要，不记录密码、Cookie、Session、SMTP 授权码或完整敏感请求体。
- 报表从非待支付、非取消的有效订单及订单明细计算；租赁收入只统计 `rent_amount`，押金不计入收入。最终统计口径在开发报表模块时用测试用例固定。

## 8. 初始化脚本说明

建表脚本位于 `database/schema.sql`，要求 MySQL 8.0.16 或更高版本，当前目标环境为 MySQL 8.0.46。脚本会创建 `joylink` 数据库及上述表，但不会：

- 删除已有表或数据；
- 插入默认管理员、测试用户或演示订单；
- 写入数据库密码、SMTP 配置或其他密钥。

脚本会把数据库默认字符集统一为 `utf8mb4`、校对规则统一为 `utf8mb4_0900_ai_ci`，以确保新表正确继承；它不会转换已有表。脚本使用 `CREATE TABLE IF NOT EXISTS`，重复运行不会主动覆盖同名表，但也不会为旧表补充新增字段或约束，因此只用于首次初始化，不能当作结构迁移工具。

2026-09-18 的本机初始化证据如下：

- 执行前的只读检查确认 `joylink` 数据库不存在，表数量为 0，不存在同名数据库覆盖风险。
- 第一次导入因项目路径包含中文、MySQL 客户端解析文件路径失败而中止；错误发生在读取脚本之前，没有执行任何建表语句。
- 随后把同一份 `schema.sql` 临时复制到仅含 ASCII 字符的系统临时路径执行，完成后立即删除临时副本；源脚本内容没有被替换。
- 执行后确认 `database_exists=1`、`table_count=16`、`non_innodb_tables=0`、`wrong_table_collation=0`，数据库默认校对规则为 `utf8mb4_0900_ai_ci`。
- MySQL `root` 现有密码由项目使用者在本地窗口交互输入，没有写入聊天、脚本、日志或仓库。
- 首次执行时 MySQL 对三处 `TINYINT(1)` 给出 Code 1681 弃用警告。脚本随后改用 MySQL 中语义等价的 `BOOLEAN`，用于消除该写法触发的警告；已经创建的字段语义不受影响。修改后的脚本已通过静态检查，但尚未在另一套全新空库中完整重跑。

此次只创建了本地空表，没有创建测试用户或演示数据。2026-09-28 另行创建 `joylink_app@localhost` 作为后端专用账户，仅授予 `joylink` 数据库的 `SELECT`、`INSERT`、`UPDATE`、`DELETE` 权限，不授予建表、改表、删表或转授权限。Spring Boot 已使用该账户完成只读连接测试，后端不得直接使用 `root`；数据库连接就绪仍不等于业务功能已经可用或系统已经部署。
