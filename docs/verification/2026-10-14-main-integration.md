# main 代码整合验证

日期：2026-10-14。

## 范围

- 目标基线：rebuild `16b66b67bfe2f1fe9b67ce81707c81b98a571aa7`。
- 来源：main `cdf55620c767845640b7ccc91b64ac03f232bc91`。
- 整合统一会话检查、支付重试修复、订单分页、管理员发货、邮件发送与手动重试、顾客确认收货、前端导航及对应测试。
- 保留 rebuild 的 AGENTS、需求、架构、旧版 SQL、MyBatis-Plus、YAML、OpenAPI 与 Docker 配置。认证相关新增代码归入 `account.auth`，发货归入 `order.shipment`，邮件归入 `notification`，同步迁移测试和 XML。
- SMTP 发件地址通过 `JOYLINK_SMTP_FROM` / `joylink.mail.from` 接入现有配置；不引入第二份 properties 配置或额外 Profile。
- main 的旧接口文档和历史验证记录合入 archive，截图归档至 `docs/archive/records/evidence/`。

## 实际验证

环境：WSL Ubuntu-26.04、OpenJDK 17.0.20.1、Node.js 24.21.0、npm 11.19.0；MySQL 使用已有 `mysql:8.4` 镜像启动独立临时容器，随机绑定本机端口，数据位于临时内存文件系统。

后端在 `backend` 执行以下命令，测试 URL 和账号仅指向临时实例，未提供旧业务库检查所需的 `JOYLINK_DB_PASSWORD`：

```bash
env -u JOYLINK_DB_PASSWORD JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 \
  JAVA_TOOL_OPTIONS=-Duser.timezone=UTC \
  JOYLINK_TEST_DB_URL="jdbc:mysql://127.0.0.1:${integration_port}/joylink_review_test" \
  JOYLINK_TEST_DB_USERNAME=root JOYLINK_TEST_DB_PASSWORD= \
  sh ./mvnw -B -ntp clean verify
```

Maven 输出 `BUILD SUCCESS`，Surefire XML 汇总为 **158 项，0 失败、0 错误、1 跳过**：157 项实际通过，其中 `BusinessDatabaseIntegrationTests` 49 项全部通过。跳过的是 `DatabaseConnectionIntegrationTests` 对原业务库的连接检查。业务测试覆盖旧规则下的支付库存竞争、重复请求、越权及失效账户、发货与收货并发、数据库故障回滚、SMTP 拒收后重试和并发发送。

扩展现有 OpenAPI 和 MyBatis-Plus 测试，验证新增收货、发货、邮件端点及迁移后的发货、邮件 Mapper。构建产物包含相应类，且不含 `application-local.*` 或旧 `application.properties`。

前端在 `frontend` 执行：

```bash
npm ci --no-audit --no-fund
npm test
npm run build
```

15 项测试全部通过，Vite 生产构建成功。前端源码、package.json 和锁文件与来源 main 一致。

其他检查：Compose 使用无真实值的示例配置通过 `config --quiet`；Java 包与目录一致；POM 无重复依赖；文档本地链接、冲突标记及 `git diff --check` 检查通过。逐文件比较确认 main 变更的 Java/XML 在包名归一后完整保留，应用上下文测试额外保留了 rebuild 的健康检查和 OpenAPI 覆盖。

## 边界

- 本轮整合旧实现，不改变其邮箱登录、3/7/14 天租期、支付时扣库存或手动邮件发送行为。新 12 表、Spring Security/CSRF、建单预占、确认幂等和后台任务仍待对应切片实现。
- 测试只使用临时数据库及本机 SMTP 接收器，临时 MySQL 已清理；未操作现有联调数据库或更新正在运行的 Compose 服务。
- 未重新进行浏览器交互/视觉验收，未向外部邮箱发送邮件；历史截图保留原验证日期，不作为本轮证据。
- Git 记录采用 rebuild 分支上的普通提交，保留来源 main 的提交号用于追溯。
