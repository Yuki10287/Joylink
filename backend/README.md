# JoyLink 后端

当前分支已建立 Spring Boot 基础配置、统一响应与异常、目标 12 表的 Entity/Mapper，以及认证、账户、本人地址管理、目录与库存服务。订单模块已实现租赁车、确认内容绑定、建单与库存预占、模拟支付、取消与模拟退款、超时取消及顾客/管理员订单查询，并接入同事务操作记录。发货、收货、归还、通知及运营查询仍未实现，当前尚不能完成全部租赁流程。

业务依据为 [SRS](../docs/requirements/srs.md)和[验收场景](../docs/requirements/acceptance.md)，技术与事务依据为[系统架构](../docs/design/system-architecture.md)、[数据库设计](../docs/design/database-transactions.md)及[编码约束](../docs/reviews/coding-constraints.md)。

## 接口文档

HTTP 接口文档由 Springdoc 根据 Controller、DTO、校验约束及必要的 OpenAPI 注解生成，不另行维护 Markdown 接口清单。后端启动后访问：

- Swagger UI：`/swagger-ui/index.html`。
- OpenAPI JSON：`/v3/api-docs`。

接口变更随代码更新；对框架不能推断的字段格式、权限或错误响应，补充必要注解并核对生成结果。

## 包与配置

根包为 `com.joylink`，保留 `account`、`catalog`、`order`、`notification`、`operations` 五个业务包和 `shared` 共用包。模块内按实际存在的同类文件归组，子包内部保持扁平：

- `account`、`catalog`、`order` 的 HTTP 入口集中在各自的 `controller` 包；业务接口放在 `service`，实现类放在 `service.impl`。
- 多个请求与响应放在 `dto`，实体和持久化 JSON 值对象放在 `entity`，持久化接口放在 `mapper`。
- 多个枚举按归属放入 `order.enums`、`notification.enums`、`shared.audit.enums`；单独的 `AccountRole` 留在账户模块根包。
- `AdminInitializer`、`CategoryChangedException`、`OrderDeadlineTask`、`MailProperties` 等单独类型留在所属模块根包。共用配置集中在 `shared.config`，操作记录能力集中在 `shared.audit`。

测试按业务模块或共用能力组织。空模块保留 `.gitkeep`，自定义 SQL 在确有需要时放入 `src/main/resources/mapper/`。

| 位置 | 已提供的配置 / Bean |
| --- | --- |
| `JoyLinkBackendApplication` | Spring Boot 入口、组件扫描和类型化配置属性扫描。 |
| `shared.config.MybatisPlusConfiguration` | MySQL 分页拦截器；普通自增主键与下划线映射在 YAML 中配置。 |
| `shared.config.JsonConfiguration` | 定制 Boot 的 ObjectMapper：UTC、拒绝数字枚举及小数转整数时静默截断；保留 Boot 的 Java Time 支持。 |
| `shared.config.SecurityConfiguration` | BCrypt、认证管理器、安全链、Session 安全上下文仓库、认证成功时的会话策略，以及适配 SPA 的 CSRF Cookie/Header 处理。 |
| `shared.config.WebConfiguration` | 在安全链之前为普通请求注册请求关联过滤器。 |
| `shared.config.SchedulingConfiguration` | UTC Clock、订单调度线程池、独立的单线程邮件调度通道。 |
| `shared.config.OpenApiConfiguration` | Springdoc 的 JoyLink 文档元信息。 |
| `notification.MailProperties` | 绑定并校验 `joylink.mail.from`；开发环境允许空值。 |

DataSource、事务管理器、JavaMailSender、ObjectMapper、Bean Validation 等基础组件由 Spring Boot 按依赖和配置自动装配，不重复手工创建。持久化接口使用 `@Mapper`，由 MyBatis-Plus 在应用根包下扫描，避免把扁平包中的业务接口也注册成 Mapper。

## 配置来源与数据边界

