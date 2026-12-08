# MySQL 初始化与演示数据

**版本：** 1.11 · **更新日期：** 2026-12-08

本目录由开发、测试、生产部署和本机 MySQL 共用；后端集成测试也直接读取这里的 SQL 脚本。

| 文件 | 用途与执行方式 |
| --- | --- |
| [my.cnf](my.cnf) | 三个 Compose 环境共用的 MySQL 配置，设置服务端和命令行客户端字符集、服务端排序规则及北京时间。 |
| [schema.sql](schema.sql) | 目标 12 表的建表脚本。三份 Compose 配置挂载同一文件，由 MySQL 在全新数据卷初始化时执行；本机 MySQL 手动执行。 |
| [catalog-demo.sql](catalog-demo.sql) | 6 个分类、91 款游戏；开发 Compose 在空数据卷建表后自动导入，其他环境按需导入。 |
| [accounts-demo.sql](../dev/accounts-demo.sql) | 1 个管理员、2 个顾客；仅开发 Compose 在空数据卷中自动导入。 |
| [addresses-demo.sql](../dev/addresses-demo.sql) | 两位演示顾客的 3 条虚构地址，首次导入各预设一条默认地址；开发 Compose 自动导入。 |

## 数据库初始化

容器将 `my.cnf` 只读挂载到 `/etc/mysql/conf.d/joylink.cnf`。服务端及 `mysql` 命令行客户端统一使用 `utf8mb4`，服务端排序规则保持 `utf8mb4_0900_ai_ci`，时区为 `+08:00`。首次增加挂载后，在对应部署目录执行 `docker compose up -d mysql` 重建 MySQL 容器，保留原数据卷；此后修改文件内容需重启 MySQL 生效。配置不会转换已有表的字符集，也不会修复已经写入的乱码数据。

`schema.sql` 对应[数据库设计 1.7](../../docs/design/database-transactions.md)的 12 张表：`account`、`address`、`category`、`game`、`rental_cart`、`cart_item`、`checkout_confirmation`、`rental_order`、`order_item`、`shipment_notice`、`mail_attempt`、`operation_log`。

仅在新的空数据库中执行。开发和测试统一使用 MySQL 8.0，最低要求 8.0.16。脚本不删除表、不清数据；同名表已存在时会报错。当前开发数据均为可重建的演示数据，结构变更后重新初始化开发库，不迁移旧 16 表模型；已有当前 12 表模型的兼容增量使用 migrations 中明确说明的脚本，步骤见下文。

更换 MySQL 主版本前先备份数据，并按目标版本的导入要求迁移；不要直接复用其他主版本的数据目录。

表使用 InnoDB、`utf8mb4`；用户名按大小写不敏感方式唯一，业务枚举列区分大小写。引用列为有符号 BIGINT，外键默认限制删除和主键修改。时间使用 `DATETIME(6)`。

