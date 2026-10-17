# MySQL 初始化与演示数据

**版本：** 1.3 · **更新日期：** 2026-10-17

本目录由开发、测试部署和本机 MySQL 共用；后端集成测试也直接读取这里的脚本。

| 文件 | 用途与执行方式 |
| --- | --- |
| [schema.sql](schema.sql) | 目标 12 表的建表脚本。两份 Compose 配置挂载同一文件，由 MySQL 在全新数据卷初始化时执行；本机 MySQL 手动执行。 |
| [catalog-demo.sql](catalog-demo.sql) | 6 个分类、24 款游戏；开发 Compose 在空数据卷建表后自动导入，其他环境按需导入。 |
| [accounts-demo.sql](../dev/accounts-demo.sql) | 1 个管理员、2 个顾客；仅开发 Compose 在空数据卷中自动导入。 |
| [addresses-demo.sql](../dev/addresses-demo.sql) | 两位演示顾客的 3 条虚构地址，首次导入各预设一条默认地址；开发 Compose 自动导入。 |

## 数据库初始化

`schema.sql` 对应[数据库设计 1.6](../../docs/design/database-transactions.md)的 12 张表：`account`、`address`、`category`、`game`、`rental_cart`、`cart_item`、`checkout_confirmation`、`rental_order`、`order_item`、`shipment_notice`、`mail_attempt`、`operation_log`。

邮件两表采用 HTTP API 模型：`shipment_notice` 保存固定邮箱和内容；`mail_attempt` 保存唯一请求标识、平台邮件编号及当前状态，不包含轮次、次数或下次重试时间。实际调用历史由业务服务向 `operation_log` 追加保存。

仅在新的空数据库中执行。开发和测试统一使用 MySQL 8.0，最低要求 8.0.16。脚本不删除表、不清数据；同名表已存在时会报错。当前开发数据均为可重建的演示数据，结构变更后重新初始化开发库，不维护旧版本数据库的升级脚本，步骤见下文。

已有 MySQL 8.4 数据卷不能直接交给 8.0 使用；可重建的开发库按下文重新初始化，需要保留的数据须先备份并通过逻辑导出、导入迁移。

表使用 InnoDB、`utf8mb4`；用户名按大小写不敏感方式唯一，业务枚举列区分大小写。引用列为有符号 BIGINT，外键默认限制删除和主键修改。时间使用 `DATETIME(6)`。旧库中的 UTC 时间不会自动转换，切换时按下文重新初始化可重建的开发库。

脚本定义外键、唯一键及金额、库存、租期、时间关系等数据库约束。JSON 元素校验、合法状态迁移、库存与有效订单的一致性及历史只追加等规则由业务服务保证；建表成功不代表业务验收通过。通用建表脚本不写入凭据；开发演示账号由独立脚本创建，其他环境的管理员仍由账户模块通过外部配置初始化，见[后端账户与初始化说明](../../backend/README.md#认证与账户)。

## 开发演示数据

`catalog-demo.sql` 适用于上述 12 表模型，包含 6 个启用分类、24 款真实 Switch 游戏：22 款在架（19 款有库存、3 款缺货）、2 款下架。分类为动作冒险、家庭派对、运动竞速、角色扮演、益智解谜、休闲探索。语言按官方资料使用语言代码，语言保存为 JSON 数组，同机游玩人数保存为 `min_players` 与 `max_players` 两个整数；库存与上下架状态用于联调，缺货通过总量为 0 表达，不伪造订单占用。

24 款游戏均附玩法简介和从任天堂官方目录取得的游戏图片。22 款参考对应卡带的公开租赁报价，另外两款参考通用单卡套餐；查询日期、报价适用范围和图片来源见 [catalog-demo-sources.md](catalog-demo-sources.md)。图片随后端打包，启动时只复制尚不存在的内置图片到封面目录，页面运行不依赖外站；管理员上传的图片保留在同一持久化目录。

开发 Compose 在全新数据卷中依次执行建表、目录演示数据、演示账号、演示地址脚本。已有数据卷不会因为 `docker compose up` 或重启而重新执行脚本。测试 Compose 仍只自动建表，不自动创建固定密码账号。

| 用户名 | 初始密码 | 角色 |
| --- | --- | --- |
| `demo_admin` | `JoyLinkDemo2026` | 管理员 |
| `demo_customer` | `JoyLinkDemo2026` | 顾客 |
| `demo_customer2` | `JoyLinkDemo2026` | 顾客 |

密码以 BCrypt 哈希保存。这些是公开的本机演示凭据，邮箱使用 `example.test`，不能收取真实邮件。开发库已有演示管理员时，后端的管理员初始化配置不会再创建其他管理员。演示地址均为虚构；不预建订单或邮件记录。

演示脚本只补充缺失记录，重复导入不覆盖已有游戏资料、价格、库存、密码、角色或默认地址选择。分类和游戏按名称识别，账号按用户名识别；正式模型允许名称重复，因此仅用于单进程顺序导入。脚本不转换旧版虚构游戏，更新整套演示数据时重新初始化开发库。

## 重新初始化开发库

结构或整套演示数据变更后，停止本机后端，在仓库根目录执行：

```bash
docker compose -f deploy/dev/docker-compose.yml down -v
docker compose -f deploy/dev/docker-compose.yml up -d --wait
```

上述命令删除并重建 `joylink-dev` 项目的开发数据库卷，重新执行建表、目录、账号和地址脚本，演示账号恢复初始密码。数据库就绪后重新启动本机后端。普通停止或重启仍保留数据；测试环境的数据卷不受这组开发命令影响。

使用本机 MySQL 时，通过 IDEA 的 Database 工具删除并重建开发用 `joylink` schema，再依次执行 `schema.sql`、`catalog-demo.sql`、`deploy/dev/accounts-demo.sql`、`deploy/dev/addresses-demo.sql`。

测试环境只自动建表，需要目录数据时可通过 IDEA 导入：

1. 连接开发库 `localhost:3306` 或测试库 `localhost:3307`，数据库均为 `joylink`。容器应用账号为 `joylink_app`，密码使用对应 `deploy/dev/.env` 或 `deploy/test/.env` 的 `MYSQL_PASSWORD`；本机 MySQL 使用自行配置的账号。
2. 打开本目录的 `catalog-demo.sql`，选择对应数据源及 `joylink` schema。
3. 确认数据库已用当前 `schema.sql` 初始化后执行目录脚本。测试环境管理员由后端初始化配置创建。

开发和测试环境使用独立数据卷，导入前核对所选数据库。

## 集成测试

从仓库根目录执行 `bash backend/test-mysql.sh`。脚本在一次性 MySQL 容器中加载本目录的建表 SQL，验证新库中游戏、账号、地址及默认标记的数量，并检查重复导入不会覆盖游戏资料、价格、库存和默认选择，然后运行后端测试。命令及环境变量见[后端说明](../../backend/README.md#验证与启动)。
