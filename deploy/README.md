# Docker 开发与联调

本分支已移除旧后端业务代码并建立基础配置，现有部署配置保留。基础应用可构建和启动，完整业务联调须待各模块实现后验证；历史业务和测试描述不代表当前分支仍提供对应能力。当前配置与验证入口见 [后端说明](../backend/README.md)。

参考 CampusHub 的环境划分：开发时后端与 Vite 在本机调试，数据库可使用本机 MySQL，或使用 `dev` 的数据库容器；`test` 运行 MySQL、后端、前端静态服务、入口 Nginx 四个容器。环境各自有独立的项目网络和数据卷。

Spring Boot 连接 MySQL 的端口统一为 `3306`，由环境决定连接目标。开发容器替代本机 MySQL，两者二选一；测试库可与开发库同时运行。

| 环境 | Spring Boot 连接地址 | IDEA 连接地址 |
| --- | --- | --- |
| 开发：本机 MySQL | `localhost:3306/joylink` | `localhost:3306` |
| 开发：MySQL 容器 | `localhost:3306/joylink` | `localhost:3306`（映射 `3306:3306`） |
| 测试：完整容器环境 | `mysql:3306/joylink` | `localhost:3307`（映射 `3307:3306`） |

开发时 Vite 使用 `5173`，Spring Boot 使用 `8080`。测试时浏览器访问入口 Nginx 的 `80`，页面请求转发到 `frontend:8081`，`/api/` 请求转发到 `backend:8080`；前后端容器不映射宿主机端口。

| 文件 | 职责 |
| --- | --- |
| `frontend/Dockerfile` | 构建前端静态产物及前端服务镜像。 |
| `frontend/dist-nginx.conf` | 前端静态文件与页面路由回退，不包含 API 转发。 |
| `backend/Dockerfile` | 构建、测试并打包后端镜像。 |
| `deploy/test/nginx/default.conf` | 统一入口，管理页面和 API 转发；通过只读挂载提供给独立 Nginx 容器。 |

使用 WSL 中的 Docker Engine 与 Docker Compose v2 或更高版本。完整容器构建无需宿主机安装 Java、Maven、Node 或 MySQL 客户端；首次运行需要联网拉取镜像与依赖。所有配置文件使用 `.yml`。

当前初始化 SQL 已对应新设计的 12 表，后端已提供 Spring Security/CSRF 和认证与账户基础接口；旧前端尚未对接这些接口，订单和邮件等业务仍待实现。本阶段入口仅绑定 `127.0.0.1`，用于本机开发和联调；公网 HTTPS 与真实证书在部署切片中完成。

## 完整联调环境

从仓库根目录执行：

```bash
cd deploy/test
cp .env.example .env
# 编辑 .env，填写 MYSQL_ROOT_PASSWORD 和 MYSQL_PASSWORD，使用不同密码。
# 首次初始化管理员时填写 JOYLINK_ADMIN_USERNAME/PASSWORD/EMAIL。
docker compose config --quiet
docker compose up -d --build --wait
docker compose ps
```

访问 <http://localhost>。MySQL 映射到 `127.0.0.1:3307`；后端的业务 API 和健康检查共用内部 `8080`，不映射到宿主机。密码为空时 Compose 直接拒绝启动；实际 `.env` 已忽略，不进入构建上下文或 Git。

接口文档页面：<http://localhost/swagger-ui/index.html>；OpenAPI JSON：<http://localhost/v3/api-docs>。

构建后端时使用项目 Maven Wrapper / Java 17 执行 `clean verify`；前端使用 Node 24 执行 `npm ci` / `npm run build`。后端运行镜像只有 JRE 和探针所用 curl，并以普通用户运行。入口 Nginx 通过 Docker DNS 解析前后端服务，容器重建后无需手工修改 IP。

数据库认证查询成功后才启动后端，前端静态服务和后端 `/actuator/health`（含数据库）通过后再启动入口 Nginx。服务设置 `restart: unless-stopped`；Docker 健康状态本身不会触发自动重启。正常停止给后端 30 秒退出时间，Spring Boot 最多等待 20 秒处理当前请求。

## 查看日志与检查服务

以下命令均在 `deploy/test` 目录执行：

```bash
docker compose logs --tail=100 frontend backend mysql nginx
docker compose exec backend curl --fail --silent http://127.0.0.1:8080/actuator/health
```