表字段及约束以[数据库设计](../../docs/design/database-transactions.md)为准。通用建表脚本不写入凭据；开发演示账号由独立脚本创建，其他环境的管理员仍由账户模块通过外部配置初始化，见[后端账户与初始化说明](../../backend/README.md#认证与账户)。

## 开发演示数据

`catalog-demo.sql` 适用于上述 12 表模型，包含 6 个启用分类、91 款真实 Switch 游戏：89 款在架（86 款有库存、3 款缺货）、2 款下架。分类为动作冒险、家庭派对、运动竞速、角色扮演、益智解谜、休闲探索。语言按官方资料使用语言代码，语言保存为 JSON 数组，同机游玩人数保存为 `min_players` 与 `max_players` 两个整数；库存与上下架状态用于联调，缺货通过总量为 0 表达，不伪造订单占用。

91 款游戏均附玩法简介和任天堂官方游戏图片。22 款参考对应卡带的公开租赁报价，另外 69 款参考通用单卡套餐，其中新增 67 款加入小幅随机扰动：日租金 2.50～3.50 元、押金 400～500 元，固定为演示价格；查询日期、报价适用范围和图片来源见 [catalog-demo-sources.md](catalog-demo-sources.md)。配套图片位于 `deploy/covers/`，目录配置见[部署说明](../README.md#封面目录)。

开发 Compose 在全新数据卷中依次执行建表、目录演示数据、演示账号、演示地址脚本。已有数据卷不会因为 `docker compose up` 或重启而重新执行脚本。测试 Compose 仍只自动建表，不自动创建固定密码账号。

| 用户名 | 初始密码 | 角色 |
| --- | --- | --- |
| `demo_admin` | `JoyLinkDemo2026` | 管理员 |
| `demo_customer` | `JoyLinkDemo2026` | 顾客 |
| `demo_customer2` | `JoyLinkDemo2026` | 顾客 |

密码以 BCrypt 哈希保存。这些是公开的本机演示凭据，邮箱使用 `example.test`，不能收取真实邮件。开发库已有演示管理员时，后端的管理员初始化配置不会再创建其他管理员。演示地址均为虚构；不预建订单或邮件记录。

演示脚本只补充缺失记录，重复导入不覆盖已有游戏资料、价格、库存、密码、角色或默认地址选择。分类和游戏按名称识别，账号按用户名识别；正式模型允许名称重复，因此仅用于单进程顺序导入。本次从 24 款扩充到 91 款可直接重新执行目录脚本补充新增 67 款，不需要重建数据卷。已有 91 款的本机开发库已单独同步本次演示价格扰动；重新执行目录脚本不会覆盖已有价格。脚本不转换旧版虚构游戏；只有确需重置整套开发数据时，才使用下文重新初始化步骤。

## 重新初始化开发库

结构或整套演示数据变更后，停止本机后端，在仓库根目录执行：

```bash
docker compose -f deploy/dev/docker-compose.yml down -v
docker compose -f deploy/dev/docker-compose.yml up -d --wait
```

上述命令删除并重建 `joylink-dev` 项目的开发数据库卷，重新执行建表、目录、账号和地址脚本，演示账号恢复初始密码。数据库就绪后，按[本机调试步骤](../README.md#本机调试环境)启动后端。普通停止或重启仍保留数据；测试环境的数据卷不受这组开发命令影响。

使用本机 MySQL 时，通过 IDEA 的 Database 工具删除并重建开发用 `joylink` schema，再依次执行 `schema.sql`、`catalog-demo.sql`、`deploy/dev/accounts-demo.sql`、`deploy/dev/addresses-demo.sql`。

测试环境只自动建表，需要目录数据时可通过 IDEA 导入：

1. 连接开发库 `localhost:3306` 或测试库 `localhost:3307`，数据库均为 `joylink`。容器应用账号为 `joylink_app`，密码使用对应 `deploy/dev/.env` 或 `deploy/test/.env` 的 `MYSQL_PASSWORD`；本机 MySQL 使用自行配置的账号。
2. 打开本目录的 `catalog-demo.sql`，选择对应数据源及 `joylink` schema。
3. 确认数据库已用当前 `schema.sql` 初始化后执行目录脚本。测试环境管理员由后端初始化配置创建。

开发和测试环境使用独立数据卷，导入前核对所选数据库。

## 旧封面地址更新

仅当已有记录仍使用 `/media/covers/` 时，在对应数据库执行以下语句。它只增加地址前缀，不修改图片文件：

```sql
UPDATE game
SET cover_url = CONCAT('/api', cover_url)
WHERE cover_url LIKE '/media/covers/%';
```

## 集成测试

从仓库根目录执行 `bash backend/test-mysql.sh`。脚本在一次性 MySQL 容器中加载本目录的建表 SQL，验证新库中游戏、账号、地址及默认标记的数量，并检查重复导入不会覆盖游戏资料、价格、库存和默认选择，然后运行后端测试。命令及环境变量见[后端说明](../../backend/README.md#验证与启动)。

## 客户浏览索引增量

已有 12 表数据库执行 [20261207-customer-visits.sql](migrations/20261207-customer-visits.sql) 一次，添加 ix_log_customer_visit；先确认该索引尚不存在。全新库由 schema.sql 直接创建索引。此增量不清空或重建任何业务表，不回填旧浏览数据，也不需要重新导入演示数据。

### 生产库操作命令

由服务器维护者使用具有该库 `ALTER` 权限的账号连接生产 MySQL。若使用 Docker，先运行 `docker ps --format 'table {{.Names}}\t{{.Image}}'` 确认实际 MySQL 容器名，再运行 `docker exec -it <实际MySQL容器名> mysql -u root -p joylink`，按提示在服务器输入密码。容器名不能从 Compose 的网络名推断；已有数据库客户端连接也可直接执行下列 SQL。

先查询当前连接和索引：

```sql
USE joylink;
SELECT @@hostname AS mysql_host, DATABASE() AS database_name;
SHOW INDEX FROM operation_log WHERE Key_name = 'ix_log_customer_visit';
```

若索引查询返回四行，且 `Seq_in_index` 1～4 对应 `actor_id`、`action`、`occurred_at`、`id`，并且 `Non_unique = 1`，则已存在，不需要执行增量。同名索引的列或顺序不同，应先核对原因，不删除重建。

**仅在索引查询为空时**执行与迁移脚本一致的语句，然后再次核对结果：

```sql
ALTER TABLE operation_log
  ADD INDEX ix_log_customer_visit (actor_id, action, occurred_at, id);
SHOW INDEX FROM operation_log WHERE Key_name = 'ix_log_customer_visit';
```

该迁移只需执行一次；自动部署只更新容器，不会执行本脚本。无需运行 `schema.sql`、重建数据库或重新导入演示数据。