- `src/main/resources/application.yml`：数据库、SMTP、Cookie、代理、健康检查和 MyBatis-Plus 配置。
- `application-local.example.yml`：复制为同目录 `application-local.yml` 填写本机私有值；通过 classpath 导入。真实文件不提交，私有文件及模板均排除在 JAR 和 Docker 构建上下文之外。
- `src/test/resources/application-test.yml`：仅供隔离持久化的 Mock 测试，排除 DataSource/MyBatis-Plus 自动配置，保留完整安全过滤链。真实 MySQL 配置测试不使用此 Profile。
- [Compose 配置](../deploy/README.md)：开发 MySQL 对外 `3306`；完整环境内部连接 `mysql:3306`，宿主机测试数据库端口为 `3307`。环境配置不另建 Spring Profile。

Hikari 默认隔离级别为 `READ COMMITTED`；统计用例须显式开启 `REPEATABLE READ` 只读事务。JDBC 保留 UTC 会话和 `useAffectedRows=false` 的匹配行语义。应用不执行初始化 SQL；`deploy/mysql/schema.sql` 已按目标 12 表编写，仅供新空库初始化，不迁移已有旧模型。初始化边界见[数据库说明](../deploy/mysql/README.md)。

数据库使用 `JOYLINK_DB_URL/USERNAME/PASSWORD`；SMTP 使用 `JOYLINK_SMTP_HOST/PORT/USERNAME/PASSWORD/FROM`。也可通过标准 `SPRING_DATASOURCE_*` / Spring Mail 外部属性覆盖。SMTP 保留 STARTTLS/587 和有限的连接、读取、写入超时，不在启动或健康检查中连接邮件服务器。

## 基本持久层

| 模块 | Entity / 对应 Mapper |
| --- | --- |
| `account.entity` / `account.mapper` | `Account`、`Address` |
| `catalog.entity` / `catalog.mapper` | `Category`、`Game` |
| `order.entity` / `order.mapper` | `RentalCart`、`CartItem`、`CheckoutConfirmation`、`RentalOrder`、`OrderItem` |
| `notification.entity` / `notification.mapper` | `ShipmentNotice`、`MailAttempt` |
| `shared.audit` | `OperationLog`、`OperationLogMapper`；配套枚举在 `shared.audit.enums` |
| `operations` | 无自有表，待业务查询接口确定后实现 |

实体与 Mapper 按上表在各模块内归组。普通单表读写、条件查询和分页使用 `BaseMapper`；`RentalCart.customerId`、`ShipmentNotice.orderId` 明确为输入主键。`cart_item`、`order_item` 使用联合主键，超出 MyBatis-Plus 的单主键映射能力，因此两个 Mapper 使用普通 MyBatis 参数化 SQL；单条查询或删除同时限定联合主键的两列。订单明细只提供插入和查询，不提供修改或删除。

简短且仅单处使用的 Wrapper 直接由所属 Service 构造，例如库存释放和总量调整。游戏列表的分类联表、JSON 成员筛选和库存列间比较集中在 `GameMapper.xml`，直接取得分类名称，分页计数和 LIMIT 由 MyBatis-Plus 插件处理。库存预扣由 `GameMapper.reserve` 以一条条件 UPDATE 校验资格并增加占用；重复使用的分类共享锁和排他锁查询集中在 `CategoryMapper`。所有外部值通过参数绑定传入，Service 负责锁定顺序、事务及失败原因判断。

- 金额使用 `BigDecimal`，时间用 `LocalDateTime` 对应 UTC `DATETIME(6)`；不增加可租量、应付总额、逾期天数等派生列。
- 状态、角色和结果采用普通枚举，MyBatis 默认 `EnumTypeHandler` 和 Jackson 按枚举名称映射字符串，不保存 ordinal，也不重复声明同名 `code` 属性。枚举名称是数据库和 JSON 契约，重命名须同步处理已有数据与调用方。日志操作及对象类型随实际业务用例补充，当前包含订单状态事件与地址、分类、游戏管理操作。
- `Game.languages/playerCounts` 使用类型化 List，确认内容使用 `CheckoutRequestContent`，日志详情使用 `JsonNode`；JSON 字段启用 `JacksonTypeHandler` 和 `autoResultMap`。
- 确认 UUID 通过 `UuidBinaryTypeHandler` 映射 `BINARY(16)`，字节顺序与 `UUID_TO_BIN(uuid, 0)` 一致；全局注册保证 Wrapper 查询参数也能正确绑定。
- 保留 MyBatis-Plus 默认非空更新策略。清空可选租期、通知下次时间等字段时，使用明确的 `LambdaUpdateWrapper.set(..., null)`，避免部分实体更新意外清空其他字段。