日常数据库查询和联调数据导入使用 IDEA 的 Database 工具：开发库连接 `localhost:3306`，测试库连接 `localhost:3307`。数据库均为 `joylink`；容器应用账号为 `joylink_app`，密码使用对应环境 `.env` 的 `MYSQL_PASSWORD`。目录 fixture 由用户显式加载，重复加载不会重置已经变化的库存。详见 [fixture 说明](../database/fixtures/README.md)。管理员只在填写初始化配置时创建，首次成功后清除三项配置并重建后端容器；已有管理员不会被重置，详见[账户初始化](../docs/design/auth-and-account-api.md#管理员初始化)。

## 本机调试环境

本机已有 MySQL 时直接使用 `localhost:3306`，无需启动开发容器。首次使用需准备 `joylink` 数据库及应用账号，并执行 `database/schema.sql`；账号默认为 `joylink_app`，可在本机私有配置中覆盖。

本机没有 MySQL 时，从仓库根目录启动开发数据库容器：

```bash
cd deploy/dev
cp .env.example .env
# 填写 MYSQL_ROOT_PASSWORD 和 MYSQL_PASSWORD
docker compose up -d --wait
```

无论使用哪种数据库，从仓库根目录进入后端，填写对应的账号密码后启动；数据库连接 URL 保持默认值即可：

```bash
cd backend
cp src/main/resources/application-local.example.yml src/main/resources/application-local.yml
# 编辑 src/main/resources/application-local.yml，填入应用账号密码。
# 使用开发容器时，密码与 deploy/dev/.env 的 MYSQL_PASSWORD 一致。
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 \
  JAVA_TOOL_OPTIONS=-Duser.timezone=UTC sh ./mvnw spring-boot:run
```

开发容器只映射 `127.0.0.1:3306`，不会要求 Spring Boot 改用其他端口。后端默认 `8080`，Vite 的默认代理已经对应该端口；在另一个终端进入 `frontend` 执行 `npm ci && npm run dev`。

标准 Spring Boot 配置优先级适用：直接设置 `SPRING_DATASOURCE_*` 可覆盖配置文件；本地文件也可使用 `JOYLINK_DB_PASSWORD` 等占位符。`application-local.yml` 通过 classpath 导入，不依赖启动工作目录。本机配置及模板在编译时会进入 `target/classes`，供 IDE 和 `spring-boot:run` 使用，但由 Maven JAR 插件排除，不进入普通 JAR 或 Spring Boot 可执行 JAR；Docker 构建上下文同样排除这些文件。本机 Maven 普通测试仍使用 `env -u JOYLINK_DB_PASSWORD ... clean verify`，不连接数据库。

## Spring Boot 配置

| 文件 | 用途 |
| --- | --- |
| `application.yml` | 统一声明数据库、SMTP、Session、代理、健康检查和 MyBatis-Plus 配置，以及环境变量占位符和默认值。 |
| `application-local.example.yml` | 位于 `src/main/resources` 的本机配置模板；复制后的 `application-local.yml` 自动加载且不提交，两者均不打包。 |
| `application-test.yml` | 隔离持久化的 Mock 测试仅排除数据源与 MyBatis-Plus 自动配置，保留安全自动配置；真实 MySQL 集成测试不启用此 Profile。 |

本机私有文件只填写密码等私有值或需要覆盖的值；容器环境由 `deploy/test/docker-compose.yml` 向主配置的占位符注入具体值：数据库连接 `mysql:3306`，启用代理转发头处理。各运行环境统一使用 `/actuator/health` 检查应用及数据库，健康检查共用后端 `8080`，入口 Nginx 不转发管理端点。不需要额外的 Spring Profile。

SMTP 就绪后，在 `deploy/test/.env` 中填写 `JOYLINK_SMTP_HOST/PORT/USERNAME/PASSWORD/FROM`，再执行 `docker compose up -d` 重建后端，无需切换 Profile。本机也可在私有配置中填写 `spring.mail` 的相应值和 `joylink.mail.from`。默认 STARTTLS/587，连接、读、写超时均为 5 秒；不在启动时测试连接，健康检查不包含 SMTP，因此未填写 SMTP 时也能启动。当前已整合 main 的发货邮件发送及手动重试，未填写有效发件地址时不发送；自动重试和恢复任务尚未实现。配置可加载不代表已完成外部邮箱收件验证。若服务商要求 465/隐式 TLS，需要按服务商参数覆盖主配置中的 Spring Mail SSL/STARTTLS 设置。

MySQL 和容器 JVM 使用 UTC，JDBC 明确使用 UTC 会话及 `useAffectedRows=false`。私有 Docker 网络和本机开发的 JDBC 默认不使用数据库 TLS；连接远程数据库时通过完整 JDBC URL 配置其 TLS 要求。页面时间规则仍以 SRS 和后续业务迁移为准。

主配置与测试配置不再排除 Spring Security 或 Actuator 的安全自动配置。基础安全链已提供 Session/CSRF、未登录拦截和内部 `/actuator/health` 探针访问；账户认证器、业务权限与登录/退出接口仍待实现。测试环境的 Cookie Secure 为 false，Swagger 和 OpenAPI 的代理路径保留，Actuator 保持内部访问。HTTPS 环境须启用 Secure Cookie。

## 停止、重建与数据

```bash
docker compose stop
docker compose up -d --wait
# 源码或 Dockerfile 修改后：
docker compose up -d --build --wait
# 移除本环境容器和网络，保留数据卷：
docker compose down
```

只修改入口转发配置时，在 `deploy/test` 执行 `docker compose exec nginx nginx -t && docker compose exec nginx nginx -s reload`；无需重建前后端镜像。

MySQL 官方入口仅在全新数据卷执行 `database/schema.sql`；该脚本现为目标 12 表模型，仅支持空库初始化，不迁移旧 16 表数据。已有卷不会自动更新 schema 或重设密码。修改 `.env` 不会修改已有数据库账号密码，应保持与已有数据卷一致。需要新模型时使用另一个 Compose 项目名创建独立空卷。日常操作不要添加 `down -v`，也不要对旧数据目录执行初始化或清空。

参考：[Compose 启动顺序](https://docs.docker.com/compose/how-tos/startup-order/)、[MySQL 镜像初始化](https://hub.docker.com/_/mysql)、[Spring Boot 外部配置](https://docs.spring.io/spring-boot/3.5/reference/features/external-config.html)、[Actuator health](https://docs.spring.io/spring-boot/3.5/reference/actuator/endpoints.html)。
