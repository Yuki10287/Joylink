# JoyLink · Switch 卡带租赁平台

[**在线体验**](https://joylink.yuliland.me/#/) · [卡带库](https://joylink.yuliland.me/#/catalog) · [系统架构](#系统架构) · [快速启动](#快速启动) · [项目文档](#项目文档)

JoyLink 是一个 Switch 实体卡带租赁网站。玩家可以一次租多款游戏，租期自选 **3～30 天**，从确认收货时算起。店主在后台管理卡带和库存，处理发货与归还。

[![JoyLink 首页，右侧是一台可以操作的虚拟 Switch](docs/images/readme/home.jpg)](https://joylink.yuliland.me/#/)

**试试首页的手柄。** 拖动左摇杆挑选游戏，按 `A` 查看资料，再按一次进入租赁详情。在资料页按 `B` 可以回到卡带菜单。

## 界面预览

访客可以直接浏览卡带库。登录后，顾客可以管理租赁车、收货地址和历史订单。店主还可以在后台维护游戏分类和客户资料，查询操作日志。

| 顾客端 | 管理端 |
| :---: | :---: |
| [![卡带库，可按语言、同机人数和库存筛选游戏](docs/images/readme/catalog.jpg)](docs/images/readme/catalog.jpg) **卡带库** · 按语言、同机人数和库存挑选游戏 | [![运营统计，展示订单总数、模拟租金收入和各游戏租赁次数](docs/images/readme/statistics.jpg)](docs/images/readme/statistics.jpg) **运营统计** · 查看租金收入和各款游戏的租赁次数 |
| [![路易吉洋馆 3 的游戏简介、日租金、押金和库存](docs/images/readme/detail.jpg)](docs/images/readme/detail.jpg) **卡带详情** · 查看玩法、日租金、押金和余量 | [![订单与发货，按订单状态筛选和处理租赁订单](docs/images/readme/orders.jpg)](docs/images/readme/orders.jpg) **订单与发货** · 按状态筛选订单，处理发货和验收 |

## 租赁流程

待支付 → 待发货 → 已发货 → 租赁中 → 归还中 → 已完成

1. **选卡下单**　将游戏加入租赁车，为整单选择租期和收货地址。同一款游戏每单限租一张，提交订单成功后才占用库存。
2. **付款发货**　顾客在 5 分钟内完成模拟支付。超时未付的订单自动取消并释放库存。店主填入物流单号并确认发货后，系统向顾客发送邮件。
3. **收货起租**　顾客确认收货时开始计算租期。发货满 72 小时仍未手动确认，系统自动确认收货。
4. **寄回验收**　顾客整单寄回卡带并填写归还单号。店主确认收齐后，系统在同一事务中完成订单、释放库存并模拟退还押金。

> **为什么订单 #8 的金额是 229.20 元，店铺只计入 3.60 元租金？**
>
> 上图中《路易吉洋馆 3》的日租金是 1.20 元，租 3 天共 3.60 元。下单时还要支付 225.60 元押金，合计 229.20 元。店主验收后，系统将押金全额退还给顾客。

## 系统架构

![浏览器通过 Nginx 访问 Vue 页面和 Spring Boot 接口，后端连接 MySQL、封面目录及邮件服务](docs/images/readme/architecture.svg)

### 技术栈

- **前端**　Vue 3、TypeScript、Vite、Vue Router、Pinia、Element Plus 和 Axios。顾客端和管理端共用一个工程，各自使用独立的布局和路由。
- **后端**　Java 17、Spring Boot 3、Spring Security 和 MyBatis-Plus。账户、目录、订单、通知和运营五个模块打包为一个应用，服务端通过 Session 识别用户并校验权限。
- **数据与部署**　业务数据存入 MySQL 8.0，游戏封面保存在宿主机。Docker Compose 管理前后端容器，Nginx 将同一域名下的页面请求和 `/api/` 请求分别转发给两端。

### 订单处理

- **库存竞争**　两位顾客同时租最后一张卡带时，只有一人能成功。服务端在[同一条 SQL](backend/src/main/java/com/joylink/catalog/mapper/GameMapper.java) 中检查余量并占用库存。若一单中有任何一款缺货，整单回滚。
- **重复提交**　[结算页](frontend/src/views/cart/CheckoutPanel.vue)为每次确认生成唯一标识，[订单服务](backend/src/main/java/com/joylink/order/service/impl/DefaultOrderService.java)用它识别重复请求。即使连续点击两次下单，同一次结算也只生成一笔订单、占用一次库存。
- **发货邮件**　发货事务提交后，系统调用[邮件服务](backend/src/main/java/com/joylink/notification/service/impl/DefaultShipmentNoticeService.java)发送通知。若发送失败，店主可以单独重发邮件。

## 代码导览

| 目录 | 主要职责 | 源码入口 |
| --- | --- | --- |
| [`frontend/`](frontend/README.md) | 页面交互、路由与接口请求 | [首页手柄](frontend/src/views/home/HomeShowcase.vue) · [卡带筛选](frontend/src/views/catalog/useCatalog.ts) · [请求封装](frontend/src/api/http.ts) |
| [`backend/`](backend/README.md) | 租赁业务、库存控制与发货通知 | [库存服务](backend/src/main/java/com/joylink/catalog/service/impl/DefaultInventoryService.java) · [订单定时任务](backend/src/main/java/com/joylink/order/OrderDeadlineTask.java) · [发货邮件](backend/src/main/java/com/joylink/notification/service/impl/DefaultShipmentNoticeService.java) |
| [`deploy/`](deploy/README.md) | 数据库初始化、本地联调与线上部署 | [建表脚本](deploy/mysql/schema.sql) · [本地 Compose](deploy/test/docker-compose.yml) · [线上 Nginx](deploy/prod/joylink.conf) |
| [`docs/`](docs/README.md) | 需求、设计、验收与接口文档 | [文档导航](docs/README.md) · [OpenAPI 契约](docs/generated/openapi.yaml) |

## 快速启动

在 Linux 或 WSL 中准备好 Git、Docker 和 Docker Compose v2，确认本机端口 `80` 和 `3307` 可用。

### 1. 获取代码

```bash
git clone https://github.com/Yuki10287/Joylink.git
cd Joylink/deploy/test
cp .env.example .env
```

### 2. 配置本地环境

编辑 `deploy/test/.env`，各项配置可对照[示例文件](deploy/test/.env.example)。

- 给 `MYSQL_ROOT_PASSWORD` 和 `MYSQL_PASSWORD` 设置两个不同的密码。
- 将 `JOYLINK_UID` 和 `JOYLINK_GID` 设为 `../covers` 目录所有者的用户 ID 和组 ID。可运行 `stat -c '%u %g' ../covers` 查看。
- 如需体验管理端，首次启动前填写 `JOYLINK_ADMIN_USERNAME`、`JOYLINK_ADMIN_PASSWORD` 和 `JOYLINK_ADMIN_EMAIL`。创建管理员后清空这三项。发货邮件可按[邮件接入说明](docs/integrations/mail-api.md)单独配置。

### 3. 启动并导入游戏

继续在 `deploy/test` 下执行。新数据库首次启动时会自动建表，最后一条命令导入 91 款演示游戏。

```bash
docker compose config --quiet
docker compose up -d --build --wait
docker compose exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" "$MYSQL_DATABASE"' \
  < ../mysql/catalog-demo.sql
```

打开[本地卡带库](http://localhost/#/catalog)即可浏览在架游戏。注册顾客账号并添加收货地址后可以下单。使用管理员账号[登录](http://localhost/#/login)可以处理订单。接口调试入口为 [Swagger UI](http://localhost/api/swagger-ui/index.html)。

使用 `docker compose down` 停止服务并保留数据库卷。需要分别运行前后端时，参阅[本机调试说明](deploy/README.md#本机调试环境)。

<a name="持续集成"></a>

## 持续集成与部署

[GitHub Actions](.github/workflows/CICD.yml) 按变更范围运行检查。前端使用 Node.js 24，后端使用 Java 17、Docker 和 OpenSSL。

| 检查 | 本地执行方式 | 验证内容 |
| --- | --- | --- |
| 前端 | 在 `frontend/` 依次执行 `npm ci`、`npm test`、`npm run build` | Vitest 测试、TypeScript 类型检查和生产构建 |
| 后端 | 在仓库根目录执行 `bash backend/test-mysql.sh` | 在临时 MySQL 8.0 实例上验证建表、业务事务与[库存并发](backend/src/test/java/com/joylink/order/InventoryConsistencyIntegrationTests.java)，并打包应用 |

前后端代码变更各自触发对应检查，数据库脚本变更触发后端检查。修改工作流会检查两端，纯文档改动只检测变更范围。

推送到 `main` 且相关检查通过后，工作流将有变更的组件镜像发布到 GitHub Container Registry，再通过 SSH 在服务器上更新对应容器并等待健康检查通过。拉取请求和其他分支只执行检查。

## 项目文档

- **业务规则**　[需求基线](docs/requirements.md) · [需求规格](docs/requirements/srs.md) · [验收场景](docs/requirements/acceptance.md)
- **系统设计**　[架构设计](docs/design/system-architecture.md) · [数据库与事务](docs/design/database-transactions.md) · [界面设计](DESIGN.md)
- **运行维护**　[数据库初始化](deploy/mysql/README.md) · [服务器部署](deploy/README.md#服务器部署) · [完整文档索引](docs/README.md)

---

**作者**　马嘉欣　·　**学号**　202430451263

README 1.9 · 更新于 2026-12-12
