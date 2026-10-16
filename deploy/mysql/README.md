# MySQL 初始化与演示数据

本目录由开发、测试部署和本机 MySQL 共用；后端集成测试也直接读取这里的脚本。

| 文件 | 用途与执行方式 |
| --- | --- |
| [schema.sql](schema.sql) | 目标 12 表的建表脚本。两份 Compose 配置挂载同一文件，由 MySQL 在全新数据卷初始化时执行；本机 MySQL 手动执行。 |
| [catalog-demo.sql](catalog-demo.sql) | 6 个分类、24 款游戏；开发 Compose 在空数据卷建表后自动导入，其他环境按需导入。 |
| [accounts-demo.sql](../dev/accounts-demo.sql) | 1 个管理员、2 个顾客；仅开发 Compose 在空数据卷中自动导入。 |

## 数据库初始化

`schema.sql` 对应[数据库设计 1.2](../../docs/design/database-transactions.md)的 12 张表：`account`、`address`、`category`、`game`、`rental_cart`、`cart_item`、`checkout_confirmation`、`rental_order`、`order_item`、`shipment_notice`、`mail_attempt`、`operation_log`。

邮件两表已改为 HTTP API 模型：`shipment_notice` 保存固定邮箱和内容；`mail_attempt` 保存唯一请求标识、平台邮件编号及当前状态，不再包含轮次、次数或下次重试时间。实际调用历史由 `operation_log` 追加保存，业务层尚待接入。

仅在新的空数据库中执行。MySQL 要求 8.0.16 以上，开发和测试使用 8.4。脚本不删除表、不清数据，也不迁移旧 16 表或 SMTP 版 12 表模型；同名表已存在时会报错。已有环境需要另建隔离的空库或数据卷，不能对旧库直接执行。

表使用 InnoDB、`utf8mb4`；用户名按大小写不敏感方式唯一，业务枚举列区分大小写。引用列为有符号 BIGINT，外键默认限制删除和主键修改。时间采用 UTC `DATETIME(6)`，业务连接也须保持 UTC。

脚本定义外键、唯一键及金额、库存、租期、时间关系等数据库约束。JSON 元素校验、合法状态迁移、库存与有效订单的一致性及历史只追加等规则由业务服务保证；建表成功不代表业务验收通过。通用建表脚本不写入凭据；开发演示账号由独立脚本创建，其他环境的管理员仍由账户模块通过外部配置初始化，见[后端账户与初始化说明](../../backend/README.md#认证与账户)。

## 开发演示数据

`catalog-demo.sql` 适用于上述 12 表模型，包含 6 个启用分类、24 款虚构游戏：22 款在架（19 款有库存、3 款缺货）、2 款下架。覆盖动作冒险、家庭派对、赛车竞速、角色扮演、益智解谜、模拟经营，以及不同语言、游玩人数、租金和押金，便于验证筛选、分页与租赁车。语言使用 `zh-CN`、`en-US`、`ja-JP`，语言与游玩人数均保存为 JSON 数组；缺货游戏通过总量为 0 表达，不伪造订单占用。

开发 Compose 在全新数据卷中依次执行建表、目录演示数据、演示账号脚本。已有数据卷不会因为 `docker compose up` 或重启而重新执行脚本。测试 Compose 仍只自动建表，不自动创建固定密码账号。

| 用户名 | 初始密码 | 角色 |
| --- | --- | --- |
| `demo_admin` | `JoyLinkDemo2026` | 管理员 |
| `demo_customer` | `JoyLinkDemo2026` | 顾客 |
| `demo_customer2` | `JoyLinkDemo2026` | 顾客 |

密码以 BCrypt 哈希保存。这些是公开的本机演示凭据，邮箱使用 `example.test`，不能收取真实邮件。开发库已有演示管理员时，后端的管理员初始化配置不会再创建其他管理员。演示数据不预建地址、订单或邮件记录，顾客登录后可自行保存地址并下单。

脚本只补充缺失的分类、游戏与账号，不重置已有库存、价格、密码、角色或资料，也不删除其他数据。分类和游戏按名称识别，账号按用户名识别；正式模型允许名称重复，因此仅用于单进程顺序导入。

## 已有开发库补导

在仓库根目录执行，使用当前容器的应用账号连接，无需删除数据卷：

```bash
cat deploy/mysql/catalog-demo.sql deploy/dev/accounts-demo.sql | \
  docker compose -f deploy/dev/docker-compose.yml exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 --user="$MYSQL_USER" "$MYSQL_DATABASE"'
```

也可以先按[运行说明](../README.md)准备 MySQL，再使用 IDEA 的 Database 工具导入：

1. 连接开发库 `localhost:3306` 或测试库 `localhost:3307`，数据库均为 `joylink`。容器应用账号为 `joylink_app`，密码使用对应 `deploy/dev/.env` 或 `deploy/test/.env` 的 `MYSQL_PASSWORD`；本机 MySQL 使用自行配置的账号。
2. 打开本目录的 `catalog-demo.sql`，选择对应数据源及 `joylink` schema。
3. 执行整个文件；本机开发需要演示账号时，再执行 `deploy/dev/accounts-demo.sql`。

开发和测试环境使用独立数据卷，导入前核对所选数据库。

## 集成测试

从仓库根目录执行 `bash backend/test-mysql.sh`。脚本在一次性 MySQL 容器中加载本目录的建表 SQL，重复导入演示数据并核对库存不会被重置，然后运行后端测试。命令及环境变量见[后端说明](../../backend/README.md#验证与启动)。
