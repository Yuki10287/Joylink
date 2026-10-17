# Docker 开发与联调

**版本：** 1.7 · **更新日期：** 2026-10-17

本说明提供本机调试、完整容器联调、配置填写和数据维护步骤。需要 WSL 中的 Docker Engine 与 Docker Compose v2；本机开发另需 Java 17 和 Node.js 24。

## 环境与连接

| 环境 | 后端连接 MySQL | IDEA 连接 MySQL |
| --- | --- | --- |
| 本机 MySQL | `localhost:3306/joylink` | `localhost:3306` |
| 开发数据库容器 | `localhost:3306/joylink` | `localhost:3306` |
| 完整容器环境 | `mysql:3306/joylink` | `localhost:3307` |

本机 MySQL 与开发数据库容器二选一。完整容器环境使用独立数据库卷，可与开发环境同时运行。

完整环境包含入口 Nginx、前端静态服务、后端和 MySQL。浏览器访问 `http://localhost`；页面请求转发到前端，`/api/` 请求转发到后端。前后端容器不映射宿主机端口，入口只绑定 `127.0.0.1`。公网部署需另配 HTTPS 证书并启用 Secure Cookie。

## 完整联调环境

从仓库根目录执行：

```bash
cd deploy/test
cp .env.example .env
# 填写 MYSQL_ROOT_PASSWORD 和 MYSQL_PASSWORD，使用不同密码。
# 首次创建管理员时填写 JOYLINK_ADMIN_USERNAME/PASSWORD/EMAIL。
# JOYLINK_UID/GID 填写封面目录所属用户的 UID/GID，使用 id -u、id -g 查看。
docker compose config --quiet
docker compose up -d --build --wait
docker compose ps
```

`.env` 不提交 Git。管理员创建后清除初始化配置，后续启动保留原管理员。构建使用 Dockerfile 中的 Java、Maven 和 Node 环境，无需宿主机安装这些工具；首次构建需要下载镜像和依赖。

Docker 构建只执行后端打包和前端类型检查、打包，不运行测试。测试按[后端说明](../backend/README.md#验证与启动)和[前端说明](../frontend/README.md#构建检查)单独执行。

- 页面：<http://localhost>。
- Swagger UI：<http://localhost/api/swagger-ui/index.html>。
- OpenAPI JSON：<http://localhost/api/v3/api-docs>。

MySQL 就绪后启动后端，前后端健康检查通过后启动入口 Nginx。健康检查只用于服务就绪判断。

## 本机调试环境

本机已有 MySQL 时使用 `localhost:3306`，按[数据库说明](mysql/README.md)准备数据库及应用账号。没有本机 MySQL 时，从仓库根目录启动开发数据库：

```bash
cd deploy/dev
cp .env.example .env
# 填写 MYSQL_ROOT_PASSWORD 和 MYSQL_PASSWORD。
docker compose up -d --wait
```

全新开发数据卷自动导入建表、目录、账号和地址脚本。演示账号及开发库重建步骤见[数据库说明](mysql/README.md)。

从仓库根目录进入后端，准备本机配置：

```bash
cd backend
cp src/main/resources/application-local.example.yml src/main/resources/application-local.yml
# 填写数据库账号密码、封面目录，以及需要使用的邮件配置。
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 sh ./mvnw spring-boot:run
```

`application-local.yml` 自动加载，不提交或打包。默认数据库地址为 `localhost:3306/joylink`，应用账号为 `joylink_app`；使用开发容器时，密码与 `deploy/dev/.env` 中的 `MYSQL_PASSWORD` 一致。

后端默认端口为 `8080`。前端启动方式见[前端说明](../frontend/README.md#本地运行)。

## 运行配置

本机覆盖值写入 `application-local.yml`，容器配置写入 `deploy/test/.env` 并由 Compose 注入。系统统一使用北京时间。

| 配置 | 用途 |
| --- | --- |
| `spring.datasource.*` / `JOYLINK_DB_URL/USERNAME/PASSWORD` | 数据库连接。容器连接目标为 `mysql:3306`。 |
| `joylink.catalog.cover-directory` | 后端封面目录，具体填写方式见下节。 |
| `JOYLINK_ADMIN_USERNAME/PASSWORD/EMAIL` | 首次创建管理员；已有管理员不会被重置。 |
| `JOYLINK_MAIL_API_BASE/KEY` | 邮件平台地址与密钥，详见[邮件接入指南](../docs/integrations/mail-api.md)。 |
| `JOYLINK_SESSION_COOKIE_SECURE` | HTTPS 部署设为 `true`。 |
| `JOYLINK_FORWARD_HEADERS_STRATEGY` | 本机直连为 `none`，受控 Nginx 后为 `framework`。 |

缺少邮件配置不阻止启动；发货通知会保留待核实状态并提示配置问题。密钥只放在受保护的本机或部署配置中。

## 封面目录

演示图片位于 `deploy/covers/`，管理员上传的图片保存到同一目录。后端通过 `/api/media/covers/` 提供公开读取。

本机在 `application-local.yml` 中设置：

```yaml
joylink:
  catalog:
    cover-directory: ../deploy/covers
```

相对路径以 `backend` 工作目录为基准；IDE 使用其他工作目录时，填写封面目录的绝对路径。

测试 Compose 将 `deploy/covers/` 可写挂载到后端 `/app/runtime/covers`，Nginx 不挂载图片目录。`.env` 中的 `JOYLINK_UID`、`JOYLINK_GID` 应与宿主机目录所属用户一致，确保后端能够上传文件。容器重建保留宿主机文件，备份时同时保存数据库与封面目录。

从使用 `game-covers` 卷的旧部署迁入时，先保留卷中的上传文件到新目录，再切换挂载；确认数据完整后再处理旧卷。旧封面地址的更新语句见[数据库说明](mysql/README.md#旧封面地址更新)。

## 查看日志与停止服务

以下命令在 `deploy/test` 目录执行：

```bash
docker compose logs --tail=100 frontend backend mysql nginx
docker compose exec backend curl --fail --silent http://127.0.0.1:8080/api/actuator/health
docker compose stop
docker compose up -d --wait
# 源码或 Dockerfile 修改后重建：
docker compose up -d --build --wait
# 移除容器和网络，保留数据卷：
docker compose down
```

只修改入口 Nginx 配置时，执行 `docker compose exec nginx nginx -t && docker compose exec nginx nginx -s reload`。

MySQL 初始化脚本只在全新数据卷上执行。已有卷不会因重启、重建容器或修改 `.env` 而更新表结构、演示数据或数据库密码。开发库重建见[数据库说明](mysql/README.md#重新初始化开发库)。
