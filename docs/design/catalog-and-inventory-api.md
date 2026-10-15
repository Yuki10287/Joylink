# 目录与库存接口

本文说明当前后端实现，对应 FR-CAT-01～08，以及 AC-01、AC-11、AC-39～44、AC-75 中与目录、库存有关的部分。订单建单、支付、取消、归还及幂等仍由订单模块实现。

响应采用 [统一响应与错误约定](response-and-error-contract.md)。编号输出为十进制字符串，金额输出为固定两位小数字符串。创建返回 HTTP 201，查询、修改和删除成功返回 HTTP 200，删除的 `data` 为 null。

## 1. 公开查询

以下 GET 接口无需登录：

| 方法与路径 | 返回 data | 规则 |
| --- | --- | --- |
| GET /api/categories | CategoryView 数组 | 仅启用分类，按编号升序。 |
| GET /api/games | 分页 GameView | 仅已上架且分类启用的游戏，按编号升序。库存为零仍可展示。 |
| GET /api/games/{id} | GameView | 游戏未上架、分类停用或编号不存在时返回 404。 |

游戏列表可组合以下查询参数，条件之间为 AND：

| 参数 | 类型和规则 |
| --- | --- |
| name | 可选名称包含查询。 |
| categoryId | 可选正整数分类编号。 |
| language | 可选语言，按 JSON 数组成员精确匹配。 |
| playerCount | 可选正整数，匹配支持的游玩人数。 |
| available | true 表示可租库存大于零；false 表示可租库存为零；不传则不限制库存。 |
| page | 默认 1，范围 1～9007199254740991。 |
| pageSize | 默认 20，范围 1～100。 |

分页结构为 `list/total/page/pageSize`，通过 MyBatis-Plus 插件执行数据库分页。语言和人数保持集合，不引入固定语言枚举。

CategoryView 字段：`id/name/enabled`。

GameView 字段：`id/categoryId/categoryName/name/languages/playerCounts/dailyRent/deposit/totalStock/occupiedStock/availableStock/published`。可租量实时计算为总量减占用量，不接受客户端独立设置。列表和详情的多次读取使用同一只读快照，避免分类迁移期间混合读取不同时刻的数据。

## 2. 管理接口

管理员可以查看全部分类和游戏，包括停用分类和下架游戏。管理权限由业务 Service 的 Spring Security 方法授权统一执行；写请求同时需要会话和 CSRF 凭据。

| 方法与路径 | 输入 | 返回 data |
| --- | --- | --- |
| GET /api/admin/categories | 无 | 全部 CategoryView 数组 |
| POST /api/admin/categories | CategoryRequest | 新建 CategoryView |
| PUT /api/admin/categories/{id} | CategoryRequest | 更新后 CategoryView |
| DELETE /api/admin/categories/{id} | 无 | null |
| GET /api/admin/games | 与公开游戏列表相同的筛选和分页参数 | 全部状态的分页 GameView |
| GET /api/admin/games/{id} | 无 | GameView |
| POST /api/admin/games | CreateGameRequest | 新建 GameView |
| PUT /api/admin/games/{id} | GameRequest | 更新后 GameView |
| PUT /api/admin/games/{id}/stock | StockRequest | 更新后 GameView |

不提供删除游戏接口，也不提供客户端直接调整占用量的接口。

CategoryRequest 包含必填的非空 `name` 和布尔值 `enabled`。分类名称允许重复。删除分类时检查其全部游戏，下架游戏也属于非空分类；非空时返回 `CATEGORY_NOT_EMPTY`。

GameRequest 包含以下必填字段：

| 字段 | 规则 |
| --- | --- |
| categoryId | 正整数且对应分类存在；管理员可以在停用分类中维护游戏。 |
| name | 非空名称。 |
| languages | 非空字符串数组，元素不能为空，不能重复。 |
| playerCounts | 非空正整数数组，元素不能为 null，不能重复。 |
| dailyRent / deposit | 非负金额，最多十位整数、两位小数，对应 DECIMAL(12,2)。 |
| published | 布尔值，用于上下架。 |

CreateGameRequest 另外要求非负整数 `totalStock`，新游戏 `occupiedStock` 固定为 0。GameRequest 修改基本资料时不修改总库存或占用量；StockRequest 只有必填的非负整数 `totalStock`。

总库存更新必须满足新总量不低于当前占用量，否则返回 `STOCK_BELOW_OCCUPIED`；提交与当前相同的总量合法。所有管理写入与相应成功操作记录在同一事务提交。总库存日志保存目标总量及当时占用量，日志写入失败时业务更新一起回滚。

## 3. 事务及库存内部接口

`InventoryService` 是目录模块供订单模块调用的公开业务接口，不是 HTTP 接口：

- `reserve(gameIds)`：同款只允许出现一次；每款占用一张，成功返回编号、名称、日租金和押金的快照。
- `release(gameIds)`：每款释放一个占用；不检查当前上架或分类状态，使已有订单在目录变化后仍能正常取消、归还。

这两个方法均使用 MANDATORY，调用方必须先开启订单事务。任何一款失败均使整笔事务回滚，不能保留其他款的本次占用或释放。库存接口不独立提交、不实现订单幂等：调用方须锁定订单并确认首次合法状态变更，再释放一次。占用已为零时再次释放属于一致性错误。

预扣流程先读取游戏所属分类，按分类编号升序取得共享锁并检查启用，再按游戏编号升序执行带分类编号、上架和剩余库存条件的原子 UPDATE。成功 UPDATE 的游戏行锁一直保留到订单事务结束，快照在这些锁保护下读取。

游戏移动分类时，先按编号锁定原分类与目标分类，再锁游戏并复核归属。分类删除先取得分类排他锁，再检查是否为空。因此删除、创建和移动游戏之间不会绕过非空限制。管理更新若发现分类归属已变，回滚当前事务后重新读取并重试，最多三次；仍有冲突时返回 `SERVICE_UNAVAILABLE`。该管理入口不允许已有外层事务，保证每次重试都是完整的新事务。

订单预扣中发现分类归属变化时抛出 `CategoryChangedException`。[订单服务](checkout-and-order-api.md)在回滚整个建单事务后有限重试，不只重试库存调用；死锁、锁等待超时及订单幂等也由该入口处理。

总量调整直接以条件 UPDATE 获得游戏行锁，成功后在锁内读取日志字段；不先读取再覆盖库存。释放同样采用 `occupied_stock >= 1` 的条件 UPDATE。目录修改、下架、分类停用均不自行释放占用，也不修改已有订单快照。

## 4. 验证范围

`CatalogIntegrationTests` 使用一次性 MySQL 8.4 和正式建表脚本，覆盖公开筛选与分页、编号和金额输出、管理员权限、CSRF、字段校验、分类判空、末张库存竞争、总量调整与预扣的两种先后顺序、分类移动与删除竞争、分类变化重试、查询快照、占用及释放回滚、日志失败回滚。

数据库行锁并发用例通过 `performance_schema.data_lock_waits` 确认真实等待后再提交持锁事务。建单、支付及取消的订单事务验证见[订单接口](checkout-and-order-api.md#验证范围)；发货、收货和归还仍待实现与验证。
