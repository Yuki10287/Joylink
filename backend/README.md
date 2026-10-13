# JoyLink 后端

这是 JoyLink 的 Spring Boot 后端。目前已经加入 MyBatis、MySQL 驱动和 BCrypt 加密，并通过环境变量读取本地数据库连接；已实现游戏目录查询、顾客账户认证、收货地址、租赁车、待支付订单和本地模拟支付后端切片，发货、归还、邮件和管理员接口仍在后续提交中。

## 环境

- JDK 17
- 项目自带 Maven Wrapper，无需全局安装 Maven
- Spring Boot 3.5.16
- MyBatis Spring Boot Starter 3.0.5
- Spring Security Crypto（仅用于 BCrypt 密码哈希，不启用默认安全链）
- MySQL 8；后端使用权限受限的 `joylink_app@localhost`，不使用 `root`

在本机 PowerShell 中可临时指定 JDK 17 后运行测试：

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-17'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\mvnw.cmd test
```

普通测试不读取真实数据库密码。数据库连接测试在没有 `JOYLINK_DB_PASSWORD` 时会明确跳过，不会把“跳过”记作连接成功。

## 数据库连接

默认连接参数如下：

- 地址：`jdbc:mysql://localhost:3306/joylink`
- 用户名：`joylink_app`
- 密码：项目默认配置仅引用当前进程的 `JOYLINK_DB_PASSWORD` 环境变量，不设置默认值

在 PowerShell 中运行真实连接测试：

```powershell
.\scripts\test-database-connection.ps1
```

脚本固定连接本机 `joylink` 和 `joylink_app`，避免继承意外的远程连接地址。它会在本地提示输入应用密码，在测试期间临时放入当前 PowerShell 进程环境供 Maven 子进程继承，结束后恢复或移除相关环境变量；密码不会写入项目文件或命令行参数。测试核对实际数据库名、匹配到的 MySQL 账户、16 张表以及 MyBatis 自动配置，不写入业务数据。

业务行为与验收以 [SRS 1.0](../docs/requirements/srs.md) 为准；旧接口和数据库设计已收入[历史归档](../docs/archive/README.md)，仅供讨论追溯。MyBatis XML 位于 `src/main/resources/mapper/`，后续新增查询应继续使用参数绑定，不把用户输入拼接进 SQL。认证使用服务端内存 Session；密码不写入日志或响应。

目录联调数据位于 `database/fixtures/catalog-demo.sql`，不会随应用启动自动执行。需要验证筛选和详情时，在 `backend` 目录运行 `.\scripts\load-catalog-fixture.ps1`；脚本只加载固定的本地演示数据，不重置已有 fixture 库存。

启动开发服务器前，不要把密码写进 `application.properties`、脚本或 Git。推荐使用下面的本地启动脚本：它会在当前进程中提示输入 `joylink_app` 密码，启动已打包的 JAR，并在进程结束后恢复环境变量：

```powershell
.\scripts\start-backend.ps1
```

如果提示找不到 JAR，先在 `backend` 目录执行一次打包：

```powershell
.\mvnw.cmd -DskipTests package
```

在 Windows 中文项目路径下，`spring-boot:run` 的派生进程有时会把 classpath 中的中文目录转换成问号，进而报 `ClassNotFoundException`。使用可执行 JAR 可以绕过这个路径兼容性问题；这不是数据库密码错误。

默认端口为 `8080`。如需覆盖地址或用户名，可分别设置 `JOYLINK_DB_URL`、`JOYLINK_DB_USERNAME`；生产环境可将 `JOYLINK_SESSION_COOKIE_SECURE` 设为 `true`。当前尚未实现健康检查、邮件和管理员 API；这些将在后续独立提交中实现。
