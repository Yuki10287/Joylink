# JoyLink 数据库模型、事务与并发设计

**版本：** 1.1 · **修订日期：** 2026-10-14

依据：[需求基线](../requirements.md)、[SRS 1.0](../requirements/srs.md)、[验收场景](../requirements/acceptance.md)及[系统架构](system-architecture.md)。沿用五个业务模块和共用操作记录能力。

## 1. 数据约定与归属

- 使用 MySQL InnoDB。业务写事务采用 `READ COMMITTED`，结合必要的锁定读与原子条件更新；统计多次查询放在一个 `REPEATABLE READ` 只读事务中，共用同一快照。
- 单列编号采用正值 `BIGINT` 自增；引用列类型一致。文本默认 `utf8mb4`；用户名单独使用 ASCII、不区分大小写的排序规则。
- 时间使用 `DATETIME(6)` 保存 UTC，页面转换为北京时间。订单判定时间在取得所需锁后取数据库当前时间；邮件记录保存服务端实际调用开始、结束时间。
- 单款日租金和押金使用 `DECIMAL(12,2)`，订单金额使用 `DECIMAL(18,2)`，均以元计。服务端使用十进制定点运算，拒绝精度溢出，金额不小于零。
- 下文未标“可空”的列均为必填。主键、唯一键自带索引；外键默认限制删除和编号修改。地址、租赁车条目及空分类按业务规则删除，其余历史数据持续保留。

| 所属模块 / 写入责任 | 数据表 | 用途 |
| --- | --- | --- |
| 账户与资料 | `account`、`address` | 账户身份、个人资料、密码版本及本人地址簿 |
| 目录与库存 | `category`、`game` | 目录、定价、总库存及当前占用数量 |
| 租赁订单 | `rental_cart`、`cart_item`、`checkout_confirmation`、`rental_order`、`order_item` | 租赁车、确认关联、订单状态与快照、订单内支付/退款 |
| 发货通知 | `shipment_notice`、`mail_attempt` | 通知待办、当前轮次和逐次发送结果 |
| 运营查询 | 无独立表 | 通过订单模块汇总历史订单，通过共用能力查询日志 |
| 共用操作记录 | `operation_log` | 订单状态迁移及各模块提交的关键操作结果 |

共 **12 张表**。写入均经过所属模块的业务接口；外键表达数据完整性，不产生反向模块调用。订单模块根据订单及明细决定占用增减，调用目录与库存维护计数，并将状态迁移事件交给共用操作记录；发货通知接收完整发送内容。各被调用方均无需反向调用订单模块。

## 2. 数据模型

### 2.1 账户与资料

| 表 | 字段与类型 | 主外键、约束与索引 |
| --- | --- | --- |
| `account` | `id BIGINT`；`username VARCHAR(30)`；`password_hash VARCHAR(100)`；`auth_version BIGINT`；`nickname VARCHAR(30)`；`email TEXT`；`role VARCHAR(16)`；`created_at DATETIME(6)` | PK `id`；UNIQUE `username`，使用 `ascii_general_ci`；`auth_version` 初值 0；角色为 `CUSTOMER/ADMIN`。邮箱可重复。 |
| `address` | `id BIGINT`；`customer_id BIGINT`；`recipient_name VARCHAR(30)`；`phone CHAR(11)`；`address_text VARCHAR(200)` | PK `id`；FK `customer_id → account.id`；INDEX `(customer_id,id)`。姓名和地址非空，电话为 11 位数字。 |

用户名格式、密码和昵称长度按 FR-AUTH-06/07 校验。注册写入固定顾客角色；初始化预置管理员。资料修改只更新允许字段。改密在账户事务中验证原密码，保存新哈希并递增 `auth_version`；Spring Security 将登录时的版本与当前版本比较，使全部旧 Session 失效（FR-AUTH-08、AC-76～82）。

地址物理删除后，订单及下单确认仍保留各自所需信息。订单中的收件人、电话和地址是独立快照；确认内容中的原地址编号只用于辨认请求，不设指向地址簿的外键（FR-ADDR-02、AC-72）。

### 2.2 目录与库存

| 表 | 字段与类型 | 主外键、约束与索引 |
| --- | --- | --- |
| `category` | `id BIGINT`；`name TEXT`；`enabled BOOLEAN` | PK `id`。删除前验证分类下没有游戏，由游戏外键兜底；名称允许重复。 |
| `game` | `id BIGINT`；`category_id BIGINT`；`name TEXT`；`languages JSON`；`player_counts JSON`；`daily_rent DECIMAL(12,2)`；`deposit DECIMAL(12,2)`；`total_stock INT`；`occupied_stock INT`；`published BOOLEAN` | PK `id`；FK `category_id → category.id`；INDEX `(category_id,published,id)`；`occupied_stock` 初值 0；CHECK `0 <= occupied_stock AND occupied_stock <= total_stock`，定价非负、布尔值合法。 |

