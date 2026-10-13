# JoyLink 顾客认证接口约定

> 历史资料，仅供讨论与追溯；开发与验收以 [SRS 1.0](../../requirements/srs.md) 为准。原位置：docs/auth-api.md。

版本：v0.1（2026-09-30）

状态：本次认证业务切片的项目约定。注册只创建顾客账户，管理员账户不通过公开接口创建。

## 1. 接口

| 方法 | 路径 | 成功响应 | 说明 |
| --- | --- | --- | --- |
| `POST` | `/api/auth/register` | `201` | 注册顾客；不自动登录 |
| `POST` | `/api/auth/login` | `200` | 校验密码并创建服务端 Session |
| `GET` | `/api/auth/me` | `200` | 获取当前有效账户；无会话为 `401` |
| `POST` | `/api/auth/logout` | `204` | 注销并使当前 Session 失效；无会话时也幂等成功 |

注册请求示例：

```json
{
  "email": "alice@example.com",
  "nickname": "Alice",
  "password": "至少 8 字节的密码"
}
```

成功响应只包含公开字段：

```json
{
  "id": 1,
  "email": "alice@example.com",
  "nickname": "Alice",
  "role": "CUSTOMER"
}
```

密码长度限制为 8–72 个 UTF-8 字节；邮箱会去除首尾空格并按 `Locale.ROOT` 转为小写。服务端固定写入 `CUSTOMER` 和 `ACTIVE`，请求体不能指定角色或状态。

## 2. 错误响应

认证接口使用扁平错误对象：

```json
{
  "code": "INVALID_CREDENTIALS",
  "message": "邮箱或密码错误"
}
```

- `400 INVALID_REQUEST`：校验失败或 JSON 格式错误；
- `401 INVALID_CREDENTIALS`：邮箱不存在、密码错误或账户已禁用；不区分具体原因；
- `401`：访问 `/me` 时没有有效 Session；
- `409 EMAIL_ALREADY_REGISTERED`：邮箱已注册。

## 3. Session 与密码边界

- 使用 Servlet 原生服务端 `HttpSession` 和默认 `JSESSIONID` Cookie，不使用 JWT 或 `localStorage` 保存登录态；
- 登录成功前调用 `changeSessionId()`，防止 Session fixation；Session 只保存用户 ID，角色每次从数据库读取；
- Cookie 默认 `HttpOnly`、`SameSite=Lax`，本地开发不强制 `Secure`；部署 HTTPS 时设置 `JOYLINK_SESSION_COOKIE_SECURE=true`；Session 超时为 30 分钟；
- 密码使用 BCrypt 哈希，`password_hash` 不进入响应、日志或 Session；未知邮箱也执行固定 dummy hash 比较；
- 请求 DTO 只做密码非空校验，密码的 8–72 个 UTF-8 字节边界由服务层统一执行，避免把 Java 字符数误当作字节数；
- 前后端分离页面发送认证请求时需要携带 Cookie（`credentials: 'include'`），生产环境应配置明确的同源或 CORS 策略。

当前切片尚未加入 CSRF Token/Origin 校验、登录限流或多实例 Session 存储；这些属于上线和后续写操作（租赁车、订单）前必须补齐的安全边界。当前没有用真实数据库写入测试账户，也没有把空库连接测试表述成注册业务测试。

## 4. 验证边界

- 控制器使用 MockMvc，服务使用 Mockito，MyBatis XML 单独解析；覆盖重复注册、密码哈希、禁用账户、未知邮箱、会话轮换、注销 Cookie、错误 JSON 和无会话访问；
- 普通 `mvnw -o test` 不提供数据库密码时，真实连接测试明确跳过；本切片没有向本机空库插入账户。
