# 开发、联调与服务器部署

**版本：** 1.14 · **更新日期：** 2026-12-08

本说明提供本机调试、容器联调和 Linux 服务器部署步骤。需要 Docker Engine 与 Docker Compose v2；本机使用 WSL 工具链，开发另需 Java 17 和 Node.js 24。

## 环境与连接

| 环境 | 后端连接 MySQL | IDEA 连接 MySQL |
| --- | --- | --- |
| 本机 MySQL | `localhost:3306/joylink` | `localhost:3306` |
| 开发数据库容器 | `localhost:3306/joylink` | `localhost:3306` |
| 完整容器环境 | `mysql:3306/joylink` | `localhost:3307` |

本机 MySQL 与开发数据库容器二选一。完整容器环境使用独立数据库卷，可与开发环境同时运行。

本机完整联调环境包含入口 Nginx、前端静态服务、后端和 MySQL。浏览器访问 `http://localhost`；页面请求转发到前端，`/api/` 请求转发到后端。前后端容器不映射宿主机端口，入口只绑定 `127.0.0.1`。服务器部署使用下节的 `prod` 配置和宿主机已有的 Nginx。

## 服务器部署

[`prod/docker-compose.yml`](prod/docker-compose.yml) 启动前端和后端，使用 CI 发布的 GHCR 镜像。前端映射到 `127.0.0.1:18091`，后端映射到 `127.0.0.1:18090`，通过外部 `shared-mysql` 网络连接已有 MySQL；此 Compose 不创建或初始化生产数据库。已有数据库按[数据库说明](mysql/README.md)执行必要的增量脚本。

服务器部署目录为 SSH 登录用户的 `~/joylink`。首次部署时按下表放置文件，已有部署保留原 `.env`、数据库卷和上传图片：

| 仓库文件 | 服务器位置 |
| --- | --- |
| `deploy/prod/docker-compose.yml` | `~/joylink/docker-compose.yml` |
| `deploy/prod/.env.example` | `~/joylink/.env`，填写实际配置 |
| `deploy/mysql/my.cnf` | `~/joylink/mysql/my.cnf` |
| `deploy/mysql/schema.sql` | `~/joylink/mysql/schema.sql` |
| `deploy/covers/` 中的图片及 `thumbnails/` 子目录 | `~/joylink/covers/` |

文件准备后，在服务器执行：

```bash
cd ~/joylink
chmod 600 .env
# 填写数据库密码、首次管理员信息和邮件配置。
# 私有镜像首次拉取前登录；Password 提示处填写有 read:packages 权限的 classic PAT。
docker login ghcr.io -u Yuki10287
docker compose config --quiet
docker compose pull
docker compose up -d --wait
docker compose ps
```

管理员创建后清空 `.env` 中的三项初始化配置。后续更新镜像执行 `docker compose pull && docker compose up -d --wait`；停止服务执行 `docker compose down`，数据库卷与封面目录保留。首次部署前需有一次成功的 CI 镜像发布。

[`prod/joylink.conf`](prod/joylink.conf) 是完整的宿主机 Nginx 站点配置，域名为 `joylink.trueisdui.online`，包含 HTTP 到 HTTPS 的跳转和 Let's Encrypt 验证目录。确认其中证书路径有效后，将其放入宿主机 Nginx 的站点配置目录（例如主配置在 `http` 块内加载的 `/etc/nginx/conf.d/joylink.conf`），同一站点只保留一份配置。

执行 `sudo nginx -t && sudo systemctl reload nginx` 检查并加载。该配置将页面和 `/api/` 请求分别转发到上述本机端口，并禁止外部访问 `/api/actuator`。生产 Compose 已启用 Secure Cookie，浏览器通过 HTTPS 访问。

### 自动部署（CD）

在 GitHub 仓库的 **Settings → Secrets and variables → Actions → Repository secrets** 中配置：

| Secret | 内容 |
| --- | --- |
| `SERVER_HOST` | 服务器 IP 或域名 |
| `SERVER_USER` | SSH 登录用户名，其家目录下应有 `joylink` 目录 |
| `SERVER_SSH_KEY` | SSH 私钥完整内容，对应公钥需加入该用户的 `~/.ssh/authorized_keys` |

工作流使用 SSH 默认端口 `22`。

服务器需安装 Docker 和 Compose v2，登录用户能直接执行 `docker compose`，并按上节准备好 `~/joylink`。私有 GHCR 镜像需先由同一用户执行 `docker login ghcr.io -u Yuki10287`，使用有镜像读取权限的 `read:packages` classic PAT；后续 CD 使用服务器保存的登录凭据。

推送到 `main` 后，按[变更范围规则](../README.md#持续集成与部署)运行检查；本次触发的检查全部通过后，只构建、发布并更新受影响组件。仅前端变化时，SSH 执行以下命令：

```bash
set -e
cd ~/joylink
docker compose -f docker-compose.yml pull frontend
docker compose -f docker-compose.yml up -d --no-deps --wait frontend
```

仅后端变化时选择 `backend`，两端变化时同时选择 `backend frontend`。纯文档改动跳过测试、镜像发布和部署。

任一步失败都会使部署任务失败，`--wait` 会等待容器健康检查通过。PR 和其他分支只运行检查。CD 只更新容器镜像；Compose、`.env`、MySQL 配置和宿主机 Nginx 配置发生变更时，需同步更新服务器上的对应文件。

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

本机覆盖值写入 `application-local.yml`，容器配置写入 Compose 同目录的 `.env`（本机联调为 `deploy/test/.env`，服务器为 `~/joylink/.env`）并由 Compose 注入。系统统一使用北京时间。

dev、test、prod 共用 [`mysql/my.cnf`](mysql/my.cnf)，统一 MySQL 服务端与命令行客户端的 `utf8mb4` 设置。配置生效方式见[数据库说明](mysql/README.md#数据库初始化)。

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

测试 Compose 将 `deploy/covers/` 可写挂载到后端 `/app/runtime/covers`，其 `.env` 中的 `JOYLINK_UID`、`JOYLINK_GID` 应与宿主机目录所属用户一致。生产 Compose 挂载服务器的 `~/joylink/covers/`，使用镜像默认用户运行。确保后端能够写入挂载目录；Nginx 不挂载图片目录。容器重建保留宿主机文件，备份时同时保存数据库与封面目录。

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

## 本次封面更新的生产准备

合并 main 会自动更新应用镜像，CI 不会复制持久化封面或执行 SQL。先把本分支 `deploy/covers/thumbnails/` 中的 91 张图片上传至服务器临时目录，例如 `~/joylink-cover-update/thumbnails/`，再执行：

```bash
mkdir -p "$HOME/joylink/covers/thumbnails"
cp -n "$HOME/joylink-cover-update/thumbnails/"*.jpg "$HOME/joylink/covers/thumbnails/"
find "$HOME/joylink/covers/thumbnails" -maxdepth 1 -type f -name '*.jpg' | wc -l
```

首次复制应有 91 张图。只新增缩略图，不覆盖现有封面或上传文件；不要将归档的官方原图复制到前端或容器镜像。后端运行用户需能读取缩略图，并能在该目录写入后续上传产生的缩略图，沿用现有 covers 目录的用户和权限。升级应用后验证公开游戏返回 thumbnailUrl，订单详情和列表返回 games 中的缩略图地址，且图片 HTTP 200、Content-Type 为 image/jpeg。旧图片与原地址继续可读。

数据库仅需核对原有浏览索引，具体命令见[生产库操作命令](mysql/README.md#生产库操作命令)。本次重构不新增表、列或数据迁移，不能重复执行已存在的 ADD INDEX。
