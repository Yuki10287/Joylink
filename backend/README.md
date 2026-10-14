# JoyLink 后端

当前分支已建立 Spring Boot 启动入口、基础配置与配置测试。旧业务代码已移除，账户、目录、订单、通知及运营查询尚未实现；当前可以启动基础应用，但不能完成租赁业务。

业务依据为 [SRS](../docs/requirements/srs.md)和[验收场景](../docs/requirements/acceptance.md)，技术与事务依据为[系统架构](../docs/design/system-architecture.md)、[数据库设计](../docs/design/database-transactions.md)及[编码约束](../docs/reviews/coding-constraints.md)。

## 包与配置

根包为 `com.joylink`，保留 `account`、`catalog`、`order`、`notification`、`operations` 五个业务包和 `shared` 共用包。模块内部默认扁平；多个同类配置类集中在 `shared.config`，不预建各层子包。测试目录与被测模块对应，空目录保留 `.gitkeep`。自定义 SQL 在确有需要时放入 `src/main/resources/mapper/`。

| 位置 | 已提供的配置 / Bean |
| --- | --- |
| `JoyLinkBackendApplication` | Spring Boot 入口、组件扫描和类型化配置属性扫描。 |
| `shared.config.MybatisPlusConfiguration` | MySQL 分页拦截器；普通自增主键与下划线映射在 YAML 中配置。 |
| `shared.config.JsonConfiguration` | 定制 Boot 的 ObjectMapper：UTC、拒绝把数字 ordinal 解析为枚举；保留 Boot 的 Java Time 支持。 |
| `shared.config.SecurityConfiguration` | BCrypt、认证管理器、安全链、Session 安全上下文仓库、认证成功时的会话策略，以及适配 SPA 的 CSRF Cookie/Header 处理。 |
| `shared.config.SchedulingConfiguration` | UTC Clock、订单调度线程池、独立的单线程邮件调度通道。 |
| `shared.config.OpenApiConfiguration` | Springdoc 的 JoyLink 文档元信息。 |
| `notification.MailProperties` | 绑定并校验 `joylink.mail.from`；开发环境允许空值。 |

DataSource、事务管理器、JavaMailSender、ObjectMapper、Bean Validation 等基础组件由 Spring Boot 按依赖和配置自动装配，不重复手工创建。持久化接口使用 `@Mapper`，由 MyBatis-Plus 在应用根包下扫描，避免把扁平包中的业务接口也注册成 Mapper。

## 配置来源与数据边界

- `src/main/resources/application.yml`：数据库、SMTP、Cookie、代理、健康检查和 MyBatis-Plus 配置。
- `application-local.example.yml`：复制为同目录 `application-local.yml` 填写本机私有值；通过 classpath 导入。真实文件不提交，私有文件及模板均排除在 JAR 和 Docker 构建上下文之外。
- `src/test/resources/application-test.yml`：仅供隔离持久化的 Mock 测试，排除 DataSource/MyBatis-Plus 自动配置，保留完整安全过滤链。真实 MySQL 配置测试不使用此 Profile。
- [Compose 配置](../deploy/README.md)：开发 MySQL 对外 `3306`；完整环境内部连接 `mysql:3306`，宿主机测试数据库端口为 `3307`。环境配置不另建 Spring Profile。

Hikari 默认隔离级别为 `READ COMMITTED`；统计用例须显式开启 `REPEATABLE READ` 只读事务。JDBC 保留 UTC 会话和 `useAffectedRows=false` 的匹配行语义。应用不执行初始化 SQL；现存 `database/schema.sql` 仍是旧 16 表脚本，本次未改动或运行它，不能作为目标 12 表模型的验收依据。

数据库使用 `JOYLINK_DB_URL/USERNAME/PASSWORD`；SMTP 使用 `JOYLINK_SMTP_HOST/PORT/USERNAME/PASSWORD/FROM`。也可通过标准 `SPRING_DATASOURCE_*` / Spring Mail 外部属性覆盖。SMTP 保留 STARTTLS/587 和有限的连接、读取、写入超时，不在启动或健康检查中连接邮件服务器。