Mapper 是模块内部的数据访问能力，不能替代业务 Service。地址、目录和库存写入通过所属 Service 执行权限、锁定与条件更新，日志通过公开追加接口加入业务事务；订单状态迁移、确认及快照规则仍由后续订单模块实施，不直接向 HTTP 暴露实体。

## 统一响应与异常

对外格式见[公共响应与异常规范](../docs/design/response-and-error-contract.md)。`shared.error` 保存业务异常和错误码枚举；`shared.web` 负责协议适配，多个响应类型归入 `response`，金额与 UTC 时间序列化器归入 `json`。

- Controller 使用 `ApiResponse.ok(data, requestId)`；请求编号通过 `RequestIdFilter.requestId(request)` 取得。无结果调用 `ApiResponse.ok(requestId)`，仍返回 `data: null` 的成功 JSON，不使用 204。分页通过 `PageResult.from(page, toDto)` 转成 `list/total/page/pageSize`。没有自动包装所有返回值的 Advice，健康检查、OpenAPI、原始文本和二进制内容保持原格式。
- Service 使用 `BusinessException(ErrorCode)`，或传入经过控制的公开提示；不传入 SQL/第三方异常消息，也不在业务层选择 HTTP 状态。`ErrorCode` 声明 HTTP 状态与默认提示，`ErrorResponse.of(...)` 构造错误响应。MVC 保留 `ResponseEntityExceptionHandler` 的处理流程，只转换已登记的响应；未登记的 HTTP 错误保留 Spring 默认响应。
- 请求体与查询条件使用 DTO 和 `@Valid`，字段名与 JSON 名称一致；校验注解写明公开提示。DTO 校验和字段绑定失败返回 `VALIDATION_FAILED`，详情只有 `field` 和 `message`；绑定失败使用固定提示。JSON 解析和单独的参数、Header 等绑定失败返回 `INVALID_REQUEST` 和空详情。数据库、事务及内部校验异常默认按 500 处理。
- 身份不足和方法权限异常交回 Spring Security 分流，`ApiSecurityHandler` 输出 401、403 和 CSRF 错误 JSON；全局异常处理器只单独映射登录凭证错误。容器错误分派及过滤器意外故障交给 Boot 默认处理；安全链放行内部 ERROR 分派，正常访问 `/error` 仍要求认证。
- `RequestIdFilter` 只负责生成 `X-Request-Id`、设置和清理普通请求的 MDC，使统一 JSON 与请求处理日志可关联；不捕获下游异常，也不额外处理错误/异步分派。MVC 未预期异常在 `GlobalExceptionHandler` 统一处理，诊断只记录异常类型和代码位置。
- 禁止缓存的响应头使用 Spring Security 默认配置，`X-Request-Id` 只由过滤器设置。MVC 使用框架的格式协商与序列化；安全层拒绝输出 JSON。HEAD 不输出响应体，响应已提交后的处理沿用框架和安全处理器的基本检查。
- 程序异常日志在 `GlobalExceptionHandler` 中记录，与数据库 `operation_log` 无关。数据库操作记录由 `OperationLogService` 统一追加并加入相应业务事务，见[操作记录服务](../docs/design/operation-log-service.md)。
- 响应 DTO 的 BIGINT 编号显式使用 Jackson `ToStringSerializer`；金额使用 `MoneySerializer`（不允许静默舍入），数据库 UTC `LocalDateTime` 使用 `UtcDateTimeSerializer`。这些转换不全局修改 ObjectMapper，分页计数、持久化 JSON 和框架元数据保持原类型。后续具体 DTO 的 OpenAPI schema 同步声明实际字符串类型。

