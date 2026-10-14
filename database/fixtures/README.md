# 本地目录联调 fixture

`catalog-demo.sql` 只用于本地开发验证，不会被 Spring Boot 自动执行，也不会删除非 fixture 数据。它包含：

- 两个启用分类；
- `zh-CN` 和 `en-US` 两种语言值，保存在游戏的 JSON 数组中；
- 两个在架游戏（一个有库存、一个无库存）；
- 一个下架游戏，用于验证公开目录可见性；
- 对应的 JSON 游玩人数及 `total_stock/occupied_stock`；无库存游戏的总量为 0，不伪造订单占用。

仅适用于新的 [12 表初始化脚本](../README.md)。旧库需要另建空库初始化，不直接导入此文件。分类和游戏名称在正式模型中允许重复；此演示脚本按名称查找已有样例，适合单进程顺序导入。

先按 [运行说明](../../deploy/README.md)准备本机 MySQL 或开发数据库容器，然后在 IDEA 中执行：

1. 在 Database 工具中添加 MySQL 数据源：`localhost:3306`，数据库 `joylink`，使用本机应用账号密码；使用开发容器时，用户为 `joylink_app`，密码为 `deploy/dev/.env` 的 `MYSQL_PASSWORD`。
2. 打开 `catalog-demo.sql`，选择上述数据源及 `joylink` schema。
3. 执行整个 SQL 文件。

重复运行不会重置已存在的 fixture 库存。`deploy/test` 使用独立数据卷，开发库导入的数据不会同步到该环境；如需导入测试库，在 IDEA 中连接 `localhost:3307`，使用 `deploy/test/.env` 中的应用账号密码，再执行同一 SQL 文件。
