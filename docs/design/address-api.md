# 地址管理接口

本文对应 FR-ADDR-01～03、NFR-SEC-03，以及 AC-11、AC-71、AC-72 的地址簿部分和 AC-81。下单选择地址和冻结收件信息见[订单接口](checkout-and-order-api.md)，后续地址修改或删除不改变订单快照。

## 权限与响应

接口前缀为 `/api/account/addresses`。全部接口仅允许已登录顾客访问，账户编号从 Spring Security 的登录身份取得。管理员不能读取或维护顾客完整地址簿。

响应沿用[统一响应与错误设计](response-and-error-contract.md)。成功响应的 `data` 见下表；创建返回 HTTP 201，其余成功返回 HTTP 200，删除返回 `data: null`，不使用 204。

| 方法与路径 | 用途 | 成功 data |
| --- | --- | --- |
| GET `/api/account/addresses` | 查看本人全部地址，按地址编号升序 | 地址数组；没有地址时为 `[]` |
| GET `/api/account/addresses/{addressId}` | 查看本人一条地址 | 地址对象 |
| POST `/api/account/addresses` | 新增本人地址 | 新建的地址对象 |
| PUT `/api/account/addresses/{addressId}` | 完整替换该地址的三个可编辑字段 | 修改后的地址对象 |
| DELETE `/api/account/addresses/{addressId}` | 删除本人地址 | `null` |

地址对象仅包含以下字段：

| 字段 | 类型 | 含义 |
| --- | --- | --- |
| `id` | 字符串 | 数据库生成的地址编号；BIGINT 按十进制字符串返回 |
| `recipientName` | 字符串 | 收件人 |
| `phone` | 字符串 | 联系电话，保留开头的零 |
| `addressText` | 字符串 | 单一完整地址文本 |

POST 与 PUT 使用同一个请求结构：

```json
{
  "recipientName": "收件人",
  "phone": "13800138000",
  "addressText": "南京市示例街道一号"
}
```

三个字段均为必填，且不能只含空白。收件人为 1～30 个字符，联系电话必须是 11 位 `0–9` 数字，完整地址为 1～200 个字符。服务端使用 Jakarta Validation；新增和修改执行同一组规则。没有默认地址字段，也不拆分省、市、区。收件人可以与账户昵称不同。

地址编号和归属由服务端维护，请求体不提供账户编号或地址编号字段。接口只修改当前顾客的地址；系统字段不参与请求映射。

## 会话、错误与事务

写请求继续使用[认证与账户接口](auth-and-account-api.md)约定的 Session Cookie 和 CSRF Token。调用前通过 `GET /api/auth/csrf` 获取 Cookie，随后在写请求的 `X-XSRF-TOKEN` 请求头携带对应值。

| 情形 | HTTP 状态 | 错误码 |
| --- | --- | --- |
| 未登录或旧会话已因改密失效 | 401 | `AUTHENTICATION_REQUIRED` |
| 管理员访问地址簿 | 403 | `ACCESS_DENIED` |
| 写请求缺少或携带错误 CSRF Token | 403 | `CSRF_TOKEN_INVALID` |
| 字段缺失、空白、长度或格式不合法 | 400 | `VALIDATION_FAILED`，`errors` 包含具体字段和原因 |
| 地址不存在或不属于当前顾客 | 404 | `RESOURCE_NOT_FOUND` |
| 未预期数据库或日志故障 | 500 | `INTERNAL_ERROR` |

删除后再次删除同一编号返回 404，不追加成功记录。错误信息不区分“他人的地址”和“地址不存在”。

新增、修改和删除各自使用一个数据库事务，按[数据库锁顺序](database-transactions.md#42-锁顺序与约束分工)先锁账户行，再锁待修改的地址行。取得账户锁后重新核对登录时的 `authVersion`，因此等到改密事务提交后才取得锁的旧会话不能继续写入。字段、权限、归属或版本校验失败时，地址保持原状。

每次成功写入在同一事务追加 `ADDRESS_CREATED`、`ADDRESS_UPDATED` 或 `ADDRESS_DELETED` 操作记录。记录包含顾客编号、地址编号、动作、结果和时间，`detail` 为空；不保存收件人、电话和完整地址。日志保存失败时，关联地址写入一起回滚。删除地址不会删除已有操作记录，也不会修改其他模块的数据。
