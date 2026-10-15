# 认证与账户基础接口

本轮实现 FR-AUTH-01～08 中的后端认证、账户字段维护和管理员初始化。地址簿按 FR-ADDR 留待后续实现；前端尚未接入这些接口。统一结构与错误字段沿用[公共响应与异常规范](response-and-error-contract.md)。

## 接口

| 方法与路径 | 身份 | JSON 请求体 | 成功 data |
| --- | --- | --- | --- |
| GET `/api/auth/csrf` | 公开 | 无 | `null`，响应设置 CSRF Cookie |
| POST `/api/auth/register` | 公开 | `username/password/email/nickname?` | 新账户资料，HTTP 201；不自动登录 |
| POST `/api/auth/login` | 公开 | `username/password` | 当前账户资料，HTTP 200；创建或更新登录会话 |
| POST `/api/auth/logout` | 已登录 | 无 | `null`，HTTP 200；仅退出当前会话 |
| GET `/api/account` | 已登录 | 无 | 当前账户资料，HTTP 200 |
| PUT `/api/account/profile` | 已登录 | `nickname/email` | 更新后的账户资料，HTTP 200 |
| PUT `/api/account/password` | 已登录 | `currentPassword/newPassword` | `null`，HTTP 200；全部旧会话失效 |

顾客与管理员均使用同一登录入口，资料接口只操作本人账户。服务端从 Spring Security 身份取得用户编号；请求不接受目标账户编号。额外 JSON 字段沿用 Jackson 默认忽略行为，不能借此修改 `id/username/role/createdAt/authVersion`。普通注册始终创建 `CUSTOMER`。

账户资料字段为 `id/username/nickname/email/role/createdAt`。编号为十进制字符串，时间为 UTC 字符串，角色为 `CUSTOMER` 或 `ADMIN`；不返回密码、哈希或认证版本。

## 输入与错误

- 注册用户名为 3～30 位 ASCII 字母、数字或下划线；查重和登录不区分大小写，保存注册时的写法。注册后不可改名。
- 注册密码和新密码为 8～32 位；接受 ASCII 可见字母、数字和符号（`!` 至 `~`），不接受空白和控制字符。不要求必须混合多种字符。
- 注册昵称可省略，为空或空白时使用完整用户名；填写时最多 30 个字符。修改资料必须同时提交非空昵称和邮箱，昵称最多 30 个字符。
- 邮箱使用 Validation 的基本格式校验，允许不同账户共用邮箱。请求 DTO 使用 `@Valid`，Service 入口也进行方法参数校验，以覆盖初始化等非 HTTP 调用。

| 情况 | HTTP / 错误码 |
| --- | --- |
| DTO 字段不合规则 | 400 / `VALIDATION_FAILED`，附字段与提示 |
| 用户名被占用（含大小写变体） | 409 / `USERNAME_ALREADY_EXISTS` |
| 用户名不存在或密码错误 | 401 / `INVALID_CREDENTIALS` |
| 未登录、会话过期或密码版本已失效 | 401 / `AUTHENTICATION_REQUIRED` |
| 当前密码错误 | 400 / `CURRENT_PASSWORD_INCORRECT` |
| 缺少或无效 CSRF Token | 403 / `CSRF_TOKEN_INVALID` |
| 缺少业务操作所需角色 | 403 / `ACCESS_DENIED` |

## 会话、CSRF 与改密

1. 客户端先请求 `GET /api/auth/csrf`，读取 `XSRF-TOKEN` Cookie。所有 POST/PUT 等写请求，包括注册和登录，均须携带相同值的 `X-XSRF-TOKEN` Header。
2. 登录使用 `DaoAuthenticationProvider` 与 BCrypt 验证数据库账户，随后调用 Spring Security 会话策略：更换已有 Session ID、刷新 CSRF Token，再显式保存安全上下文。认证成功后清除身份对象中的密码哈希。客户端后续请求读取最新 CSRF Cookie。
3. 身份保存在原生内存 HttpSession 中；默认 30 分钟未活动过期，应用重启后须重新登录。Session Cookie 使用 HttpOnly、SameSite=Lax；HTTPS 时开启 `JOYLINK_SESSION_COOKIE_SECURE`。
4. 退出使用框架的 LogoutHandler 清除当前安全上下文、会话和相关 Cookie。退出后再次注册或登录前，重新获取 CSRF Cookie。
5. 改密事务锁定账户行，核对登录版本与当前密码，保存新 BCrypt 哈希，并将 `auth_version` 加一。事务提交后退出当前会话；其他旧会话在下一次通过身份检查时返回 401 并清理。字段校验、当前密码校验或事务失败均保留原密码和版本。

登录身份保存的是**读取密码哈希时的认证版本**，不会在认证后用新版本替换。若登录读取旧哈希后恰逢改密，即使登录请求随后成功，该会话也会在下一次身份检查时失效。已通过检查并开始执行的请求不会被中途取消；本模块的资料和密码写入会在取得账户行锁后再次核对版本，拒绝等待期间已失效的会话。同一版本并发改密只允许一次成功。

用户名冲突由数据库唯一键裁决，避免“先查不存在，再插入”的竞争。资料更新仅修改昵称和邮箱，不覆盖认证字段；账户锁同时与后续订单、发货流程约定的账户共享锁配合。

## 管理员初始化

在受保护的外部配置中提供 `JOYLINK_ADMIN_USERNAME`、`JOYLINK_ADMIN_PASSWORD`、`JOYLINK_ADMIN_EMAIL`（对应 `joylink.admin.*`）。用户名非空时执行初始化，字段规则与注册相同；其余必填值缺失或无效会导致启动失败。

仅当数据库中不存在管理员时创建 `ADMIN`。已有管理员时不创建第二个，也不重置密码；若指定用户名已被顾客占用，初始化失败，不提升其角色。首次创建后清除初始化配置。配置为空时不创建任何默认账户。Compose 对应变量见 `deploy/test/.env.example`；不将真实凭据写入仓库或 SQL。

## 验证范围

`AccountIntegrationTests` 使用正式 schema 和一次性 MySQL，通过 MockMvc、安全过滤链及真实 HTTP Cookie 验证注册、登录、退出、本人资料、角色、改密失效、并发与回滚。账户字段和改密检查对应 AC-76～80、AC-82 的账户部分；地址、订单归属和发货邮箱快照仍由后续模块验证。