`languages` 为去重语言值数组，`player_counts` 为支持的正整数人数集合，由目录模块验证格式。名称采用文本匹配，语言和人数按集合成员筛选；可租库存按游戏行上的计数计算，后续依据实际查询计划决定是否补充索引（FR-CAT-01/02）。

每款游戏保存总量和当前占用数量：

> 可租量＝`game.total_stock - game.occupied_stock`，不持久化 `available_stock`。

每条订单明细代表该款游戏一张。成功建单使对应游戏占用数各加 1；首次合法取消或归还完成使其各减 1，支付及其他履约操作保持计数。目录与库存执行原子条件更新，订单模块协调状态、计数、适用退款与日志同事务提交；具体条件见 §4.2、§5（FR-CAT-06、FR-ORD-07；AC-33/34/39～41）。

### 2.3 租赁车与下单确认

| 表 | 字段与类型 | 主外键、约束与索引 |
| --- | --- | --- |
| `rental_cart` | `customer_id BIGINT`；`rental_days TINYINT` 可空 | PK/FK `customer_id → account.id`；租期为空表示尚未选择，有值时 CHECK 为 3～30。 |
| `cart_item` | `customer_id BIGINT`；`game_id BIGINT` | PK `(customer_id,game_id)`；FK `customer_id → rental_cart.customer_id`、`game_id → game.id`；INDEX `game_id` 支持外键。同款一行，数量恒为 1。 |
| `checkout_confirmation` | `id BIGINT`；`customer_id BIGINT`；`confirmation_key BINARY(16)`；`request_content JSON`；`created_at DATETIME(6)` | PK `id`；FK `customer_id → account.id`；UNIQUE `(customer_id,confirmation_key)`。标识为随机 UUID，内容登记后固定。 |

`request_content` 保存规范化的游戏编号集合、统一租期和所选地址编号。先拒绝重复游戏，再按编号排序；按结构和值比较内容，忽略 JSON 属性顺序。价格及地址文本在实际建单时从所属模块读取并冻结，客户端提交的金额不能成为结算依据。

确认标识先用独立短事务登记并绑定内容，登记成功才允许提交建单。相同标识登记重试须匹配原内容；并发插入由唯一键裁决，发生冲突后结束当前事务，再读取原关联。登记本身不产生订单、占用或支付期限。建单失败时关联仍保留；改变内容需新确认标识（FR-ORD-10/11；AC-35～38）。

### 2.4 订单与快照

`rental_order` 的字段按职责分组如下，均由租赁订单模块写入。

| 字段组 | 字段与类型 | 规则 |
| --- | --- | --- |
| 标识与归属 | `id BIGINT`；`customer_id BIGINT`；`confirmation_id BIGINT` | PK `id`；FK 分别指向 `account.id`、`checkout_confirmation.id`；UNIQUE `confirmation_id`。建单验证确认记录属于同一顾客。 |
| 状态与租期 | `status VARCHAR(24)`；`rental_days TINYINT` | 状态取下述七值，租期 CHECK 3～30，创建后固定。 |
| 金额快照 | `rent_amount DECIMAL(18,2)`；`deposit_amount DECIMAL(18,2)` | 金额非负，分别与全部明细按原定价计算的结果一致；应付金额取两者之和。 |
| 地址快照 | `recipient_name VARCHAR(30)`；`phone CHAR(11)`；`address_text VARCHAR(200)` | 复制建单时选定的本人地址，沿用地址字段校验；创建后固定。 |
| 建单与支付期限 | `created_at DATETIME(6)`；`payment_due_at DATETIME(6)` | 截止为创建时间＋5 分钟，首次保存后固定。 |
| 模拟支付 | `payment_result VARCHAR(16)`、`paid_at DATETIME(6)`，均可空 | 两列同时为空或结果为 `SUCCESS` 且有首次时间；支付金额为原租金＋原押金。 |
| 取消 | `cancelled_at DATETIME(6)`、`cancel_reason VARCHAR(24)`，均可空 | 原因为 `CUSTOMER/PAYMENT_TIMEOUT`，仅取消时写入一次。 |
| 模拟退款 | `refund_result VARCHAR(16)`、`refund_amount DECIMAL(18,2)`、`refunded_at DATETIME(6)`，均可空 | 三列同时为空或同时有值且结果为 `SUCCESS`；退款随合法取消或完成写入一次。 |
| 发货 | `shipping_tracking TEXT`、`shipped_at DATETIME(6)`、`auto_receive_at DATETIME(6)`，均可空 | 首次合法发货一起保存；单号非空，自动收货期限＝发货时间＋72 小时。 |
| 收货与截止 | `received_at DATETIME(6)`、`receipt_source VARCHAR(16)`、`return_due_at DATETIME(6)`，均可空 | 来源为 `CUSTOMER/SYSTEM`；收货时间即起租时间，归还截止＝收货时间＋租期×24 小时。 |
| 归还 | `return_tracking TEXT`、`return_submitted_at DATETIME(6)`、`completed_at DATETIME(6)`，均可空 | 提交时保存首个非空单号及提交时间，收齐确认时保存完成时间。 |

