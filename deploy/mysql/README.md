# MySQL 初始化与演示数据

本目录由开发、测试部署和本机 MySQL 共用；后端集成测试也直接读取这里的脚本。

| 文件 | 用途与执行方式 |
| --- | --- |
| [schema.sql](schema.sql) | 目标 12 表的建表脚本。两份 Compose 配置挂载同一文件，由 MySQL 在全新数据卷初始化时执行；本机 MySQL 手动执行。 |
| [catalog-demo.sql](catalog-demo.sql) | 本地目录演示数据，按需手动导入；不会随容器或 Spring Boot 启动自动执行。 |

## 数据库初始化

`schema.sql` 对应[数据库设计 1.2](../../docs/design/database-transactions.md)的 12 张表：`account`、`address`、`category`、`game`、`rental_cart`、`cart_item`、`checkout_confirmation`、`rental_order`、`order_item`、`shipment_notice`、`mail_attempt`、`operation_log`。

邮件两表已改为 HTTP API 模型：`shipment_notice` 保存固定邮箱和内容；`mail_attempt` 保存唯一请求标识、平台邮件编号及当前状态，不再包含轮次、次数或下次重试时间。实际调用历史由 `operation_log` 追加保存，业务层尚待接入。

仅在新的空数据库中执行。MySQL 要求 8.0.16 以上，开发和测试使用 8.4。脚本不删除表、不清数据，也不迁移旧 16 表或 SMTP 版 12 表模型；同名表已存在时会报错。已有环境需要另建隔离的空库或数据卷，不能对旧库直接执行。

表使用 InnoDB、`utf8mb4`；用户名按大小写不敏感方式唯一，业务枚举列区分大小写。引用列为有符号 BIGINT，外键默认限制删除和主键修改。时间采用 UTC `DATETIME(6)`，业务连接也须保持 UTC。

脚本定义外键、唯一键及金额、库存、租期、时间关系等数据库约束。JSON 元素校验、合法状态迁移、库存与有效订单的一致性及历史只追加等规则由业务服务保证；建表成功不代表业务验收通过。管理员由账户模块通过外部配置初始化，脚本不写入固定凭据，见[后端账户与初始化说明](../../backend/README.md#认证与账户)。

## 导入目录演示数据

`catalog-demo.sql` 适用于上述 12 表模型，包含两个启用分类、两个在架游戏（一个有库存、一个无库存）和一个下架游戏。语言使用 `zh-CN`、`en-US`，语言与游玩人数均保存为 JSON 数组；无库存游戏通过总量为 0 表达，不伪造订单占用。

脚本按分类和游戏名称查找已有样例，重复执行不会重置已有库存，也不会删除其他数据。正式模型允许名称重复，因此本脚本仅用于单进程顺序导入。

先按[运行说明](../README.md)准备 MySQL，然后在 IDEA 的 Database 工具中：

1. 连接开发库 `localhost:3306` 或测试库 `localhost:3307`，数据库均为 `joylink`。容器应用账号为 `joylink_app`，密码使用对应 `deploy/dev/.env` 或 `deploy/test/.env` 的 `MYSQL_PASSWORD`；本机 MySQL 使用自行配置的账号。
2. 打开本目录的 `catalog-demo.sql`，选择对应数据源及 `joylink` schema。
3. 执行整个文件。

开发和测试环境使用独立数据卷，演示数据需要分别导入。

## 集成测试

从仓库根目录执行 `bash backend/test-mysql.sh`。脚本在一次性 MySQL 容器中加载本目录的建表 SQL，重复导入演示数据并核对库存不会被重置，然后运行后端测试。命令及环境变量见[后端说明](../../backend/README.md#验证与启动)。
