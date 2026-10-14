# JoyLink 后端

**本分支状态：**旧 Java 源码、Mapper XML 和测试代码已移除；应用配置、本机私有配置、测试配置、Maven 和 Docker 工程文件保留，其中为旧 Session 兼容而关闭 Spring Security 的配置已清理。新后端尚未编写，当前不能启动；以下配置说明已同步，代码与测试描述仍记录清理前的状态。

单个 Java 17 / Spring Boot 应用，按[系统架构](../docs/design/system-architecture.md)组织业务包。已完成依赖、模块目录、YAML 配置及 [Docker 开发与联调环境](../deploy/README.md)接入；已有 API、业务规则、SQL 和数据库结构仍待逐步迁移，不能据此认为已通过 SRS 1.0 验收。

已整合 main 的统一会话检查、支付重试、订单分页、管理员发货、SMTP 邮件与手动重试、顾客确认收货，以及对应的真实 MySQL/SMTP 测试。整合保留旧版接口与业务规则，正式需求和架构继续以 rebuild 的文档为准。

## 依赖

| 能力 | 依赖 / 版本 |
| --- | --- |
| Web、校验、事务和内嵌 Tomcat | Spring Boot 3.5.16，Java 17 |
| 认证授权基础、BCrypt | Spring Security Starter，版本由 Boot 管理 |
| 持久化、分页 | MyBatis-Plus Spring Boot 3 Starter + JSqlParser 3.5.17 |
| 样板代码生成 | Lombok，版本由 Boot 管理；仅编译期使用 |
| 接口文档 | Springdoc WebMVC UI 2.8.17 |
| 邮件基础 | Spring Mail Starter，版本由 Boot 管理 |
| 容器健康检查 | Actuator Starter，仅开放 health |
| 数据库驱动 | MySQL Connector/J，版本由 Boot 管理 |
| 测试 | Spring Boot Starter Test |