## 安全基础与后续接入

- 健康检查 `/actuator/health` 可供容器内部探针访问；入口 Nginx 拒绝代理 Actuator。当前开发联调允许 GET OpenAPI/Swagger 路径，其他请求默认要求登录。
- 不启用默认表单登录、HTTP Basic、默认退出接口或请求缓存。没有账户模块的 `AuthenticationProvider` 时，认证管理器拒绝认证，不创建默认用户；后续账户模块提供 Provider 后由 `ProviderManager` 调用。
- 使用原生 HttpSession 保存 Spring Security 上下文。JSON 登录入口完成认证后，须调用已提供的 `SessionAuthenticationStrategy`（更换 Session ID 并刷新 CSRF），再显式通过 `SecurityContextRepository` 保存身份。
- CSRF 始终启用。前端读取 `XSRF-TOKEN` Cookie，发送 `X-XSRF-TOKEN` 请求头；请求属性仍保留 XOR 处理，参考 [Spring Security 6.5 SPA CSRF](https://docs.spring.io/spring-security/reference/6.5/servlet/exploits/csrf.html#csrf-integration-javascript-spa)。CSRF Cookie 可由 JavaScript 读取，登录 Session Cookie 继续使用 HttpOnly，两者用途不同。
- `JOYLINK_SESSION_COOKIE_SECURE` 同时约束 Session 与 CSRF Cookie；HTTPS 环境设为 `true`。本机默认不信任代理头，受控 Nginx 后使用 `JOYLINK_FORWARD_HEADERS_STRATEGY=framework`。
- 已启用方法安全，认证/拒绝访问目前返回 HTTP 401/403。公开业务路径、角色与对象归属、统一业务错误响应、登录/退出及 `auth_version` 改密失效逻辑随账户和业务模块实现；本轮不新增这些接口。

这些是认证基础配置，不等于 FR-AUTH 或完整安全功能已验收。当前旧前端不能直接完成登录和业务请求。

## 调度与邮件

`taskScheduler` 使用两个线程处理订单侧任务；`mailTaskScheduler` 使用独立单线程。后续邮件的立即触发与 `@Scheduled(scheduler = "mailTaskScheduler")` 都进入同一个邮件通道，不把 SMTP 调用放入订单调度线程。

应用关闭时停止接收新任务、取消尚未执行的延迟任务，并通过 Spring 生命周期等待正在执行的任务结束；期限与待办由数据库恢复。当前停机等待配置为 20 秒，强制终止仍不在邮件恢复承诺内。UTC Clock 用于记录服务端调用时间，不能替代“取得业务锁后读取数据库时间”的订单期限规则。

当前没有定时业务方法、邮件领取逻辑或实际发信；SMTP 调用、结果事务与失败重试仍由通知模块实现。

## 验证与启动

使用 WSL 中的 Java 17，在 `backend` 目录执行：

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 sh ./mvnw -B -ntp clean verify
```

默认执行无数据库的基础配置、安全过滤链、CSRF、Session、BCrypt、JSON、调度隔离及正常停机测试。真实 MySQL 配置测试只有在 `JOYLINK_TEST_DB_URL` 为 `jdbc:mysql://127.0.0.1:<端口>/joylink_config_test` 时执行；账号使用 `JOYLINK_TEST_DB_USERNAME` 和 `JOYLINK_TEST_DB_PASSWORD`。它验证连接隔离级别、UTC、统计事务隔离覆盖与连接归还、真实分页和自动计数，只执行查询，不建表或加载旧 SQL。

打包后，通过外部配置提供目标数据库连接，再启动：

```bash
/usr/lib/jvm/java-17-openjdk-amd64/bin/java -jar target/joylink-backend-0.0.1-SNAPSHOT.jar
```

默认服务端口为 8080，可使用 `SERVER_PORT` 修改。本阶段健康检查仅证明基础应用和数据库可用，不证明任何业务已完成。MySQL 配置测试不替代后续库存、状态机与业务事务的集成/并发验收。
