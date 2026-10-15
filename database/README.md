# 数据库初始化与持久层

`schema.sql` 对应[数据库设计](../docs/design/database-transactions.md)的 12 张表：`account`、`address`、`category`、`game`、`rental_cart`、`cart_item`、`checkout_confirmation`、`rental_order`、`order_item`、`shipment_notice`、`mail_attempt`、`operation_log`。

仅在**新的空数据库**中执行；MySQL 要求 8.0.16 以上，开发和测试使用 8.4。脚本不删除表、不清数据、不修改账号或预置密码，不是旧 16 表模型的迁移脚本。已有环境应另建隔离的空库/数据卷，不能对旧库直接执行。表存在时会报错，不能通过忽略错误将旧表当作新模型。

表使用 InnoDB、`utf8mb4`，用户名单列使用 `ascii_general_ci` 保证大小写不敏感唯一；业务枚举列使用区分大小写的排序规则。引用列均为有符号 BIGINT，外键默认限制删除和主键修改。时间为 UTC `DATETIME(6)`，新建业务连接也必须保持 UTC。

初始化脚本实现外键、唯一键、金额/库存范围、租期 3～30、订单字段组/同表时间关系、通知轮次进度和邮件记录约束。游戏 JSON 的元素有效性与去重、确认内容规范化、订单与确认同属一人、明细总额、合法状态迁移、库存和有效订单的一致性及历史只追加仍由业务服务保证，不能用 DDL 代替事务规则。

本次覆盖 FR-AUTH-06/07、FR-ADDR-03、FR-CART-01/02、FR-CAT-06、FR-ORD-03/10/11、FR-PAY-16、FR-REC-02、FR-SHIP-05～08、FR-LOG-02 所需的数据结构。AC-35～38、AC-39～41、AC-62～65 等完整业务验收还需要 Service、事务与并发测试；基础映射验证不代表这些 AC 已通过。FR-AUTH-05 的管理员由账户模块使用外部配置初始化，见[初始化说明](../docs/design/auth-and-account-api.md#管理员初始化)；本脚本不写入固定凭据。

`fixtures/catalog-demo.sql` 是显式导入的目录演示数据，按新 JSON 和库存字段编写。可重复执行且不重置已有库存，详见[fixture 说明](fixtures/README.md)。

真实 MySQL 验证从仓库根目录执行 `bash backend/test-mysql.sh`，流程及环境变量见[后端说明](../backend/README.md#验证与启动)。测试直接加载正式 SQL，不维护另一份简化测试表结构。