MyBatis-Plus 使用 [Boot 3 专用 Starter](https://baomidou.com/getting-started/install/)，替换原 MyBatis Starter，不同时引入两套自动配置。Springdoc 按[官方兼容矩阵](https://springdoc.org/v2/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot)选用 Boot 3.5 对应的 2.8.x。

账户、地址、购物车主表、订单主表、支付记录和共用操作日志已实际使用 MyBatis-Plus 的 BaseMapper；查询/更新通过 Lambda Wrapper 约束字段和对象归属。不是只引入依赖或空继承。Spring 原生调度无需额外依赖；目前没有自动任务实现，也未引入 Redis、JWT 或迁移框架。

共用配置 `shared.config.MybatisPlusConfiguration` 已注册 MySQL 分页拦截器，配套依赖见[分页插件说明](https://baomidou.com/plugins/pagination/)。顾客订单与管理员订单列表使用 Page/selectPage 自动生成分页 SQL 和总数，直接传页码并读取 Page.total，不再手算 offset 或另写计数方法；公开目录的多表、语言聚合查询保留自定义 SQL 和配套计数。订单快照、历史写入、FOR UPDATE、库存条件扣减和含数据库时间计算的条件状态迁移仍保留 XML；稳定业务编码由枚举绑定，不在 SQL 重复定义状态字符串。

Lombok 按[官方 Maven 配置](https://projectlombok.org/setup/maven)启用注解处理器，运行 JAR 排除 Lombok。实体与可变查询投影使用 `@Getter`/`@Setter`，Controller/Service 的纯注入构造器使用 `@RequiredArgsConstructor`；枚举由 Lombok 生成构造器和 getter，显式编码字段保留 `@EnumValue`/`@JsonValue`。含参数规范化、配置注入和事务模板初始化的构造器保留显式实现；已有简单 DTO 继续使用 record。仅移除等价样板代码，不批量改动业务方法，也不默认使用会生成 `toString()` 的 `@Data`。本轮不添加 DevTools 或覆盖率门槛，测试沿用 JUnit、Mockito 和 MockMvc。

## 输入校验

已有 `spring-boot-starter-validation`。注册、登录、地址、建单和支付等请求使用 `@NotBlank`、`@NotNull`、`@Email`、`@Size`、`@Positive`，Controller 通过 `@Valid @RequestBody` 触发校验，并由异常处理器返回 HTTP 400。后续字段规则优先用 `@Min`/`@Max`、`@Pattern` 等约束表达，不重复手写必填、长度或范围判断。

校验注解必须在受支持的入口触发；直接 `new` DTO 或 Service 不会自动执行方法校验。权限、对象归属、库存、状态和幂等仍需要业务逻辑及事务约束。规范化、默认值和数据库读取结果判断也不能仅用校验注解代替。[Spring MVC 校验说明](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-validation.html)

**旧规则尚未迁移：** 当前邮箱登录、昵称必填且最多 50 字、密码按 UTF-8 8～72 字节、拆分地址和 3/7/14 天租期都仍沿用旧实现。新 SRS 的用户名登录、可选昵称、密码字符规则、完整地址及 3～30 天租期，应在对应业务切片连同 SQL、接口和测试一起迁移；这轮引入工具不改变这些行为，也不将旧规则作为新设计规范。

## 模块组织

主代码根包为 `com.joylink`，测试包和 Mapper XML 目录同步组织：

```text
com.joylink
├── account                 账户与资料
│   ├── auth                现有认证实现
│   └── address             现有地址实现
├── catalog                 目录查询、库存锁定与条件扣减
├── order                   租赁订单及事务协调
│   ├── cart                现有租赁车实现
│   ├── payment             现有模拟支付实现
│   └── shipment            现有管理员订单查询及发货
├── notification            现有发货邮件查询、发送及手动重试
├── operations              运营查询，待实现
└── shared                  共用能力
    ├── config              持久化等基础设施配置
    ├── audit               共用操作记录写入
    ├── security            当前会话的 Web 适配
    └── web / error         统一错误响应与错误码
```

已有业务通过 Service 接口暴露能力，实现放在 service.impl；Controller 和跨模块调用只依赖业务契约。Servlet/Session 适配集中在 shared.security 和 Web 入口，业务 Service 不反向依赖 Controller 或 HTTP 异常。operations 空模块以 package-info.java 说明责任，不预生成空实现。这些模块仍属于同一个应用。

**数据写入归属：** order 协调付款和发货事务；库存写入经 catalog.InventoryService，邮件待办经 notification.ShipmentEmailService，操作记录经 shared.audit.AuditService，三者使用 MANDATORY 参加发起方本地事务。通知不反向读取订单：发送所需物流由订单业务接口传入。保留必要的跨模块只读联查。

**枚举与错误契约：** 角色、账户/货架/订单/支付/邮件状态、记录类型、操作者、日志类型/动作/对象/结果和错误码均为枚举；实体、DTO、Service 与 Mapper 参数使用对应类型。@EnumValue 标记稳定数据库编码，@JsonValue 输出同一编码，JSON 拒绝数字 ordinal。DDL 枚举取值一致性有测试保护。所有业务错误使用 ApiError(code, message, 可选 requestNo)，参数错误和 MVC 404/405/415 保留原 HTTP 状态；内部失败不返回异常原文。

**迁移边界：** 保留旧 16 表、邮箱登录、3/7/14 天租期、支付时扣库存、独立支付记录与订单状态历史；未迁入新 12 表业务模型，也未实现正式 Security/CSRF 切片。

## YAML 配置

- 主配置：`src/main/resources/application.yml` 统一声明数据库、SMTP、Session、代理、健康检查和 MyBatis-Plus 配置，以及环境变量占位符和默认值。
- 容器环境值：由 `deploy/test/docker-compose.yml` 注入主配置的占位符，不需要额外的 Spring Profile；`/actuator/health` 检查应用及数据库连接，与业务 API 共用 `8080`，不映射到宿主机。
- 本机私有配置：将 `src/main/resources/application-local.example.yml` 复制为同目录 `application-local.yml`，本机启动通过 classpath 自动加载且不提交；Maven JAR 插件和 Docker 构建上下文均排除本机配置及模板。
- 测试配置：`src/test/resources/application-test.yml`，仅排除数据源和 MyBatis-Plus 自动配置，供隔离持久化的 Mock 测试使用；保留 Spring Security 自动配置，真实 MySQL 集成测试不启用此 Profile。
- MyBatis-Plus 配置前缀为 `mybatis-plus`；XML 扫描范围为 `classpath*:mapper/**/*.xml`。
- 数据库初始化保持关闭，不在应用启动时执行 `database/schema.sql` 或 fixture。

主要环境变量如下；完整配置项和默认值以 `application.yml` 为准：

| 环境变量 | 默认值 / 用途 |
| --- | --- |
| `JOYLINK_DB_URL` | 本机默认连接 `localhost:3306/joylink`，可使用本机 MySQL 或开发容器；测试 Compose 注入 `mysql:3306/joylink`，端口始终为 `3306`。完整连接串可用 `SPRING_DATASOURCE_URL` 覆盖。 |
| `JOYLINK_DB_USERNAME` | `joylink_app` |
| `JOYLINK_DB_PASSWORD` | 无默认值，仅在真实数据库运行时提供 |
| `JOYLINK_SESSION_COOKIE_SECURE` | `false`；HTTPS 部署使用 `true` |
| `JOYLINK_SMTP_HOST` / `JOYLINK_SMTP_USERNAME` / `JOYLINK_SMTP_PASSWORD` | 默认空，准备好 SMTP 后填写；不在启动时测试连接 |
| `JOYLINK_SMTP_PORT` | `587`，默认使用 STARTTLS |
| `JOYLINK_SMTP_FROM` | 默认空，对应 `joylink.mail.from`；填写 SMTP 服务允许的发件地址后才尝试发送 |
| `JOYLINK_FORWARD_HEADERS_STRATEGY` | 本机 `none`；Compose 注入 `framework` |

主配置与测试配置均已移除旧 Session 兼容用的 `SecurityAutoConfiguration`、`UserDetailsServiceAutoConfiguration` 和 `ManagementWebSecurityAutoConfiguration` 排除项。后续应用启动时不再由 YAML 关闭 Spring Security；正式的账户认证、权限、Session/CSRF 交互和内部健康检查访问规则仍需按架构实现 `SecurityFilterChain`，不能把移除排除项视为安全功能已完成。

Mail 配置统一放在主配置中，保留 SMTP/STARTTLS 和有限超时；启动不测试 SMTP 连接，健康检查不包含邮件服务，因此未填写 SMTP 时也能启动。邮件行为与配置见下节。Springdoc 使用默认配置，文档地址为 `/v3/api-docs`，交互页面为 `/swagger-ui/index.html`；本机开发通过 `http://localhost:8080` 访问，容器联调通过入口 `http://localhost` 访问。生成内容反映当前实现，不替代正式行为规格。

## 当前发货邮件行为

在忽略的 `src/main/resources/application-local.yml` 中填写 `spring.mail.host/port/username/password` 和 `joylink.mail.from`，或通过上表环境变量注入。Compose 使用 `deploy/test/.env` 中的 `JOYLINK_SMTP_*`。无需启用额外 Profile；不要提交实际授权码。未配置发送器或有效发件地址时不尝试发送，状态和次数保持原值；配置存在不等于认证或网络可用。

当前发货 API 只登记邮件待办，管理页面在发货成功后另行请求发送，也支持手动发送/重试。发送失败不回滚发货；成功记录不重发。SMTP 的连接、读、写超时分别为 5 秒，`SENT` 仅表示 SMTP 接受发送。SMTP 调用处于数据库事务外；读取和结果保存使用短事务，不持数据库行锁等待网络。单实例使用固定数量的互斥锁串行化同一邮件发送，不按请求删除锁。SMTP 已结束但结果提交失败时，内存保留本次结果，下一次显式重试先恢复结果；条件更新和预期尝试次数防止提交响应丢失导致重复计数。进程崩溃造成的“SMTP 已接受、结果未落库”仍无法仅靠现有表保证绝对不重发。没有自动扫描、四次重试轮次、逐次发送历史或正常重启续发；这些按正式通知设计后续迁移。测试使用本机 SMTP 接收器，不向外部邮箱发送。

## Docker 启动与数据库检查

按 [部署说明](../deploy/README.md)准备 `deploy/test/.env` 后，在该目录执行：

```bash
docker compose up -d --build --wait
docker compose exec backend curl --fail --silent http://127.0.0.1:8080/actuator/health
```

前端和 API 统一从 `http://localhost` 访问。入口 Nginx 在 `deploy/test/nginx/default.conf` 中将 `/api/` 转发到 `backend:8080`，页面请求转发到独立的前端静态服务 `frontend:8081`。开发时连接本机 MySQL；本机没有 MySQL 时启动 `deploy/dev` 的数据库容器，两者均使用 `localhost:3306`，后端连接配置不变。测试容器内后端使用 `mysql:3306`，IDEA 通过 `localhost:3307` 连接测试库。MySQL 容器初始化由官方镜像对新数据卷执行，应用自身始终不执行初始化 SQL。

## WSL 构建与测试

在 `backend` 目录使用 WSL 中的 JDK 17 和项目 Maven Wrapper：

```bash
env -u JOYLINK_DB_PASSWORD -u JOYLINK_TEST_DB_URL JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 \
  sh ./mvnw -B -ntp clean verify
```

普通测试不连接真实数据库。`DatabaseConnectionIntegrationTests` 仅在提供 `JOYLINK_DB_PASSWORD` 时执行，检查应用配置中的账号和旧数据库的 16 张表，支持 MySQL 容器创建的 `@%` 账号；不是新模型的事务/并发验收，跳过不代表连接成功。

`MybatisPlusConfigurationTest` 验证 YAML、Mapper XML 与分页插件注册，并通过真实拦截器和 Mock Executor 检查自动计数、MySQL 分页参数及旧手工分页兼容性；不执行真实数据库查询。

`BusinessDatabaseIntegrationTests` 使用真实 Spring 事务、独立 MySQL 和本机 SMTP 接收器，覆盖支付竞争、重复请求、越权/失效会话、分页、发货与收货事务、故障回滚及邮件发送，以及 BaseMapper 真实 CRUD、枚举落库往返、地址归属与可空字段清空、模块事务代理。单元测试另覆盖 SMTP 结果提交响应丢失、事务外发信、无效枚举和统一错误响应。必须提供专用测试实例上的空库 `joylink_review_test`；测试会建表、清理测试表并创建故障注入触发器，不能连接业务库。未提供匹配的 URL 时跳过。

在 `backend` 目录，将以下端口换成独立测试实例的端口，并在运行环境提供测试账号及密码：

```bash
env -u JOYLINK_DB_PASSWORD JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 \
  JAVA_TOOL_OPTIONS=-Duser.timezone=UTC \
  JOYLINK_TEST_DB_URL=jdbc:mysql://127.0.0.1:13317/joylink_review_test \
  sh ./mvnw -B -ntp clean verify
```

测试账号使用 `JOYLINK_TEST_DB_USERNAME` 和 `JOYLINK_TEST_DB_PASSWORD`，需具备测试库建表及触发器权限。当前 URL 安全检查要求以 `/joylink_review_test` 结尾。此套测试验证整合后的旧业务，不代表新 SRS 的建单预占、确认幂等及后台任务已完成验收。

如需启动现有应用，先通过外部环境提供数据库凭据，再运行构建出的 JAR：

```bash
/usr/lib/jvm/java-17-openjdk-amd64/bin/java \
  -Duser.timezone=UTC -jar target/joylink-backend-0.0.1-SNAPSHOT.jar
```

默认端口为 8080，可通过 `SERVER_PORT` 调整本机启动端口；Compose 内部保持 8080。原 `scripts/*.ps1` 已删除，启动和连接检查使用 [Docker 命令](../deploy/README.md)，日常数据库查询和 fixture 导入使用 IDEA 的 Database 工具。真实密码只保存在忽略的本机文件或运行环境中。

需求依据为 [SRS 1.0](../docs/requirements/srs.md)，数据与事务目标见[数据库设计](../docs/design/database-transactions.md)。旧接口说明见[历史归档](../docs/archive/README.md)。
