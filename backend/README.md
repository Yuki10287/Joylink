# JoyLink 后端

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

现有 Mapper 接口与自定义 XML 继续使用，不为本次整合批量改写成 BaseMapper。Spring 原生调度无需额外依赖；目前没有自动任务实现，也未引入 Redis、JWT 或迁移框架。

共用配置 `shared.config.MybatisPlusConfiguration` 已注册 MySQL 分页拦截器，配套依赖见[分页插件说明](https://baomidou.com/plugins/pagination/)。查询传入 `IPage`/`Page` 时由插件生成分页 SQL；当前旧目录查询仍使用原有 `LIMIT` 和计数 SQL，不携带 `IPage`，行为保持不变。后续迁入插件分页时，同步移除对应 SQL 的手工分页，保留接口参数和响应契约。

Lombok 按[官方 Maven 配置](https://projectlombok.org/setup/maven)启用注解处理器，运行 JAR 排除 Lombok。目录行模型和查询参数使用 `@Getter`/`@Setter`，目录 Controller/Service 使用 `@RequiredArgsConstructor`；已有简单 DTO 继续使用 record。仅移除等价样板代码，不批量改动业务方法，也不默认使用会生成 `toString()` 的 `@Data`。本轮不添加 DevTools 或覆盖率门槛，测试沿用 JUnit、Mockito 和 MockMvc。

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
├── catalog                 目录与库存，目前保留目录查询
├── order                   租赁订单及事务协调
│   ├── cart                现有租赁车实现
│   ├── payment             现有模拟支付实现
│   └── shipment            现有管理员订单查询及发货
├── notification            现有发货邮件查询、发送及手动重试
├── operations              运营查询，待实现
└── shared                  共用能力
    ├── config              持久化等基础设施配置
    └── audit               共用操作记录，待实现
```

每个已有功能保留 Controller / Service / Mapper / DTO 等内部结构。空模块以 `package-info.java` 说明责任，不预生成接口、实体或空 Service。它们是同一个应用内的业务模块，不拆分 Maven 子工程。

**迁移边界：** 当前完成包归属对齐和 main 代码整合。旧 SQL 仍存在跨模块读取/库存写入，发货直接登记旧邮件表，旧订单状态历史和支付记录仍保留；数据写入责任、正式模块协作接口及新事务规则随对应业务切片实现。

## YAML 配置与认证过渡

- 主配置：`src/main/resources/application.yml` 统一声明数据库、SMTP、Session、代理、健康检查和 MyBatis-Plus 配置，以及环境变量占位符和默认值。
- 容器环境值：由 `deploy/test/docker-compose.yml` 注入主配置的占位符，不需要额外的 Spring Profile；`/actuator/health` 检查应用及数据库连接，与业务 API 共用 `8080`，不映射到宿主机。
- 本机私有配置：将 `src/main/resources/application-local.example.yml` 复制为同目录 `application-local.yml`，本机启动通过 classpath 自动加载且不提交；Maven JAR 插件和 Docker 构建上下文均排除本机配置及模板。
- 测试配置：`src/test/resources/application-test.yml`，排除数据源和 MyBatis-Plus 自动配置，供 Mock 应用上下文测试使用。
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

**Security 仅完成依赖接入，正式认证尚未迁移。** 主配置暂时排除 `SecurityAutoConfiguration`、`UserDetailsServiceAutoConfiguration` 和 `ManagementWebSecurityAutoConfiguration`，保持旧接口的 Session 处理，避免依赖变更意外引入默认登录页及默认账号。未新增放行全部请求的安全链，也未实现新 CSRF 交互。本阶段仅本机联调；后续认证切片实现统一身份、权限和 CSRF 时，应一起移除主配置和测试配置中的这些排除。

Mail 配置统一放在主配置中，保留 SMTP/STARTTLS 和有限超时；启动不测试 SMTP 连接，健康检查不包含邮件服务，因此未填写 SMTP 时也能启动。邮件行为与配置见下节。Springdoc 使用默认配置，文档地址为 `/v3/api-docs`，交互页面为 `/swagger-ui/index.html`；本机开发通过 `http://localhost:8080` 访问，容器联调通过入口 `http://localhost` 访问。生成内容反映当前实现，不替代正式行为规格。

## 当前发货邮件行为

在忽略的 `src/main/resources/application-local.yml` 中填写 `spring.mail.host/port/username/password` 和 `joylink.mail.from`，或通过上表环境变量注入。Compose 使用 `deploy/test/.env` 中的 `JOYLINK_SMTP_*`。无需启用额外 Profile；不要提交实际授权码。未配置发送器或有效发件地址时不尝试发送，状态和次数保持原值；配置存在不等于认证或网络可用。

当前发货 API 只登记邮件待办，管理页面在发货成功后另行请求发送，也支持手动发送/重试。发送失败不回滚发货；成功记录不重发。SMTP 的连接、读、写超时分别为 5 秒，`SENT` 仅表示 SMTP 接受发送。本轮保留 main 的发送事务及单条邮件结果记录，没有自动扫描、四次重试轮次、逐次发送历史或正常重启续发；这些按正式通知设计后续迁移。测试使用本机 SMTP 接收器，不向外部邮箱发送。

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

`BusinessDatabaseIntegrationTests` 使用真实 Spring 事务、独立 MySQL 和本机 SMTP 接收器，覆盖支付竞争、重复请求、越权/失效会话、分页、发货与收货事务、故障回滚及邮件发送。必须提供专用测试实例上的空库 `joylink_review_test`；测试会建表、清理测试表并创建故障注入触发器，不能连接业务库。未提供匹配的 URL 时跳过。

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
