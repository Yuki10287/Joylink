# JoyLink 旧代码不足：代码证据与当前状态

核对日期：2026-10-14。本文件围绕类型、分层、持久化、事务和前端代码组织评价，不把“功能尚未完成”本身作为代码质量缺陷，也不将手写 SQL 的数量当成唯一标准。

## 1. 比较对象与结论

- **来源旧版**：本地 main 的 cdf55620c767845640b7ccc91b64ac03f232bc91。这里只描述已读取的本地提交，不声称它是远端此刻的最新版本。
- **整合基线**：rebuild 的 efec726。包含 main 的业务增量，并保留当前工程配置；用于定位工程治理前的代码问题。
- **已提交治理版**：rebuild 的 82215f4。
- **当前工作区**：在 82215f4 上补齐 Lombok、删除重复 CRUD 包装、精简订单分页等，尚未提交。下文“当前”包含这些改动。

旧版有可用的业务切片、事务、行锁、状态前置条件和数据库约束；主要短板是类型约束弱、业务与技术边界混杂、持久化操作分散，以及前端职责过度集中。它不是每一处都写错，也不能因业务测试通过就认定结构已经合理。

同时要分清责任：旧代码原本采用 MyBatis，手写 XML 属于其技术选择；在已经决定使用 MyBatis-Plus 后仍保留大量可替代操作，是后续迁移没有充分完成，不能全部归咎于原作者。

## 2. 前后状态概览

以下计数来自对应 Git 提交或当前源码的静态核对。

| 问题 | 工程治理前的事实 | 当前状态 |
| --- | --- | --- |
| 固定业务值散写 | 来源 main 与 efec726 后端均为 0 个 enum 文件 | 已提交版有 15 个业务枚举，前端集中枚举和映射已建立 |
| 业务接口缺失 | 9 个 @Service 类，0 个 Service 接口 | 已提交版有 10 个 Service 接口，业务实现移入 impl |
| 持久化框架只停在依赖层 | efec726 保留 MP 依赖，但 0 个 Mapper 继承 BaseMapper | 已有 7 个 BaseMapper；当前仍有 8 份 XML、37 条增删改查语句 |
| Lombok 使用不一致 | 部分目录类已用，许多实体和注入构造器仍手写 | 当前工作区额外替换 174 个访问器、16 个注入构造器和 15 个枚举的重复代码 |
| 页面职责集中 | 来源 main 与 efec726 的 App.vue 均为 1769 行 | 已拆成 Router、Layout、views、API、stores；App.vue 为 15 行 |
| 业务层反向依赖 Web | CurrentUser 位于 service 包并引用 Controller；邮件 Service 抛 HTTP 异常 | 已将身份适配移到 shared.security，业务错误经接口层转换 |
| 跨模块直接写表 | 支付 Mapper 写库存，发货 Mapper 写邮件和审计记录 | 已通过 InventoryService、ShipmentEmailService、AuditService 协调 |
| 网络请求占用数据库事务 | 旧邮件发送先锁记录，再在事务内等待 SMTP | 当前发送在事务外，结果通过短事务落库 |
| 正式安全框架未接入 | 手工 Session 与权限检查 | 仍未完成 Spring Security 安全链和 CSRF 切片 |

这里的“已改善”只针对对应问题，不代表新 SRS 已完整实现；新增文档也不改变现有代码状态。

## 3. 仍然存在：持久化迁移不彻底

### 3.1 普通 CRUD 与特殊 SQL 混在一起

当前 [RentalCartMapper.xml](../../backend/src/main/resources/mapper/order/cart/RentalCartMapper.xml) 的 countCartItem、insertCartItem、deleteCartItem，分别只是按购物车与游戏编号计数、插入和删除。

[RentalOrderMapper.xml](../../backend/src/main/resources/mapper/order/RentalOrderMapper.xml) 的订单明细、地址快照和状态历史写入、读取，也包含大量普通单表操作。“快照”“历史”描述业务含义，本身不是必须手写 SQL 的理由。

实际影响是维护人员需要重复维护列名、参数和结果映射。已有框架能承担的常规操作没有充分交给框架；添加字段和调整映射仍需修改多处。

### 3.2 一个用例 Mapper 涉及多种数据

