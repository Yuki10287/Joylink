# JoyLink 后端

单个 Java 17 / Spring Boot 应用，按[系统架构](../docs/design/system-architecture.md)组织业务包。本阶段仅完成依赖、模块目录和 YAML 配置对齐；已有 API、业务规则、SQL 和数据库结构保持原状，不能据此认为已通过 SRS 1.0 验收。

## 依赖

| 能力 | 依赖 / 版本 |
| --- | --- |
| Web、校验、事务和内嵌 Tomcat | Spring Boot 3.5.16，Java 17 |
| 认证授权基础、BCrypt | Spring Security Starter，版本由 Boot 管理 |
| 持久化、分页 | MyBatis-Plus Spring Boot 3 Starter + JSqlParser 3.5.17 |
| 样板代码生成 | Lombok，版本由 Boot 管理；仅编译期使用 |
| 接口文档 | Springdoc WebMVC UI 2.8.17 |
| 邮件基础 | Spring Mail Starter，版本由 Boot 管理 |
| 数据库驱动 | MySQL Connector/J，版本由 Boot 管理 |
| 测试 | Spring Boot Starter Test |

MyBatis-Plus 使用 [Boot 3 专用 Starter](https://baomidou.com/getting-started/install/)，替换原 MyBatis Starter，不同时引入两套自动配置。Springdoc 按[官方兼容矩阵](https://springdoc.org/v2/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot)选用 Boot 3.5 对应的 2.8.x。

现有 Mapper 接口与自定义 XML 继续使用，不为本次结构调整批量改写成 BaseMapper。Spring 原生调度无需额外依赖；目前不添加任务实现、邮件业务、Redis、JWT 或迁移框架。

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
│   └── payment             现有模拟支付实现
├── notification            发货通知，待实现
├── operations              运营查询，待实现
└── shared                  共用能力
    ├── config              持久化等基础设施配置
    └── audit               共用操作记录，待实现
```

每个已有功能保留 Controller / Service / Mapper / DTO 等内部结构。空模块以 `package-info.java` 说明责任，不预生成接口、实体或空 Service。它们是同一个应用内的业务模块，不拆分 Maven 子工程。

**迁移边界：** 当前是包归属对齐。旧 SQL 仍存在跨模块读取/库存写入，旧订单状态历史和支付记录仍保留；数据写入责任、正式模块协作接口及新事务规则随对应业务切片实现。

## YAML 配置与认证过渡

- 主配置：`src/main/resources/application.yml`。
- 测试配置：`src/test/resources/application-test.yml`，排除数据源和 MyBatis-Plus 自动配置，供 Mock 应用上下文测试使用。
- MyBatis-Plus 配置前缀为 `mybatis-plus`；XML 扫描范围为 `classpath*:mapper/**/*.xml`。
- 数据库初始化保持关闭，不在应用启动时执行 `database/schema.sql` 或 fixture。

数据库配置继续从环境读取：

| 环境变量 | 默认值 / 用途 |
| --- | --- |
| `JOYLINK_DB_URL` | `jdbc:mysql://localhost:3306/joylink` |
| `JOYLINK_DB_USERNAME` | `joylink_app` |
| `JOYLINK_DB_PASSWORD` | 无默认值，仅在真实数据库运行时提供 |
| `JOYLINK_SESSION_COOKIE_SECURE` | `false`；HTTPS 部署使用 `true` |

**Security 仅完成依赖接入，正式认证尚未迁移。** 主配置暂时排除 `SecurityAutoConfiguration` 和 `UserDetailsServiceAutoConfiguration`，保持旧接口的 Session 处理，避免依赖变更意外引入默认登录页及默认账号。未新增放行全部请求的安全链，也未实现新 CSRF 交互。本阶段不能作为正式安全配置交付；后续认证切片实现统一身份、权限和 CSRF 时，应移除主配置和测试配置中的这两项排除。

Mail 仅加入依赖，没有邮件发送和扫描任务，也不需要为普通测试准备 SMTP 凭据。Springdoc 默认文档地址为 `/v3/api-docs`，交互页面为 `/swagger-ui/index.html`；生成内容反映当前实现，不替代正式行为规格。

## WSL 构建与测试

在 `backend` 目录使用 WSL 中的 JDK 17 和项目 Maven Wrapper：

```bash
env -u JOYLINK_DB_PASSWORD JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 \
  sh ./mvnw -B -ntp clean verify
```

普通测试不连接真实数据库。`DatabaseConnectionIntegrationTests` 仅在提供 `JOYLINK_DB_PASSWORD` 时执行，仍检查旧数据库名、账号和 16 张表，不是新模型的事务/并发验收；跳过不代表连接成功。

`MybatisPlusConfigurationTest` 验证 YAML、Mapper XML 与分页插件注册，并通过真实拦截器和 Mock Executor 检查自动计数、MySQL 分页参数及旧手工分页兼容性；不执行真实数据库查询。

如需启动现有应用，先通过外部环境提供数据库凭据，再运行构建出的 JAR：

```bash
/usr/lib/jvm/java-17-openjdk-amd64/bin/java \
  -jar target/joylink-backend-0.0.1-SNAPSHOT.jar
```

默认端口为 8080。配置文件、脚本和 Git 中均不写入真实密码。`scripts/` 中原 Windows 启动、连接检查和 fixture 脚本保留作兼容工具；不会自动运行。

需求依据为 [SRS 1.0](../docs/requirements/srs.md)，数据与事务目标见[数据库设计](../docs/design/database-transactions.md)。旧接口说明见[历史归档](../docs/archive/README.md)。
