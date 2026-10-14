# 2026-10-14 工程重构与验收

## 范围与基线

以 rebuild 的 efec726 为基线。本轮按用户要求治理枚举、分层与接口依赖，实际采用 MyBatis-Plus 常规持久化能力，并将前端迁至 TypeScript、Axios、Vue Router 与必要的 Pinia 状态。保留现有页面风格、请求路径、JSON 编码与业务流程。

前后端分别在独立 Git worktree 中开发，由主代理审查、验收后合入 rebuild。独立审查覆盖模块数据归属、事务/邮件边界、前端会话及请求竞态。用户授权本轮分支提交与合并。

## 数据库迁移决定：暂缓

现有 16 表不能直接替换为已确认的 12 表设计；这会同时改变下列行为，符合用户“工作量大或需协助则先不做”的条件。

| 范围 | 当前兼容行为 | 已确认的目标 |
| --- | --- | --- |
| 账户与地址 | 邮箱唯一登录，省市区及详细地址 | 用户名登录、auth_version，调整地址字段 |
| 目录与库存 | 独立语言关系/库存表，支付时扣可用库存 | 游戏行 JSON 集合、total_stock/occupied_stock，建单预占 |
| 结算 | 3/7/14 天，地址 ID 与当前租赁车建单 | 3～30 天，checkout_confirmation 绑定请求内容及幂等 |
| 订单与履约 | 独立支付/地址表，现有人工履约 | 合并订单数据、5 分钟支付期限、72 小时自动收货、退款与归还 |
| 邮件与记录 | email_record 累计次数，旧状态历史/操作日志 | shipment_notice/mail_attempt 逐次记录、重试轮次和统一操作记录 |

依据为 [数据库及事务设计](../design/database-transactions.md) 和基线 efec726 的 database/schema.sql、PaymentService、RentalOrderService、ShipmentEmailMapper。旧数据缺少用户选定的用户名、原始结算确认内容、全部邮件尝试历史等；存量待支付订单的库存占用及期限也需要明确迁移政策，不能猜补。

本轮不改表结构或旧数据，不引入取消、退款、自动超时等新业务。Spring Security 正式认证及 CSRF 切片仍未完成；现有 Session 适配已移出业务 Service，但不能将其描述为完整的新安全架构。

## 实现与审查

- 后端固定业务取值使用枚举，JSON/数据库使用稳定显式编码，禁止 ordinal；SQL 参数与 DDL 编码保持兼容。
- 业务 Service 公开接口，Controller 和跨模块调用依赖接口；实现类内部组织事务与 Mapper，业务层不引用 Servlet、Controller 或 HTTP 异常。
- 库存由 catalog 写入、邮件登记由 notification 写入、操作记录由 shared.audit 写入；订单通过接口协调同一本地事务。
- MyBatis-Plus 用于常规 CRUD、条件更新与分页，复杂关联和锁定 SQL 保留。原有路径/分页响应不暴露 MP 内部对象。
- SMTP 放到数据库事务之外；单实例互斥与未持久化结果缓存处理并发和提交异常。独立审查发现的失败结果重复计数、MVC 协议状态被吞问题已修复并添加测试。
- 前端按账户、地址、目录、租赁车、结算、订单、管理端拆分；Router 管理路由，Pinia 仅保存会话与跨页面租赁车。统一 Axios 保留状态码/错误码/requestNo，并取消旧会话请求。
- 原两份 CSS 保持不变，不将原生控件批量替换为 Element Plus。基线依赖只有 Vue，没有现成的 Element Plus 控件；本轮以保持外观为边界。
- 目录取消请求、订单刷新与收货竞争、账号切换/401 迟到响应均纳入审查和回归。

## 验证

主代理在合并后的工作树重新执行了以下验证：

| 验证 | 实际结果 |
| --- | --- |
| Java 17 + Maven clean verify，连接独立 MySQL 8.4 测试库 | 166 项，165 通过、1 跳过，0 失败/错误；51 项真实 MySQL 集成测试全部通过 |
| npm ci、npm test | 30/30 通过 |
| npm run build（含 vue-tsc --noEmit） | 严格类型检查及生产构建通过 |
| 前后端 Docker build | 均成功；前端补齐 TS 配置白名单，独立后端镜像明确跳过缺少仓库级 DDL 的对照检查 |
| 打包检查 | JAR 不含 application-local、application.properties 或 .env 私有文件 |
| 静态边界 | 业务 Service 无 Servlet/HTTP 引用；业务源码无空文件；两份全局 CSS 与 schema.sql 相对基线未改 |
| 浏览器真实流程 | 登录、地址加载、租期与金额切换、后退状态保留、建单、模拟支付、管理员发货、二次确认收货、刷新后保持状态均通过 |
| HTTP 及数据库复核 | 401/403/404/405/415 保留；无效状态枚举 400；重复收货时间不变，重复支付不重复扣库或写成功记录 |