当前 [RentalOrderMapper](../../backend/src/main/java/com/joylink/order/mapper/RentalOrderMapper.java) 既处理订单主表，又处理明细、地址快照、状态历史和购物车条目；[PaymentMapper](../../backend/src/main/java/com/joylink/order/payment/mapper/PaymentMapper.java) 除支付记录外还读取、修改订单并写状态历史。

这种按用例组织 SQL 的方式在原生 MyBatis 中可以工作。但继承 BaseMapper<RentalOrder> 只提供该实体对应的通用操作，不能自动替代其他表的持久化。只加一条继承声明，原有组织方式和重复 SQL 就会保留下来。

这些表部分属于同一订单模块，因此不能一概称为“非法跨模块写表”；具体问题是持久化责任与复用边界不够清楚。

### 3.3 同类订单操作分散

RentalOrderMapper、PaymentMapper、ShipmentMapper 都涉及 rental_order；创建、支付、发货、收货分别写状态历史，订单和订单明细的查询、映射也多处出现。

这不等于当前状态流转必然出错，但新增字段或修改规则时必须核对多个位置，容易遗漏。统一枚举解决了取值约束，尚未单独解决写入规则和映射分散的问题。

### 3.4 当前有理由保留的 SQL

[目录 SQL](../../backend/src/main/resources/mapper/catalog/GameCatalogMapper.xml) 包含多表关联、语言筛选及聚合；[库存 SQL](../../backend/src/main/resources/mapper/catalog/InventoryMapper.xml) 包含固定顺序锁定；部分状态更新使用数据库时间表达式。这些有明确行为或可读性理由，不能只为删 XML 而机械改写。

不过，“有库存”“有并发”“有状态条件”本身不足以证明必须手写 SQL。普通条件更新和数值增减同样可由 MP 表达。将 SQL 搬入字符串表达式也不等于减少了维护负担。

### 3.5 与 CampusHub 的差异

只读核对了 CampusHub 当前本地 backend/src/main：7 个 Mapper 均继承 BaseMapper，没有 Mapper XML。PickupServiceImpl 的 updateOnStatus 使用“ID＋预期状态”条件更新，并检查影响行数处理冲突；列表通过分页查询及批量补充关联信息组织。

它的业务流程可以复杂，而单次数据访问仍然常规。JoyLink 的部分目录查询确实采用了不同的关联/聚合方式，但不足以解释所有遗留 CRUD。

CampusHub 是此处框架使用和代码组织的参照，不是所有场景都必须照搬的模板，也不能由此推断其没有其他缺陷。

## 4. 已改善的旧版结构问题

### 4.1 业务状态缺少类型约束

旧版实体、DTO 和 Service 用 String 表达订单、支付、邮件等状态；ShipmentService 另有 Set<String> 保存合法状态，前端和 XML 又各自出现编码。

这要求多个位置人工保持一致，拼写和遗漏难以通过类型检查发现。当前后端枚举、前端枚举和稳定编码已经补上，应作为已治理事项，不再说“当前没有枚举”。

证据：efec726 的 order/shipment/service/ShipmentService.java、order/model/RentalOrder.java；当前 frontend/src/domain/enums.ts 和 backend 各 model 枚举。

### 4.2 分层存在反向依赖

旧版 account/auth/service/CurrentUser.java 直接依赖 AuthController.SESSION_USER_ID，还接收 Servlet 请求对象。旧版 ShipmentEmailService 使用 ResponseStatusException 和 HttpStatus 表达业务失败。

这使身份和通知业务与 Web 层耦合，复用及测试边界不清。当前身份适配已移到 shared.security，Service 业务错误经接口层转换。

证据：上述 efec726 文件；当前 [CurrentUser](../../backend/src/main/java/com/joylink/shared/security/CurrentUser.java)、[ApiExceptionHandler](../../backend/src/main/java/com/joylink/shared/web/ApiExceptionHandler.java)。

### 4.3 Service 契约和模块写入责任不足

旧版 Controller 注入具体 Service 类，Service 之间也直接依赖具体实现。旧版发货 Service 经 ShipmentMapper 同时写订单、历史、审计和通知；支付 Mapper 直接维护库存。

这让业务模块绕过对方能力入口，规则容易被分散实现。当前已增加业务接口，把库存、通知登记及审计写入交还所属模块，并由订单用例协调事务。

