# 旧版后端 API 汇总（重写前）

> **旧版接口，仅供查阅。** 本文依据删除旧后端前的提交 `374546c7882b836d6153b17aeae44ef1746213d5`（2026-10-14，`refactor: 精简后端样板代码并整理编码约束`）整理。当前重写分支已经移除这些业务实现，不能直接用当前后端调用本文接口。当前接口由 Springdoc 生成，访问入口见[后端说明](../../../backend/README.md#接口文档)。

来源为该提交的 Controller、DTO、Service、异常处理器及相关 Mapper XML，共 **8 个业务 Controller、26 个 HTTP 方法与路径组合**。以下是源码静态核对结果，本次未启动旧后端、连接旧数据库或进行接口联调。健康检查、Swagger/OpenAPI 等框架端点不计入业务接口数量。

## 1. 公共约定

- 请求体使用 JSON；所有路径以下述 `/api` 开头。成功响应直接返回业务对象、数组或分页对象，**没有**当前版本的 `code/message/data/requestId` 包装。
- 编号按 JSON 整数返回，金额按 JSON 数字返回；时间字段为 `LocalDateTime` 的日期时间字符串，不能套用当前版本的字符串编号和带 `Z` 的 UTC 序列化契约。
- 注册和登录使用**邮箱**，不是用户名。登录态使用原生 HttpSession 和 `JSESSIONID` Cookie，Session 保存用户编号；访问受保护接口时重新检查账户是否有效。
- 表中的“登录”指有效账户身份。旧版顾客功能入口调用 `CurrentUser.requireId()`，未额外限定 `CUSTOMER` 角色；本人数据仍按账户编号过滤。管理员入口调用 `requireAdminId()`，额外检查 `ADMIN`。
- 旧版没有当前 Spring Security/CSRF 安全链，也没有 `/api/auth/csrf` 接口。
- 错误通常为 `{"code":"错误码","message":"提示"}`。支付业务失败可能额外携带 `requestNo`；为空时省略。没有字段错误数组和请求关联编号。
- 退出登录、删除地址成功使用 **204，无响应体**。这是旧版行为，当前重写版不采用该约定。

## 2. 认证：4 个接口

来源：`account/auth/controller/AuthController.java`。

| 方法 | 路径 | 身份 | 输入 | 成功响应 |
| --- | --- | --- | --- | --- |
| POST | `/api/auth/register` | 公开 | `RegisterRequest` | 201，`AuthUserResponse`；不自动登录 |
| POST | `/api/auth/login` | 公开 | `LoginRequest` | 200，`AuthUserResponse`；建立会话并轮换 Session ID |
| GET | `/api/auth/me` | 登录 | 无 | 200，`AuthUserResponse` |
| POST | `/api/auth/logout` | 可无会话 | 无 | 204；清除当前会话与 Cookie，无会话也成功 |

| 请求类型 | 字段 | 校验与处理 |
| --- | --- | --- |
| `RegisterRequest` | `email: string` | 必填、邮箱格式、最多 254 字符；去首尾空格并转小写，平台内唯一 |
| 同上 | `nickname: string` | 必填、最多 50 字符；去首尾空格，不提供用户名默认值 |
| 同上 | `password: string` | 非空，服务层按 UTF-8 字节数校验 8～72 字节 |
| `LoginRequest` | `email/password` | 与上述邮箱、密码规则相同 |

注册固定创建 `CUSTOMER`、`ACTIVE` 账户。邮箱不存在、密码错误或账户不可用时，登录统一返回 401 / `INVALID_CREDENTIALS`。重复邮箱返回 409 / `EMAIL_ALREADY_REGISTERED`。

`AuthUserResponse`：

```json
{
  "id": 1,
  "email": "reader@example.invalid",
  "nickname": "读者",
  "role": "CUSTOMER"
}
```

## 3. 公开游戏目录：2 个接口

来源：`catalog/controller/GameCatalogController.java`。

| 方法 | 路径 | 身份 | 输入 | 成功响应 |
| --- | --- | --- | --- | --- |
| GET | `/api/catalog/games` | 公开 | 下表查询参数 | 200，`GameCatalogPage` |
| GET | `/api/catalog/games/{id}` | 公开 | 游戏编号 | 200，`GameCatalogItem` |

| 查询参数 | 类型与默认值 | 规则 |
| --- | --- | --- |
| `page` | integer，1 | 小于 1 时归一为 1 |
| `size` | integer，12 | 限制到 1～50 |
| `keyword` | string，可选 | 去首尾空格；按游戏名称包含匹配 |
| `categoryId` | integer，可选 | 按分类筛选 |
| `languageCode` | string，可选 | 去首尾空格；筛选支持且启用的语言代码 |
| `players` | integer，可选 | 满足 `minPlayers <= players <= maxPlayers` |
| `availableOnly` | boolean，false | true 时要求可租库存大于 0 |

只展示已上架、未删除且分类启用的游戏。列表按游戏创建时间、编号倒序排列；详情不存在或不可见时返回 404 / `GAME_NOT_FOUND`。

`GameCatalogPage`：`{page, size, total, items: GameCatalogItem[]}`。

`GameCatalogItem` 字段：

| 类型 | 字段 |
| --- | --- |
| integer | `id`、`categoryId`、`minPlayers`、`maxPlayers`、`totalQuantity`、`availableQuantity` |
| string | `categoryName`、`name`、`description`、`coverUrl` |
| number | `dailyRent`、`deposit` |
| string[] | `languages` |

## 4. 本人地址簿：5 个接口

来源：`account/address/controller/UserAddressController.java`。

| 方法 | 路径 | 身份 | 输入 | 成功响应 |
| --- | --- | --- | --- | --- |
| GET | `/api/addresses` | 登录 | 无 | 200，`AddressResponse[]` |
| POST | `/api/addresses` | 登录 | `AddressRequest` | 201，`AddressResponse` |
| PUT | `/api/addresses/{addressId}` | 登录 | 地址编号及完整 `AddressRequest` | 200，`AddressResponse` |
| DELETE | `/api/addresses/{addressId}` | 登录 | 地址编号 | 204 |
| PUT | `/api/addresses/{addressId}/default` | 登录 | 地址编号，无请求体 | 200，更新后的 `AddressResponse` |

`AddressRequest` 字段：

| 字段 | 类型 | 规则 |
| --- | --- | --- |
| `receiverName` | string | 必填，最多 50 字符 |
| `phone` | string | 必填，最多 30 字符；旧版未限定为 11 位数字 |
| `province/city/district` | string | 分别必填，各最多 50 字符 |
| `detail` | string | 必填，最多 255 字符 |
| `postalCode` | string | 可选，最多 20 字符；空白转换为 null |
| `isDefault` | boolean | 省略时为 false |

`AddressResponse` 为上述字段加 `id: integer`。设置默认地址时清除本人的其他默认地址；允许没有默认地址，删除后不自动指定其他地址。不存在或属于他人的地址返回 404 / `ADDRESS_NOT_FOUND`。

## 5. 租赁车：4 个接口

来源：`order/cart/controller/RentalCartController.java`。

| 方法 | 路径 | 身份 | 输入 | 成功响应 |
| --- | --- | --- | --- | --- |
| GET | `/api/cart` | 登录 | 无 | 200，`CartResponse` |
| PUT | `/api/cart` | 登录 | `{"rentalDays":7}` | 200，`CartResponse` |
| POST | `/api/cart/items` | 登录 | `{"gameId":1}` | 201，`CartResponse` |
| DELETE | `/api/cart/items/{gameId}` | 登录 | 游戏编号 | 200，剩余 `CartResponse` |

- 全车统一租期，旧版只接受 **3、7、14 天**，默认 3 天。
- 同款游戏只保存一条，不支持数量字段。重复添加返回 409 / `CART_ITEM_ALREADY_EXISTS`；删除不存在的条目返回 404 / `CART_ITEM_NOT_FOUND`。
- 添加时重新校验游戏可租资格；不可加入时返回 409 / `GAME_NOT_RENTABLE`。加入租赁车不扣库存。
- 租金为每款日租金乘租期后求和，押金为每款押金之和，应付金额为两者相加。

`CartResponse`：`{rentalDays, items: CartItemResponse[], rentAmount, depositAmount, payableAmount}`。

`CartItemResponse`：`{id, gameId, name, coverUrl, dailyRent, deposit, totalQuantity, availableQuantity}`。编号、库存为整数，金额为数字。

## 6. 本人订单：4 个接口

来源：`order/controller/RentalOrderController.java`。

| 方法 | 路径 | 身份 | 输入 | 成功响应 |
| --- | --- | --- | --- | --- |
| POST | `/api/orders` | 登录 | `{"addressId":1}`，必填正整数 | 201，`OrderResponse` |
| GET | `/api/orders` | 登录 | `page=1&size=10` | 200，`OrderPage` |
| GET | `/api/orders/{orderId}` | 登录 | 订单编号 | 200，`OrderResponse` |
| POST | `/api/orders/{orderId}/receipt` | 登录 | 订单编号，无请求体 | 200，`OrderResponse` |

- 建单读取**当前租赁车**和所选本人地址，保存价格、地址快照及初始状态历史，生成 `PENDING_PAYMENT` 订单，并移除本次已下单的租赁车条目。租赁车本身及租期保留。
- 旧版建单没有 `confirmationId` 或确认内容绑定，也不在建单时占用库存。
- 列表要求 `page >= 1`、`1 <= size <= 50`，超出范围返回 400，而非像目录接口一样自动归一。
- 本人查询不到的订单返回 404 / `ORDER_NOT_FOUND`；空租赁车返回 409 / `EMPTY_CART`；不可下单的游戏返回 409 / `GAME_NOT_RENTABLE`。
- 确认收货将 `SHIPPED` 改为 `RENTING`，以确认时间作为收货时间，归还截止为确认时间加租期；已经 `RENTING` 时返回原结果，其他状态返回 409 / `RECEIPT_STATE_CONFLICT`。

响应类型：

| 类型 | 字段 |
| --- | --- |
| `OrderPage` | `items: OrderSummary[]`、`total`、`page`、`size` |
| `OrderSummary` | `id`、`orderNo`、`status`、`rentalDays`、`payableAmount`、`createdAt` |
| `OrderResponse` | `id`、`orderNo`、`status`、`rentalDays`、`rentAmount`、`depositAmount`、`payableAmount`、`createdAt`、`shippingAddress: OrderAddressResponse`、`items: OrderItemResponse[]`、`statusHistory: OrderStatusHistoryResponse[]`、`shipment: ShipmentResponse`、`receivedAt`、`returnDueAt` |
| `OrderAddressResponse` | `receiverName`、`phone`、`province`、`city`、`district`、`detail`、`postalCode` |
| `OrderItemResponse` | `gameId`、`gameName`、`dailyRent`、`deposit`、`rentSubtotal` |
| `OrderStatusHistoryResponse` | `id`、`fromStatus`、`toStatus`、`operatorType`、`reason`、`createdAt` |
| `ShipmentResponse` | `carrier`、`trackingNo`、`shippedAt` |

未发货、未收货时对应对象或时间可以为 null；初始历史的 `fromStatus` 可为 null。旧版响应包含独立的 `statusHistory`，不代表当前设计需要恢复订单时间线。

旧版 `OrderStatus` 枚举：`PENDING_PAYMENT/PENDING_SHIPMENT/SHIPPED/RENTING/RETURN_REQUESTED/COMPLETED/CANCELLED`。枚举中存在某状态，不代表该版本已实现进入该状态的 API。`operatorType` 为 `CUSTOMER/ADMIN/SYSTEM`。

## 7. 本地模拟支付：2 个接口

来源：`order/payment/controller/PaymentController.java`。

| 方法 | 路径 | 身份 | 输入 | 成功响应 |
| --- | --- | --- | --- | --- |
| GET | `/api/orders/{orderId}/payment/request` | 登录 | 本人订单编号 | 200，`{"requestNo":"joylink-order-1"}` |
| POST | `/api/orders/{orderId}/payment` | 登录 | `{"requestNo":"joylink-order-1"}` | 200，`PaymentResponse` |

- `requestNo` 必填、最多 64 字符，服务层去首尾空格。获取请求号时优先返回已有支付记录的请求号；没有记录时返回 `joylink-order-{orderId}`。
- 支付只处理本人订单，成功将订单变为 `PENDING_SHIPMENT`，**此时才扣减旧库存表中的可租量**。
- 相同请求号的已成功支付返回原支付结果及当前订单状态；请求号与原订单绑定不一致或被其他订单使用时返回 409 / `PAYMENT_REQUEST_CONFLICT`。
- 待支付以外的非法状态返回 409 / `PAYMENT_ORDER_STATE_CONFLICT`。库存不足时记录本次支付失败，返回 409 / `INSUFFICIENT_STOCK`，订单保留待支付状态。

`PaymentResponse`：`{orderId, orderNo, requestNo, paymentStatus, orderStatus, amount}`。`paymentStatus` 枚举为 `PENDING/SUCCESS/FAILED`，成功支付响应为 `SUCCESS`。

库存不足的错误结构：

```json
{
  "code": "INSUFFICIENT_STOCK",
  "message": "卡带可用库存不足，支付未完成",
  "requestNo": "joylink-order-1"
}
```

上述 message 对应实际库存不足分支；其他支付业务失败会使用对应原因文本。失败 HTTP 响应不是 `PaymentResponse`。

## 8. 管理员订单与发货：3 个接口

来源：`order/shipment/controller/AdminOrderController.java`。

| 方法 | 路径 | 身份 | 输入 | 成功响应 |
| --- | --- | --- | --- | --- |
| GET | `/api/admin/orders` | ADMIN | `status?`、`page=1`、`size=10` | 200，`OrderPage` |
| GET | `/api/admin/orders/{orderId}` | ADMIN | 订单编号 | 200，`OrderResponse` |
| POST | `/api/admin/orders/{orderId}/shipment` | ADMIN | `ShipmentRequest` | 200，`OrderResponse` |

分页范围与本人订单一致；`status` 使用旧版 `OrderStatus` 枚举。

`ShipmentRequest`：

```json
{
  "carrier": "示例快递",
  "trackingNo": "TEST123456"
}
```

`carrier` 必填、最多 80 字符；`trackingNo` 必填、最多 100 字符。服务层拒绝控制字符并去除首尾空白。

发货要求 `PENDING_SHIPMENT`，同一事务保存物流、`SHIPPED` 状态、历史、操作日志及待发邮件。已经 `SHIPPED` 且物流信息相同的重复请求返回原结果；状态或物流不匹配返回 409 / `SHIPMENT_STATE_CONFLICT`。发货接口登记邮件，实际发送由下面的邮件接口触发。

## 9. 管理员发货邮件：2 个接口

来源：`order/shipment/controller/ShipmentEmailController.java`。

| 方法 | 路径 | 身份 | 输入 | 正常返回 |
| --- | --- | --- | --- | --- |
| GET | `/api/admin/orders/{orderId}/shipment-email` | ADMIN | 订单编号 | 200，`EmailDeliveryResponse` |
| POST | `/api/admin/orders/{orderId}/shipment-email` | ADMIN | 订单编号，无请求体 | 200，`EmailDeliveryResponse` |

`EmailDeliveryResponse`：

| 字段 | 类型与含义 |
| --- | --- |
| `status` | `PENDING/SENT/FAILED` |
| `attemptCount` | integer，已记录的发送尝试次数 |
| `lastError` | `SMTP_SEND_FAILED` 或 null |
| `sentAt` | 发送成功时间或 null |
| `configured` | boolean，发送所需 SMTP 配置是否具备 |

没有可发送配置时返回当前记录及 `configured:false`；已经发送成功时返回原结果。SMTP 失败会记录 `FAILED`，**HTTP 仍为 200**，需读取响应中的状态。旧版是显式发送接口，不具备当前设计的“每隔一分钟自动重试三次”调度流程。

邮件记录不存在返回 404 / `SHIPMENT_EMAIL_NOT_FOUND`。源码还存在一个旧异常映射缺口：POST 入口找不到订单时抛出的 `OrderNotFoundException` 未被该 Controller 的专用处理器覆盖，会落入通用 500 / `INTERNAL_ERROR`；本次仅静态核对，未运行复现。

## 10. 错误码索引

各模块原有 Advice 存在差异，以下按已经定义的处理分支归类；例如同为参数错误，目录通常使用 `INVALID_REQUEST`，地址、租赁车、订单和支付有各自代码。

| HTTP | 错误码 | 典型情况 |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` | 认证或通用参数/JSON 校验失败 |
| 400 | `INVALID_ADDRESS_REQUEST` | 地址请求校验失败 |
| 400 | `INVALID_CART_REQUEST` | 租赁车请求或租期非法 |
| 400 | `INVALID_ORDER_REQUEST` | 建单、订单分页、发货输入非法 |
| 400 | `INVALID_PAYMENT_REQUEST` | 支付请求体或请求号非法 |
| 401 | `AUTHENTICATION_REQUIRED` | 没有有效登录会话 |
| 401 | `INVALID_CREDENTIALS` | 登录凭证错误或账户不可用 |
| 403 | `ADMIN_REQUIRED` | 当前账户不是管理员 |
| 404 | `GAME_NOT_FOUND` | 公开目录中不存在可见游戏 |
| 404 | `ADDRESS_NOT_FOUND` | 地址不存在或不属于本人 |
| 404 | `CART_ITEM_NOT_FOUND` | 租赁车中没有指定游戏 |
| 404 | `ORDER_NOT_FOUND` | 本人或管理员订单接口找不到订单 |
| 404 | `SHIPMENT_EMAIL_NOT_FOUND` | 没有对应发货邮件记录 |
| 409 | `EMAIL_ALREADY_REGISTERED` | 注册邮箱重复 |
| 409 | `CART_ITEM_ALREADY_EXISTS` | 重复加入同款游戏 |
| 409 | `EMPTY_CART` | 从空租赁车建单 |
| 409 | `GAME_NOT_RENTABLE` | 游戏不可加入租赁车或不可下单 |
| 409 | `INSUFFICIENT_STOCK` | 模拟支付时库存不足 |
| 409 | `PAYMENT_REQUEST_CONFLICT` | 支付请求号冲突 |
| 409 | `PAYMENT_ORDER_STATE_CONFLICT` | 订单状态不允许支付 |
| 409 | `SHIPMENT_STATE_CONFLICT` | 订单状态或物流不允许发货 |
| 409 | `RECEIPT_STATE_CONFLICT` | 订单状态不允许确认收货 |
| 500 | `INTERNAL_ERROR` | 未预期内部异常 |

未单独映射的框架 HTTP 错误保留其状态，并可能使用 `INVALID_REQUEST`，因此该代码不只会伴随 400。

## 11. 旧版接口范围与查阅方式

该版本没有账户资料/改密 API、管理员分类或游戏维护 API、订单取消或归还 API、运营统计或日志查询 API，也没有新的结算确认标识接口。不能从已有 Service、枚举或目标需求推断这些 HTTP 接口已经存在。

本文以提交中的源码为准；早期分模块约定仍保留在[认证](auth-api.md)、[目录](catalog-api.md)、[地址](address-api.md)、[租赁车](cart-api.md)、[订单](order-api.md)、[模拟支付](payment-api.md)文档中，它们记录的是各自编写时的方案和验证边界。

从仓库根目录读取任一旧文件，无需切换分支或恢复旧实现：

```bash
git show 374546c:backend/src/main/java/com/joylink/account/auth/controller/AuthController.java
git show 374546c:backend/src/main/java/com/joylink/order/dto/OrderResponse.java
```