后端最终命令（端口仅用于本次临时环境）：

    cd backend
    env -u JOYLINK_DB_PASSWORD JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 \
      JAVA_TOOL_OPTIONS=-Duser.timezone=UTC MAVEN_OPTS=-Xmx384m \
      JOYLINK_TEST_DB_URL=jdbc:mysql://127.0.0.1:44620/joylink_review_test \
      JOYLINK_TEST_DB_USERNAME=root JOYLINK_TEST_DB_PASSWORD= \
      sh ./mvnw -B -ntp -DargLine=-Xmx384m clean verify

唯一跳过项是需要额外提供原业务数据库凭据的 DatabaseConnectionIntegrationTests。完整仓库中的 DDL/枚举对照检查实际执行通过；Docker 的 backend 独立构建上下文不包含 database 目录，因此只在该上下文中明确跳过此项，没有扩大镜像上下文或复制私有配置。

视觉验收使用同一浏览器视口和合成数据。目录、登录、订单、管理员订单详情四组重构前后 JPEG 文件逐字节一致；账户与租赁车逐图核对，差异来自租赁车徽标和操作提示状态，布局/样式保持一致。未将桌面结果冒称所有设备或全部状态的逐像素证明。

完整流程创建 7 天、164 元模拟订单。最终状态 RENTING，return_due_at 等于 received_at 加 7 天；库存从 2 变为 1。重复支付后 payment_record 仍为一条 SUCCESS、attempt_count=1；四个已发生的订单状态各只有一条历史记录。未配置 SMTP 时邮件保持 PENDING、尝试次数为 0，发货成功；真实 SMTP 成功/失败/重试由集成测试中的本地 SMTP 服务验证。

浏览器还确认普通顾客访问管理路由会回到目录，管理导航不可见；后端仍独立返回 403。验收页没有捕获到前端 console error。

原 localhost 演示环境使用已验收镜像更新 backend/frontend；未重建或清空 MySQL。证据保留在忽略目录 runtime/engineering-refactor/：backend-root-verify.log、frontend-verify.log、两个 Docker 构建日志、http-smoke.log、database-smoke.log、前后截图及运行更新记录。

验收过程发生过一次 WSL 重启；临时 tmpfs 数据库重新初始化，少量未完整落盘的测试文件和截图已恢复。重启前未确认的结果不作为最终测试证据。原演示数据库卷未重建或清空。

## 已知边界

SMTP 已接受邮件与数据库结果提交之间仍存在进程崩溃的不确定窗口，本轮没有新增持久化发送协议或承诺外部邮件恰好一次。邮件重试仍保留原界面提示与现有业务范围。正式的新数据模型、认证切片及后台任务继续按已确认规格逐切片推进。


## 样板代码复核与补齐

用户指出原验收虽然确认了 MP 的实际调用，却遗漏了重复包装方法及 Lombok 可替代的手写代码。以 82215f4 为此次补齐基线：

- 12 个实体/查询模型的 174 个纯 getter/setter 改为 Lombok；16 个纯依赖注入构造器改为 RequiredArgsConstructor；15 个枚举的构造器/getter 同样统一生成。枚举编码、访问器名称、构造器参数顺序和字段持久化策略保持不变。
- 去掉 5 个只转调 BaseMapper.insert/selectById 的旧方法，同步业务调用与现有测试。
- 顾客/管理端订单分页直接传页码，使用 MP 的 Page.total；移除手工 offset 往返换算和重复计数方法。
- 租赁车租期更新改为 LambdaUpdateWrapper，保留 cartId/userId 双重约束；移除对应 SQL 和不再使用的 cartMap。
- 未把业务构造器、record 或异常构造器机械转换为 Lombok；未使用会额外生成 toString/equals/hashCode 的 Data。
- 本次未将所有 XML 改写为 MP：旧模型的订单快照/历史等 SQL 仍存在，锁定、复杂关联、数据库时间计算与状态条件更新仍显式表达。不能将本次精简描述为所有持久化样板已经消除。

在仅绑定 127.0.0.1、tmpfs 存储的独立 MySQL 8.4 容器中，重新执行：

    JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 \
      JOYLINK_TEST_DB_URL=jdbc:mysql://127.0.0.1:<临时端口>/joylink_review_test \
      JOYLINK_TEST_DB_USERNAME=root JOYLINK_TEST_DB_PASSWORD= \
      mvn -f backend/pom.xml clean verify

结果：166 项中 165 通过、1 跳过，0 失败/错误；51 项真实 MySQL 测试全部执行通过。覆盖枚举 JSON/DDL 编码、CRUD 主键回填、地址归属/可空字段、顾客/管理员分页、支付与履约事务及并发。唯一跳过项仍为依赖原业务库凭据的连接测试。git diff --check 通过。

本次仅修改后端及说明文档，未重新部署 localhost 演示环境。日志保存于忽略目录 runtime/boilerplate-cleanup/backend-verify.log。
