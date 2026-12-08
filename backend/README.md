# JoyLink 后端

**版本：** 1.14 · **更新日期：** 2026-12-08

Java 17、Spring Boot 3.x、Spring Security、MyBatis-Plus 和 Maven 工程，提供租赁业务 API、订单期限任务及发货邮件接入。

业务行为见 [SRS](../docs/requirements/srs.md)，模块职责见[系统架构](../docs/design/system-architecture.md)，事务与锁见[数据库设计](../docs/design/database-transactions.md)，编码规则见[编码约束](../docs/reviews/coding-constraints.md)。环境准备与本机配置见[部署说明](../deploy/README.md#本机调试环境)。

## 包与配置

根包为 `com.joylink`，业务按模块组织，模块内使用 Controller、Service、Mapper 分层。

| 包 | 代码入口 |
| --- | --- |
| `account` | 认证、资料、地址、会话校验和管理员初始化。 |
| `catalog` | 分类、游戏、库存与封面存储。 |
| `order` | 租赁车、订单、模拟支付退款、履约及期限任务。 |
| `notification` | 发货通知、邮件 API 客户端、查询与手动重试。 |
| `operations` | 管理员统计和操作记录查询。 |
| `shared` | 配置、安全与响应适配、异常处理及共用操作记录。 |

业务模块通过公开 Service 协作；Mapper 和自定义 SQL 属于对应模块。MyBatis 映射文件位于 `src/main/resources/mapper/`，测试按业务模块或共用能力组织。

`application.yml` 使用 `server.servlet.context-path: /api` 设置应用根路径，Controller 声明业务相对路径。统一响应实现位于 `shared.web`，格式与错误约定见[公共响应规范](../docs/design/response-and-error-contract.md)。

## 接口文档

Springdoc 从 Controller、DTO、校验约束及必要注解生成接口文档，API 契约版本为 **1.8**。后端启动后访问：

- Swagger UI：`http://localhost:8080/api/swagger-ui/index.html`。
- OpenAPI JSON：`http://localhost:8080/api/v3/api-docs`。

仓库保存生成的 [OpenAPI YAML](../docs/generated/openapi.yaml)。接口变更时修改代码中的版本和注解，再导出文档；不手改生成文件，也不另行维护 Markdown 接口清单。

从仓库根目录导出，需要 Python 3 和 PyYAML：

```bash
curl --fail --silent --show-error http://localhost:8080/api/v3/api-docs -o /tmp/joylink-openapi.json
python3 - <<'PY'
import json
from pathlib import Path
import yaml
document = json.loads(Path('/tmp/joylink-openapi.json').read_text())
Path('docs/generated/openapi.yaml').write_text(yaml.safe_dump(document, allow_unicode=True, sort_keys=False))
PY
```

导出后检查契约版本、字段约束和服务入口地址。

## 认证与账户

Spring Security 使用原生 Session/Cookie 认证和 CSRF 防护。前端先获取 CSRF Cookie，再通过请求头提交 Token；登录、退出和改密后按接口结果更新会话。服务端执行角色、对象归属和状态校验。

首次创建管理员时，在受保护的外部配置中填写 `JOYLINK_ADMIN_USERNAME`、`JOYLINK_ADMIN_PASSWORD`、`JOYLINK_ADMIN_EMAIL`；创建后清除这三项配置。已有管理员不会被重置，未配置时不创建默认账号。开发环境的固定演示账号见[数据库说明](../deploy/mysql/README.md#开发演示数据)。

HTTPS 部署启用 `JOYLINK_SESSION_COOKIE_SECURE=true`。本机直连不信任代理头，受控 Nginx 后使用 `JOYLINK_FORWARD_HEADERS_STRATEGY=framework`。

## 封面与邮件

`CoverStorage` 校验、重新编码并保存上传图片，`CoverResourceConfiguration` 通过 Spring MVC 映射外部目录，公开地址为 `/api/media/covers/`。目录配置和挂载方式见[封面目录](../deploy/README.md#封面目录)。

发货通知通过邮件 HTTP API 提交和查询，连接配置、平台状态与调用约定见[邮件接入指南](../docs/integrations/mail-api.md)。

## 验证与启动

在 `backend` 目录执行基础测试与构建：

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 sh ./mvnw -B -ntp clean verify
```

未提供专用数据库配置时，真实 MySQL 测试跳过。执行完整测试需 Docker、OpenSSL 和 Java 17；脚本使用仓库的 Maven Wrapper，首次运行需要下载 Maven 和依赖。在仓库根目录运行：

```bash
bash backend/test-mysql.sh
# 依赖已缓存时可追加 -o
```

脚本创建随机本机端口的一次性 MySQL 容器，加载建表与测试数据，结束时删除临时容器。邮件测试使用本地 HTTP 模拟服务，不使用真实平台密钥。测试配置清空本机私有配置导入。[CI](../README.md#持续集成) 使用同一脚本。

需要自行提供独立测试库时，使用以下变量；三者共用 `JOYLINK_TEST_DB_USERNAME`、`JOYLINK_TEST_DB_PASSWORD`：

| 环境变量 | 数据库 |
| --- | --- |
| `JOYLINK_TEST_DB_URL` | `joylink_config_test`：连接与持久化配置。 |
| `JOYLINK_PERSISTENCE_TEST_DB_URL` | `joylink_persistence_test`：数据访问、业务与 HTTP 集成。 |
| `JOYLINK_CONSISTENCY_TEST_DB_URL` | `joylink_inventory_consistency_test`：全量库存一致性。 |

连接地址使用 `jdbc:mysql://127.0.0.1:<端口>/<数据库>`。核心测试位置：

| 范围 | 测试类 |
| --- | --- |
| 认证、改密与旧会话失效 | `AccountIntegrationTests`、`OrderIntegrationTests` |
| 库存竞争、订单事务与幂等 | `CatalogIntegrationTests`、`OrderIntegrationTests`、`InventoryConsistencyIntegrationTests` |
| 期限任务与履约 | `OrderDeadlineSchedulingTests`、`OrderFulfillmentIntegrationTests` |
| 邮件请求核实与手动重试 | `ShipmentNoticeIntegrationTests` |

业务验收按[验收场景](../docs/requirements/acceptance.md)执行。

打包后，通过外部配置提供目标数据库、邮件及封面目录，再启动：

```bash
/usr/lib/jvm/java-17-openjdk-amd64/bin/java -jar target/joylink-backend-0.0.1-SNAPSHOT.jar
```

默认端口为 `8080`，可用 `SERVER_PORT` 覆盖。本机开发启动步骤见[部署说明](../deploy/README.md#本机调试环境)。

客户管理由账户模块按管理员权限提供，管理员订单查询支持客户条件；浏览记录沿用共用日志表并保存服务端游戏快照。已有数据库只需应用 [浏览索引增量脚本](../deploy/mysql/migrations/20261207-customer-visits.sql)，不要重跑建表脚本。