查询索引：`(customer_id,created_at,id)` 用于本人订单；`(status,payment_due_at,id)`、`(status,auto_receive_at,id)` 用于两类到期扫描，其状态前缀也支持管理端阶段筛选。逾期从租赁及归还阶段订单计算；全历史统计按 §7 汇总。

| 表 | 字段与类型 | 主外键、约束与索引 |
| --- | --- | --- |
| `order_item` | `order_id BIGINT`；`game_id BIGINT`；`game_name_snapshot TEXT`；`daily_rent_snapshot DECIMAL(12,2)`；`deposit_snapshot DECIMAL(12,2)` | PK `(order_id,game_id)`；FK 分别指向 `rental_order.id`、`game.id`；INDEX `(game_id,order_id)`；快照金额非负。每行数量为 1，保存后固定。 |

状态取值及必须同时成立的数据：

| 状态 | 支付、退款与关键时间 | 库存 |
| --- | --- | --- |
| `PENDING_PAYMENT` 待支付 | 支付和退款为空 | 全单占用 |
| `PENDING_SHIPMENT` 待发货 | 已支付，退款为空 | 全单占用 |
| `SHIPPED` 已发货 | 已支付，有单号、发货时间和自动收货期限 | 全单占用 |
| `RENTING` 租赁中 | 已支付，有收货/起租时间、来源和归还截止 | 全单占用 |
| `RETURNING` 归还中 | 已支付，有首个归还单号及提交时间，退款为空 | 全单占用 |
| `COMPLETED` 已完成 | 保留前序时间，有完成时间；模拟退款成功且金额＝原押金 | 全单已释放 |
| `CANCELLED` 已取消 | 有取消时间/原因；未支付时退款为空，已支付时退款成功且金额＝原租金＋押金；发货信息为空 | 全单已释放 |

状态枚举、字段成组为空/有值、金额及同表时间关系用 CHECK 约束；前序时间和结果沿后续状态保留。除已支付取消及已完成外，退款字段均为空。合法状态迁移、明细总额及全单库存计数增减由业务事务保证。状态历史统一保存为 §2.6 的订单状态迁移日志（FR-ORD-03～07、FR-PAY-16、FR-REC-02）。

逾期不另存标志或天数：以 `return_submitted_at` 为优先计时终点，否则取系统当前时间；终点≤归还截止时为 0，超过部分按 24 小时向上取整。首次提交时间固定即可保持归还中及完成后的逾期结果（FR-REC-03/04；AC-56/59～61）。

### 2.5 发货通知与发送记录

| 表 | 字段与类型 | 主外键、约束与索引 |
| --- | --- | --- |
| `shipment_notice` | `order_id BIGINT`；`recipient_email TEXT`；`message_id VARCHAR(255)`；`subject TEXT`；`body TEXT`；`created_at DATETIME(6)`；`round_no INT`；`attempt_no TINYINT`；`state VARCHAR(16)`；`next_attempt_at DATETIME(6)` 可空 | PK/FK `order_id → rental_order.id`，每单一份通知；UNIQUE `message_id`；INDEX `(state,next_attempt_at,order_id)`；轮次≥1，当前轮已开始尝试次数 0～4。 |
| `mail_attempt` | `id BIGINT`；`notice_order_id BIGINT`；`round_no INT`；`attempt_no TINYINT`；`started_at DATETIME(6)`；`finished_at DATETIME(6)`；`recipient_email TEXT`；`result VARCHAR(16)`；`failure_reason TEXT` 可空 | PK `id`；FK `notice_order_id → shipment_notice.order_id`；UNIQUE `(notice_order_id,round_no,attempt_no)`；轮次≥1，尝试序号 1～4，结束时间≥开始时间，结果为 `SUCCESS/FAILURE`；失败必须记录经脱敏的原因。 |

通知由发货通知模块使用订单传入的信息生成标题、正文和固定 Message-ID，首次发货时冻结收件邮箱及内容。状态为 `READY`（待首次发送）、`SENDING`、`WAITING`（等重试）、`SUCCEEDED`、`EXHAUSTED`（本轮四次全失败）。READY/WAITING 有下次时间，其余为空。

当前轮次保存在通知上，历史轮次通过发送记录保留，查询按通知、轮次、尝试序号排列。成功/失败记录在一次实际调用结束后追加；业务代码和管理员均不覆盖历史结果（FR-SHIP-02/03/05～08；AC-62～65）。

### 2.6 共用操作记录

| 表 | 字段与类型 | 主外键、约束与索引 |
| --- | --- | --- |
| `operation_log` | `id BIGINT`；`actor_kind VARCHAR(16)`；`actor_id BIGINT` 可空；`source VARCHAR(16)`；`action VARCHAR(48)`；`entity_type VARCHAR(32)`；`entity_id BIGINT` 可空；`result VARCHAR(16)`；`detail JSON` 可空；`occurred_at DATETIME(6)`；`recorded_at DATETIME(6)` | PK `id`；FK `actor_id → account.id`；INDEX `(entity_type,entity_id,id)`、`(recorded_at,id)`、`actor_id`。操作者为 `CUSTOMER/ADMIN/SYSTEM/ANONYMOUS`；来源为 `REQUEST/SCHEDULER`；结果为 `SUCCESS/REJECTED/FAILED`。 |