Service 接口是这里明确采用的工程约定，不应表述成 Spring 强制每个类都必须有接口。

### 4.4 SMTP 发送期间持有数据库锁

efec726 的 notification/service/ShipmentEmailService.send 标注 Transactional，先 mapper.lock，再调用 JavaMailSender.send，之后记录结果。

网络响应时间会延长事务和锁的占用；数据库回滚也无法撤销已被 SMTP 接受的邮件。当前已分离外部发送与短事务落库，并记录已验证的边界。不能据此进一步宣称实现了跨 SMTP 和数据库的绝对恰好一次投递。

证据：当前 [ShipmentEmailServiceImpl](../../backend/src/main/java/com/joylink/notification/service/impl/ShipmentEmailServiceImpl.java) 与工程验收记录。

### 4.5 错误契约按模块重复维护

旧版存在 AuthError、CartError、OrderError、PaymentError 等类型及散写错误码，各模块分别维护错误映射，公共错误语义难以统一校验。

当前使用共用 ApiError 和 ErrorCode。保留按模块映射具体业务异常的 handler 本身不是缺陷；需要统一的是对外契约和公共处理规则，不是文件数量。

### 4.6 前端集中在单个页面根组件

1769 行 App.vue 同时包含目录、账户、购物车、地址、订单、支付、管理入口和大量 loading/error 状态。问题不是行数本身，而是多个独立页面与用例共享一个修改范围。

当前已采用 TypeScript、Axios、Router、Layout、业务视图和共享状态组织。结构改善不等于界面视觉已经改善；此前工程迁移保留了现有样式，用户对页面观感的批评仍不能算已解决。

### 4.7 样板代码和框架使用前后不一致

旧版及首轮工程治理都留下许多纯访问器、纯赋值构造器、通用 CRUD 改名转调和分页重复逻辑。

当前未提交改动已经补齐大量 Lombok 使用、删除 5 个无意义包装方法，并让订单分页直接使用 MP 的总数。这个遗漏属于此次迁移验收不充分，不能全部算作旧代码的问题。

## 5. 当前安全边界与需求差异

### 正式安全链仍未完成

当前 application.yml 明确排除了 Spring Security 的若干自动配置；AuthController 和 shared.security.CurrentUser 仍使用手工 Session 适配，没有完成目标 SecurityFilterChain/CSRF 集成。

因此，“已经有 Session、BCrypt、统一身份辅助类”和“已经采用完整的 Spring Security 认证授权”是不同事实。原生内存 Session 是已确认选型，本身不是问题；尚未实现的框架安全链也不能因引入 starter 就算完成。

证据：[application.yml](../../backend/src/main/resources/application.yml)、[AuthController](../../backend/src/main/java/com/joylink/account/auth/controller/AuthController.java)。

### 旧行为不等于目标规格

当前仍有邮箱登录、固定租期、支付时扣库存、旧表模型等兼容行为。它们与当前 SRS 的差异应记录为实现范围和迁移差异，不能仅因为新设计作出了不同选择就断言原方案全部错误。

普通 CRUD 的精简、接口边界和枚举治理，不需要等待整个数据模型调整才能落实。具体行为差异见 [main 整合记录](../verification/2026-10-14-main-integration.md)。

## 6. 判断边界与验证证据

- 手写 SQL、Mapper XML、原生 Session、多模块 exception handler 的存在，都不能单独证明设计差。
- 相比抽象地评价“烂”，更有用的是指出哪条规则被违反、重复在哪里、修改会牵动什么，以及现状是否已经变化。
- 旧版已存在真实 MySQL 事务、库存竞争、重复操作及 SMTP 测试；不能继续沿用更早评审中的“只有 Mock、没有真实数据库验证”来描述它。
- 最近一次后端验证由上一轮代码修改实际执行：clean verify 共 166 项，165 通过、1 项原业务库凭据检查跳过；其中 51 项真实 MySQL 测试全部通过。它证明的是所覆盖的现有业务行为，不是新架构已全部落地。
- 本次整理只读取代码、Git 历史、相关聊天和既有验证记录，没有重新运行业务测试或修改业务代码。

详细执行证据见 [工程重构与样板补齐验收](../verification/2026-10-14-engineering-refactor.md)。对应的通用要求见 [通用编码与协作约束](coding-constraints.md)。