所有验证用探针接口和模拟故障过滤器只存在于 `src/test`，不进入应用 JAR。当前业务接口使用上述统一结构，旧前端请求层尚未替换。

## 认证与账户

HTTP 入口放在 `account.controller`，业务接口放在 `account.service`，实现类放在 `account.service.impl`；管理员初始化留在 `account` 根包。多个请求/响应类型归入 `dto`，身份、数据库用户查询与会话版本检查归入 `security`。

- 健康检查 `/actuator/health` 可供容器内部探针访问；入口 Nginx 拒绝代理 Actuator。开发联调允许 GET OpenAPI/Swagger 路径；业务公开路径为获取 CSRF Cookie、注册、登录，以及 GET 分类、游戏列表和游戏详情，其他请求默认要求认证。
- 不启用默认表单登录、HTTP Basic、默认退出接口或请求缓存。认证管理器使用 `DaoAuthenticationProvider`、数据库 `UserDetailsService` 与 BCrypt，不生成默认用户。
- 使用原生 HttpSession 保存 Spring Security 上下文。JSON 登录入口完成认证后调用 `SessionAuthenticationStrategy`（更换 Session ID 并刷新 CSRF），再显式通过 `SecurityContextRepository` 保存身份；注册不自动登录，退出由框架 LogoutHandler 清理当前会话。
- CSRF 始终启用。前端读取 `XSRF-TOKEN` Cookie，发送 `X-XSRF-TOKEN` 请求头；请求属性仍保留 XOR 处理，参考 [Spring Security 6.5 SPA CSRF](https://docs.spring.io/spring-security/reference/6.5/servlet/exploits/csrf.html#csrf-integration-javascript-spa)。CSRF Cookie 可由 JavaScript 读取，登录 Session Cookie 继续使用 HttpOnly，两者用途不同。
- `JOYLINK_SESSION_COOKIE_SECURE` 同时约束 Session 与 CSRF Cookie；HTTPS 环境设为 `true`。本机默认不信任代理头，受控 Nginx 后使用 `JOYLINK_FORWARD_HEADERS_STRATEGY=framework`。
- 已启用方法安全，认证/拒绝访问返回统一 JSON 错误及对应的 HTTP 401/403，CSRF 拒绝使用独立错误码。账户接口只操作当前身份对应的账户，注册固定为顾客；角色取自数据库，后续业务接口声明各自所需权限。
- 资料更新和改密先取得账户行锁再检查登录版本；改密在同一事务中保存哈希、递增 `auth_version`，提交后退出当前会话。会话过滤器在后续请求中核对数据库版本并清理旧会话；不维护额外会话索引。
- 首次创建管理员时在受保护的外部配置中填写 `JOYLINK_ADMIN_USERNAME/PASSWORD/EMAIL`。已有管理员不会被重置，普通注册不能取得管理员角色；首次创建后清除初始化配置。没有配置时不创建任何默认账号。

账户接口覆盖 FR-AUTH 的后端基础部分；前端表单尚未替换，当前旧前端不能直接使用新接口完成登录和业务请求。

## 地址、目录与库存

- 地址管理：顾客维护本人多条地址；管理员不能读取顾客完整地址簿。写入先锁账户、核对会话版本，再锁地址，成功操作与日志一起提交。建单经公开接口共享锁定本人地址并取得快照，后续改址或删址不修改原订单。
- 目录与库存：公开列表、详情与筛选；管理员维护分类、游戏和总库存。游戏仅下架、分类仅为空时可删除，可租量由总量减占用量得到。内部库存占用、释放加入调用方事务，使用按编号排序的原子条件更新。
- 订单与租赁车：确认绑定、全单预占、价格与地址快照、模拟支付、主动/到期取消及订单查询。订单服务协调事务和幂等，普通查询使用 Wrapper，期限判断在取得行锁后读取数据库时间。
- [操作记录](../docs/design/operation-log-service.md)：地址、目录和订单已接入。成功日志同业务提交；订单事务回滚后的拒绝或失败记录，由订单服务另开短事务调用共用日志接口。

## 调度与邮件

`taskScheduler` 使用两个线程处理订单侧任务；`mailTaskScheduler` 使用独立单线程。后续邮件的立即触发与 `@Scheduled(scheduler = "mailTaskScheduler")` 都进入同一个邮件通道，不把 SMTP 调用放入订单调度线程。

应用关闭时停止接收新任务、取消尚未执行的延迟任务，并通过 Spring 生命周期等待正在执行的任务结束；期限与待办由数据库恢复。当前停机等待配置为 20 秒，强制终止仍不在邮件恢复承诺内。UTC Clock 用于记录服务端调用时间，不能替代“取得业务锁后读取数据库时间”的订单期限规则。

订单侧已通过 `OrderDeadlineTask` 默认每 10 秒扫描到期待支付订单，每批最多 100 条、每单独立事务；支付入口另在锁内检查期限。邮件领取、SMTP 调用、结果事务与失败重试仍待通知模块实现。

邮件模块正在按[系统架构 §5.2](../docs/design/system-architecture.md#52-邮件-api-接入与人工操作)改为 HTTP API 与管理员手动重试。建表脚本、实体、状态枚举和 Mapper 已同步；上述 SMTP 调度、业务代码、配置及业务测试仍待替换。当前持久层在隔离副本中使用真实 MySQL 8.4 完成 68 项测试，未将半成品业务代码纳入验证，不能视为整项目构建通过。

## 验证与启动

使用 WSL 中的 Java 17，在 `backend` 目录执行：

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 sh ./mvnw -B -ntp clean verify
```

默认执行无数据库的基础配置、安全过滤链、CSRF、Session、BCrypt、JSON、枚举编码、调度隔离及正常停机测试，也验证响应字段、校验与异常映射、MDC 隔离和 Tomcat 中的 Boot 默认错误处理；真实 MySQL 测试在未指定测试数据库时跳过。

执行全部测试（需要 Docker、Maven、OpenSSL 和 Java 17）：

```bash
bash backend/test-mysql.sh
# 本地依赖已缓存时可追加 -o
```

上面的命令从仓库根目录执行。脚本创建随机本机端口、tmpfs 存储的一次性 MySQL 8.4 容器，仅替换正式 SQL 的数据库名后初始化测试库；重复加载目录 fixture 并核对其不重置库存，然后执行 `mvn -B -ntp clean verify`。普通测试关闭到期扫描，专门的调度测试单独启用并在结束后关闭上下文。退出时删除该临时容器，不触碰现有数据卷。

真实连接配置测试使用 `JOYLINK_TEST_DB_URL=jdbc:mysql://127.0.0.1:<端口>/joylink_config_test`；持久层及业务测试使用 `JOYLINK_PERSISTENCE_TEST_DB_URL=jdbc:mysql://127.0.0.1:<端口>/joylink_persistence_test`。两者共享 `JOYLINK_TEST_DB_USERNAME/PASSWORD`，覆盖连接隔离、UTC、12 表映射、联合主键、UUID/JSON/枚举、DECIMAL/微秒时间、分页、外键、唯一键和 CHECK。业务测试还验证认证、地址归属、日志同事务、目录权限、订单快照、幂等、库存并发、支付取消竞争和到期调度；真实提交和回滚仅使用一次性测试库。

打包后，通过外部配置提供目标数据库连接，再启动：

```bash
/usr/lib/jvm/java-17-openjdk-amd64/bin/java -jar target/joylink-backend-0.0.1-SNAPSHOT.jar
```

默认服务端口为 8080，可使用 `SERVER_PORT` 修改。健康检查仅证明基础应用和数据库可用；后续库存、状态机与业务事务仍需各自的集成/并发验收。