`entity_type/entity_id` 是通用业务引用，允许记录已删除地址、空分类或尚未生成订单的失败，故不设目标外键。订单状态事件固定使用 `entity_type=ORDER`、订单编号及 `action=ORDER_STATE_CHANGED`。订单模块校验合法迁移并提供以下信息，共用操作记录检查必需字段后追加保存：

| 信息 | 保存规则 |
| --- | --- |
| 原状态、新状态及原因 | `detail.from_status/to_status/reason` 必填；创建的原状态为 JSON null，其余必须是合法迁移；`result=SUCCESS`。 |
| 操作者与来源 | 顾客/管理员保存其账户编号；系统操作的编号为空。`source` 区分请求触发与调度触发，`reason` 区分主动取消、支付超时、手动/自动收货等业务原因。 |
| 业务生效时间 | `occurred_at` 取订单该次动作的有效时间；自动收货取首次发货＋72 小时。 |
| 日志记录时间 | `recorded_at` 为实际追加日志时的数据库时间；延迟执行的自动收货保留上述两种时间。 |

订单创建或条件状态更新成功后，在同一事务追加一条对应状态事件；重复请求未改变状态时直接返回原结果，不追加成功迁移。日志保存失败使关联状态、库存计数及退款一起回滚。订单模块提供事件，共用能力负责持久化；通过对象索引筛选该订单的状态事件即可追溯 FR-ORD-05 所需历史，订单上的关键时间及截止字段继续保留。

库存增减记录关联订单编号、游戏编号及增减量，总量调整记录目标总量和当时占用数；支付/退款记录相应金额与结果。与订单状态迁移属于同一次操作的信息可合入该事件的 `detail`，各模块协作提供实际结果，满足 NFR-AUD-01。日志按管理员权限查询、持续保留且只追加；密码、哈希、Session 凭据、SMTP 授权码和完整请求体不写入日志（FR-LOG-01/02、NFR-SEC-03、NFR-PRIV-01；AC-71/73）。

## 3. 核心 ER 图

图中展示主链及基数；日志与订单的虚线为 `entity_type/entity_id` 逻辑引用，不表示外键。操作者外键见字段表。

```mermaid
erDiagram
    account ||--o{ address : "拥有"
    account ||--o| rental_cart : "维护"
    rental_cart ||--o{ cart_item : "包含"
    game ||--o{ cart_item : "被暂存"
    account ||--o{ checkout_confirmation : "确认"
    checkout_confirmation ||--o| rental_order : "最多生成一单"
    account ||--o{ rental_order : "拥有"
    category ||--o{ game : "分类"
    rental_order ||--|{ order_item : "包含快照"
    game ||--o{ order_item : "历史引用"
    rental_order |o..o{ operation_log : "订单事件逻辑引用"
    rental_order ||--o| shipment_notice : "首次发货生成"
    shipment_notice ||--o{ mail_attempt : "逐次发送"

    rental_order {
        bigint id PK
        bigint customer_id FK
        bigint confirmation_id FK,UK
        varchar status
        decimal rent_amount
        decimal deposit_amount
        datetime payment_due_at
        datetime paid_at
        decimal refund_amount
        datetime refunded_at
    }
    order_item {
        bigint order_id PK,FK
        bigint game_id PK,FK
        text game_name_snapshot
        decimal daily_rent_snapshot
        decimal deposit_snapshot
    }
    game {
        bigint id PK
        bigint category_id FK
        int total_stock
        int occupied_stock
        boolean published
    }
    shipment_notice {
        bigint order_id PK,FK
        text recipient_email
        int round_no
        int attempt_no
        varchar state
        datetime next_attempt_at
    }
    operation_log {
        bigint id PK
        varchar actor_kind
        bigint actor_id FK
        varchar source
        varchar action
        varchar entity_type
        bigint entity_id
        varchar result
        json detail
        datetime occurred_at
        datetime recorded_at
    }
```

## 4. 事务协调与锁规则

### 4.1 跨模块事务

租赁订单的业务入口开启本地事务，目录与库存、账户与资料和发货通知的协作接口使用同一数据源、同一事务管理器并加入该事务。库存变更、通知登记及成功操作日志不得独立提交。基础设施只负责触发、持久化和输出，业务判断留在所属模块。

可用 Spring 的 `REQUIRED` 传播组织业务入口，对必须随订单执行的内部写入要求已有事务；事务边界须经过有效的 Spring 事务代理。异常导致内层事务标记回滚时，外层捕获异常也不能将其恢复为可提交事务。[Spring 事务传播依据](https://docs.spring.io/spring-framework/reference/6.2/data-access/transaction/declarative/tx-propagation.html)

### 4.2 锁顺序与约束分工

`FOR UPDATE` 保护确认记录及订单的读后决策，`FOR SHARE` 保护分类、地址等需要保持稳定的数据。游戏库存直接用原子条件更新取得排他锁并保留至事务结束，成功后可在该锁保护下读取价格快照；库存增减和总量调整无需再先读一次游戏排他锁。[MySQL 锁定读](https://dev.mysql.com/doc/refman/8.0/en/innodb-locking-reads.html)、[更新加锁规则](https://dev.mysql.com/doc/refman/8.0/en/innodb-locks-set.html)

| 操作 | 加锁顺序与用途 |
| --- | --- |
| 建单 | 确认记录排他锁 → 账户/所选地址共享锁 → 分类按编号升序共享锁并校验启用 → 游戏按编号升序执行条件预扣 → 保存订单、明细及日志。已有订单的确认重试在目录校验前返回原单。 |
| 已有订单操作 | 先锁订单；发货再经账户模块共享锁读取邮箱；取消/完成先取得首次合法状态变更，再按游戏编号升序条件减占用；同事务登记通知或追加日志。一次事务处理一单。 |
| 目录与分类变更 | 涉及分类归属时先锁相关分类（多分类按编号升序），再更新游戏；启停/删除分类锁分类行。只调价、上下架或调总库存直接更新游戏取得行锁，随后不再取得分类锁。 |
| 地址/资料维护 | 账户行在前，地址行在后；待修改对象用排他锁。与建单、发货的共享读取形成明确先后顺序。 |
| 邮件任务 | 只锁通知，再追加发送记录及日志；不锁订单或目录数据。 |

建单先读取游戏所属分类以确定锁集合；锁定分类并确认启用后，每款预扣条件同时包含“分类编号仍为已检查值、游戏已上架、占用数小于总量”。若分类归属已变，整笔回滚后重读并有限重试；其余条件失败则整单拒绝并指出具体游戏。分类停用与共享锁互斥，游戏下架与预扣更新互斥：停用/下架先成立则建单失败，建单先取得保护并提交则后续变更按已有订单规则处理。分类删除在锁内检查全部游戏，新增/移动游戏遵守分类先行顺序（AC-43/44/75）。

| 库存操作 | 原子条件与结果 |
| --- | --- |
| 建单预扣 | 按主键定位游戏，满足上述目录条件及 `occupied_stock < total_stock` 时将占用数加 1。每款受影响行数必须为 1；任一款为 0，回滚本单全部预扣和业务写入。 |
| 首次取消/完成释放 | 依据持锁订单的完整 `order_item`，按游戏编号升序，在 `occupied_stock >= 1` 时各减 1。任一款为 0 是一致性错误，整笔回滚；释放不检查上架或分类启用状态。 |
| 调整总库存 | 按主键定位游戏，仅在新总量非负且 `新总量 >= occupied_stock` 时写入 `total_stock`，保持占用数不变；条件不满足保留原值。 |

预扣和释放均以数据库中的当前计数加减，避免应用层读数后覆盖写入。总量调整按匹配行数判断条件，写入相同总量仍视为合法无变化；Connector/J 使用 `useAffectedRows=false` 的匹配行语义，测试覆盖保持原值的情况。[Connector/J 行数语义](https://dev.mysql.com/doc/connector-j/en/connector-j-connp-props-connection.html)

| 机制 | 承担的责任 |
| --- | --- |
| 行锁 | 订单锁串行化同单决策；分类共享锁保护可租资格；库存更新自身的排他锁串行化同款游戏的计数和总量变化。 |
| 状态条件更新 | 限定订单预期状态及首次时间为空等条件，一次更新状态、首次时间及适用退款字段；成功变更 1 行才释放库存并追加成功状态事件。0 行按已保存结果处理，不执行后续副作用。 |
| 唯一约束 | 保证用户名唯一、每确认最多一单、每单同款一个明细、每单一份通知、每轮每次一个发送结果。状态事件去重由订单锁与首次状态变更控制。 |
| 外键与 CHECK | 保证引用、字段范围及 `0 <= occupied_stock <= total_stock`；计数与有效订单明细一致、金额及合法迁移由业务事务保证。 |

数据库死锁或锁等待超时时，显式结束并回滚整笔事务，再以相同确认标识/订单操作在新事务中有限重试；重试次数和超时值在实施时配置。库存不足等已明确的业务拒绝，在回滚本次已有预扣后返回，不能携带部分写入正常提交；到期拒付需要提交取消结果，单独按 §5.2 处理。提交结果因连接故障未知时先读取原业务结果，再决定重试。固定锁顺序降低死锁概率，调用方仍须具备整笔重试能力。[MySQL 死锁处理](https://dev.mysql.com/doc/refman/8.0/en/innodb-deadlocks-handling.html)

## 5. 核心事务与并发结果

下列事务将订单状态、适用的库存/金额变化及 `operation_log` 中的成功状态事件一起提交；只有提交成功才向调用方报告业务成功。

### 5.1 建单与全单占用

1. 校验顾客身份，锁本人确认记录并比较规范化请求内容。已有关联订单时返回其当前结果，包括已取消订单。
2. 验证非空、同款唯一、租期合法；经账户模块锁定并验证现存本人地址，经目录模块按 §4.2 锁定全部相关分类并检查启用状态。
3. 目录与库存按游戏编号升序执行条件预扣，每款占用数加 1 后读取受同一事务行锁保护的当前价格和名称。任一款失败即整笔回滚；游戏条件检查与预扣在同一更新中完成。
4. 全部预扣成功后取建单时间，保存订单、完整明细、金额/地址快照、5 分钟期限及创建状态事件，再提交。任何写入或日志失败均回滚订单、明细和全部计数变化；已登记的确认内容保持原绑定。

两个请求争抢最后一份库存时，先更新并提交者占用成功；后者按当前计数重新判断条件，受影响行数为 0，整单失败。包含 A、B 的订单按同一编号顺序更新；若 B 不足，已对 A 增加的占用数也随整单回滚（AC-33/34）。

总库存调整与预扣更新竞争同一游戏行锁。若“总量 2、占用 1”先降至 1，之后预扣条件失败；若建单先将占用增至 2，调整条件失败。释放只减占用计数，总量保持管理员最后合法设置的值（AC-39～41）。

### 5.2 支付、到期与取消

所有入口先校验身份/归属，再取得订单排他锁。支付先检查首次支付结果：已有成功时直接返回首次时间和当前订单状态；未支付且已取消则拒绝新的支付。

对仍待支付的订单，取得锁后重新取判定时间 `t`：`t < payment_due_at` 才能条件更新为待发货，并一起写入首次支付时间和成功结果；否则执行到期取消及全单释放。自动取消入口采用相同状态和期限判断，已支付订单跳过（AC-29～32/46）。

| 锁内合法状态 | 取消事务写入 |
| --- | --- |
| 待支付 | 已取消、首次取消时间/原因、全单占用释放；支付与退款保持为空。 |
| 待发货 | 已取消、首次取消时间/原因、全单释放、原租金＋押金的首次模拟退款成功。 |
| 已取消 | 返回原取消及适用退款结果。 |
| 已发货及后续 | 拒绝取消，返回当前阶段和归还提示。 |

取消/完成先在订单锁内用一次条件更新保存目标状态、首次时间及适用退款字段，满足同表 CHECK；成功变更 1 行后，再读取本单全部明细，调用目录与库存逐款条件减 1。所有游戏更新成功次数应等于明细数，任一失败回滚状态、计数、退款和日志。重复请求在订单状态判断阶段返回原结果；单款占用数足够不是允许重复释放的依据。

支付先提交则取消按已支付处理；未支付取消先提交则支付失败。发货先提交则取消失败；取消先提交则发货失败。行锁覆盖判断和全部写入，形成唯一合法生效顺序（AC-47～50）。

**到期拒付的提交边界：** “支付已过期，订单已取消”是需要提交的业务结果。订单服务完成取消、占用计数释放及对应成功状态日志后正常返回该结果，由事务代理提交，随后 Controller 转成相应响应。不能在这些写入后抛业务异常使其回滚，也不能靠捕获已被标记回滚的异常继续提交。若实际数据库或日志写入失败，则整笔回滚并报告本次未完成，后续任务继续处理（FR-PAY-07、NFR-CONS-01）。

### 5.3 发货与通知待办

锁订单并确认待发货，读取并锁定顾客当前邮箱，取首次发货时间。在同一事务中保存发货状态、首个单号、发货时间、72 小时期限，并调用发货通知模块登记唯一待办：第 1 轮、尝试次数 0、READY、立即可发送。邮箱、邮件内容和 Message-ID 一起冻结。

发货状态事件与订单、通知同事务保存，占用计数保持不变。事务失败则三者均不生效；提交后触发邮件执行，数据库待办扫描提供恢复入口。SMTP 调用在事务外，邮件失败只改变通知进度（AC-07/48/57/64/65）。

### 5.4 收货、归还与完成

| 操作 | 同一订单事务内的处理 |
| --- | --- |
| 手动/自动收货 | 锁订单，已有收货时间则返回原结果。仍已发货时，若当前判定时间早于自动期限，由合法手动操作以该时间生效；达到期限则以原 `auto_receive_at` 自动生效。一起写入租赁中、收货来源/时间和租赁截止。 |
| 提交整单归还 | 锁本人订单，确认租赁中且单号非空，取实际成功判定时间并保存归还中、首个单号及提交时间。逾期计算从此固定用该时间，保留全部占用及押金。 |
| 管理员确认收齐 | 锁归还中订单，一次条件更新保存已完成、首次完成时间、原押金金额及首次模拟退款成功；成功后按明细和固定游戏顺序条件减占用，同一事务提交。 |

每次首次状态变更同事务追加状态事件；自动收货的 `occurred_at` 取原自动期限，`recorded_at` 取实际记录时间。收货和提交归还保持占用计数。已进入归还中/完成的收货重试返回首次结果；已完成后的归还重试保留完成阶段和退款结果，计数、退款及成功状态日志均不重复写入（AC-51/53～61）。

### 5.5 记录与失败

成功状态、库存和金额变化的日志与业务一起提交。尚无业务写入的校验拒绝可正常返回并记录原因；已发生部分预扣的业务拒绝及数据库/一致性失败先回滚整笔事务，再另行追加对应拒绝或失败日志。回滚后的记录不使用成功状态事件，已成功操作的重复请求也不追加迁移。一次 SMTP 调用的结果记录、通知进度和邮件操作日志同一短事务提交。

## 6. 幂等与后台任务

### 6.1 重复请求

| 操作 | 稳定依据及重复处理 |
| --- | --- |
| 下单 | `(顾客,confirmation_key)` 唯一绑定内容，订单唯一引用确认记录。刷新/重开沿用原标识；新确认使用新标识。即使内容相同，新标识也独立建单。旧标识改变内容拒绝，重试原单优先于检查最新价格、地址和目录。 |
| 支付/取消/退款 | 锁订单后先读首次结果，再判断当前状态；首次成功时间和金额固定。支付成功后又取消的重试同时返回原支付成功与当前取消/退款结果。 |
| 发货/收货/提交归还/确认归还 | 以订单中对应首次单号、时间和结果为依据；重复请求返回原值，即使携带不同单号也不覆盖已成功结果。尚未成功时按输入及当前状态校验。 |
| 库存增减 | 确认关联保证建单预扣一次；订单行锁与首次合法取消/完成保证全单释放一次。计数条件保护数值范围，幂等性由订单业务结果保证。 |
| 邮件手动重试 | 请求携带所针对的失败轮次。锁通知，仅当该轮仍为当前轮且已 EXHAUSTED 时递增轮次、次数归零并进入 READY；重复旧轮次请求返回已经启动的新轮结果。即使新轮也已失败，旧请求仍不能再开启一轮。 |

接口返回“首次动作结果＋订单当前结果”，避免以原动作的目标状态覆盖后续状态。身份、角色及归属检查始终在返回原结果之前执行（NFR-CONS-02、NFR-SEC-02/03）。

### 6.2 到期扫描与正常重启

| 任务 | 数据库筛选依据 | 执行与恢复 |
| --- | --- | --- |
| 支付超时 | 待支付且 `payment_due_at ≤ 当前时间` | 分批取候选编号，每单独立事务，锁后复核；取消、计数释放及状态日志一起提交。重启沿用原截止；已支付/取消单跳过。 |
| 72 小时自动收货 | 已发货且 `auto_receive_at ≤ 当前时间` | 每单调用同一收货业务能力，状态与日志同事务保存；迟到任务保留原生效时间和实际记录时间，保持库存计数。 |
| 邮件待办/重试 | READY/WAITING 且 `next_attempt_at ≤ 当前时间` | 独立邮件执行通道逐份处理，沿用原收件人、轮次和次数；停机期间到期的事项启动后继续。 |

扫描仅负责发现候选，锁内业务条件才决定能否生效。每批有界、逐单提交，一单失败不回滚其他订单；扫描游标和调度器内存不作为完成依据。订单任务与 SMTP 使用分开的执行通道，邮件等待不阻塞支付超时及自动收货。

邮件恢复范围为正常启停：停止领取新任务，等待正在发送的邮件返回并提交结果后退出；连接、读取、写入设置有限超时。发送过程中进程被强制终止的恢复留在范围外。订单期限始终以数据库为准，重启沿用原倒计时。

### 6.3 邮件发送事务边界

提交后的立即触发与周期扫描进入同一个单线程邮件执行通道，数据库通知行控制发送资格。

1. **领取短事务：** 锁通知，检查 READY/WAITING、到期和本轮次数少于 4；将次数加 1，状态改为 SENDING，清空下次时间，提交。
2. **事务外实际发送：** 使用固定收件人、标题、正文和 Message-ID 调用 Spring Mail，记录实际开始/结束时间及返回结果。成功表示 SMTP 服务确认接受本次发送。
3. **结果短事务：** 锁通知并匹配轮次、尝试序号及 SENDING；追加一条 `mail_attempt`。成功转 SUCCEEDED；失败且本轮未满 4 次，转 WAITING、下次时间＝本次失败结束时间＋1 分钟；第 4 次失败转 EXHAUSTED，结束自动重试。

发送结果已取得但落库暂时失败时，在当前运行进程内保留结果并重试结果事务，期间保持 SENDING，避免再次调用 SMTP。结果事务响应丢失时，先按发送记录唯一键读取已提交结果。单线程邮件通道与行锁共同防止同一通知重叠发送；其他请求只登记待办，不直接发信。

管理员开启新轮时只改变当前轮次及调度状态，使用原收件人和内容，旧发送记录保留。发送中、等待重试或已经成功时，手动请求返回原安排。正常情况下每轮最多 4 次实际调用，只有全部失败才可新开一轮（FR-SHIP-05/06/08）。

业务层通过唯一通知、轮次条件和已保存成功结果减少重复发送；固定 Message-ID 和内容便于识别重复邮件。SMTP 超时重试仍可能重复投递，收件端去重不能由本系统保证，重复邮件也不重复推进订单。[SMTP 重复投递说明](https://www.rfc-editor.org/rfc/rfc5321.html#section-6.1)

## 7. 统计与读取

运营查询通过租赁订单的只读能力，在一次一致性快照内得到三项全历史指标（FR-REP-01～05；AC-69/70）：

| 指标 | 数据来源与计算 |
| --- | --- |
| 订单总数 | `rental_order` 全部行数；确认记录和失败建单不计入。 |
| 模拟租金收入 | 支付成功且当前状态不是 CANCELLED 的订单，汇总 `rent_amount`。 |
| 各游戏租赁次数 | 上述有效已支付订单连接 `order_item`，按 `game_id` 计数；复合主键确保每单每款只计一次。 |

订单列表与详情依据 `rental_order` 的当前状态、关键时间、金额、单号以及明细快照展示历史订单；状态日志用于管理员审计和验收追踪，不构造前端时间线，也不新增时间线页面、组件或专门 API。顾客查询限定本人订单；管理员读取订单履约快照与邮件结果，账户资料和完整地址簿仍由账户模块按本人权限提供。

公开可租库存直接计算 `total_stock - occupied_stock`，展示结果不替代建单的原子条件判断。上述三项经营统计继续只依据订单及明细汇总。

## 8. 设计验证与后续工作

下表是实现阶段需要执行的验证，本轮仅完成文档设计。

| 验证重点 | 预期断言 | 依据 |
| --- | --- | --- |
| 全单失败与最后一份争抢 | A 预扣后 B 条件更新为 0 时，全单计数恢复且无订单/成功状态事件残留；争抢最后一份最多一单成功 | AC-33/34 |
| 确认幂等与内容绑定 | 同标识唯一订单；旧内容返回原单；变更内容拒绝；新标识独立校验 | AC-35～38/45 |
| 调库存与建单交错 | 两种先后顺序分别得到明确成功/失败；保持原总量合法；始终满足计数约束，释放不恢复旧总量 | AC-39～41 |
| 目录变化与建单交错 | 分类停用/游戏下架先成立则整单拒绝；建单先受保护则已有订单按原规则履约；移动分类时重新校验锁集合 | AC-43/44/75 |
| 支付截止及取消/发货竞争 | 截止前可付、截止即取消；到期拒付响应后从新连接读到已取消和已释放；各竞争仅合法结果成立 | AC-31/32/47～50 |
| 发货待办原子性 | 在通知登记处注入数据库失败，发货一起回滚；SMTP 失败后发货及 72 小时期限保留 | AC-07/48/64/65 |
| 收货及整单归还 | 迟到扫描保留原 72 小时时刻；首次归还提交冻结逾期；完成/退款/释放一起提交一次 | AC-51/53～61 |
| 邮件重试与正常重启 | 第 1～4 次成功均立即停；四次失败后停；旧失败轮次重试只开一轮；正常重启保持邮箱、轮次、次数和下次时间 | AC-62～66；本轮恢复边界 |
| 快照、统计及权限 | 改价/删地址不改历史；取消移除收入和次数；完成保留；越权读写拒绝 | AC-42～45/67～82 |
| 库存计数与实际订单一致 | 在同一只读快照中，逐游戏核对 `occupied_stock` 等于待支付、待发货、已发货、租赁中、归还中订单的明细行数；无有效明细时为 0 | FR-CAT-06、NFR-CONS-01/02 |
| 状态日志与事务一致 | 每次真实迁移一条事件；重复请求无新增成功迁移；日志落库失败时状态、计数、退款全部回滚；自动收货区分生效/记录时间 | FR-ORD-05、NFR-AUD-01；AC-49/51/55/73 |

计数一致性检查覆盖正常建单、失败回滚、重复请求、超时/主动取消、归还完成及并发场景；使用通过合法业务操作形成的订单数据，核对时包含所有游戏。该检查用于验证，不增加运行时统计表或库存修正任务。本次简化未改变需求行为，未发现因此无法满足的 SRS 或验收场景。

下一阶段处理：

1. API 请求/响应契约：确认标识在刷新、重开和内容变更时的传递，失败轮次参数，首次结果与当前状态的表达，错误码、分页和权限矩阵。
2. 账户安全细化：登录/改密与 `auth_version` 检查的并发时序、Session 失效及 CSRF 交互；字段校验错误与允许的输入长度/精度。
3. 持久化实现：事务代理入口、加锁查询与受影响行数检查、所有 CHECK 表达式、外键锁顺序核验及实际查询计划；调度批量、扫描周期、数据库/SMTP 超时和有限重试参数。
4. 验证落地：按上表准备确定性的并发时序、回滚故障注入、邮件测试服务及正常启停测试，执行后再记录证据。
