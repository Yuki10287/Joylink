# 租赁车、下单与支付取消接口

本次实现范围为 FR-CART-01～03、FR-ORD-01～04/07～11、FR-PAY-01～05/07/09/15/16 的下单、支付和取消部分，以及 FR-ADDR-02 的订单地址快照。发货、收货、归还、邮件和运营统计另行实现。统一响应、错误码及标量格式沿用 [响应契约](response-and-error-contract.md)。

## 权限与路径

顾客接口只操作登录身份对应的数据，用户编号和会话版本来自 Spring Security。管理员只通过管理查询入口查看订单，不能代顾客支付、取消或操作租赁车。所有写请求使用 Session Cookie 和 CSRF Header，参见 [认证接口](auth-and-account-api.md)。

本页接口成功均返回 HTTP 200，确认登记和建单重试也返回原有结果。订单编号、游戏编号、地址编号使用十进制字符串；金额为两位小数字符串，时间为 UTC 的 ISO 8601 字符串。

| 方法与路径 | 用途 | 成功 data |
| --- | --- | --- |
| GET `/api/cart` | 查看本人租赁车及当前目录价格、可租资格 | 租赁车 |
| PUT `/api/cart/items/{gameId}` | 添加一款可租游戏；已在车中时保持一条 | 租赁车 |
| DELETE `/api/cart/items/{gameId}` | 移除条目；已不存在时保持原车 | 租赁车 |
| PUT `/api/cart/rental-days` | 修改全车租期 | 租赁车 |
| PUT `/api/checkout-confirmations/{key}` | 登记本次确认的固定内容 | 确认记录 |
| GET `/api/checkout-confirmations/{key}` | 恢复原确认及已关联的订单编号 | 确认记录 |
| POST `/api/orders` | 根据已登记确认建单，或返回原订单 | 订单详情 |
| GET `/api/orders` | 分页查看本人订单 | 订单摘要分页 |
| GET `/api/orders/{orderId}` | 查看本人订单及固定快照 | 订单详情 |
| POST `/api/orders/{orderId}/payment` | 模拟支付 | 订单详情 |
| POST `/api/orders/{orderId}/cancellation` | 取消待支付或待发货订单 | 订单详情 |
| GET `/api/admin/orders` | 管理员分页查看全部订单 | 订单摘要分页 |
| GET `/api/admin/orders/{orderId}` | 管理员查看订单详情 | 订单详情 |

两个列表均接受 `status`、`page`、`pageSize`；默认第 1 页、每页 20 条，最多 100 条。按创建时间和编号降序，返回 `list/total/page/pageSize`。

## 租赁车与确认内容

租期请求为 `{"rentalDays":4}`，允许 3～30 的整数。新租赁车的租期为空，必须明确选择；不替用户填入默认租期。

租赁车返回 `rentalDays/items/rentAmount/depositAmount/totalAmount`。条目包含 `id/name/dailyRent/deposit/availableStock/rentable`，每款恒为一张。未选择租期时租金、总额为空，押金仍可计算。下架、分类停用或库存耗尽的已加入条目继续展示，并标记 `rentable: false`。租赁车不占库存。

前端进入确认流程时生成一个随机 UUID 作为 `key`，保存它用于刷新、重开和重试。确认内容示例：

```json
{
  "gameIds": ["101", "102"],
  "rentalDays": 4,
  "addressId": "20"
}
```

游戏列表非空、编号为正整数、同款不能重复，地址必填，租期按上述范围校验。服务端拒绝重复游戏后按编号排序，按结构和值比较内容。

登记成功返回 `confirmationKey/content/orderId`；尚未建单时 `orderId` 为空。登记只绑定内容，不占库存、不生成订单、不启动倒计时；目录、现存地址及库存的最终检查在建单事务中执行。相同标识搭配不同内容返回 `CONFIRMATION_CONTENT_MISMATCH`，改变条目、租期或地址需重新确认并生成新标识。

建单请求：

```json
{
  "confirmationKey": "186460e8-3570-4c6d-8f21-7faee81c39c8",
  "content": {
    "gameIds": ["101", "102"],
    "rentalDays": 4,
    "addressId": "20"
  }
}
```

服务端使用确认记录中的绑定内容，不读取当前租赁车来替换请求。建单失败仍保留绑定；同一标识重试不得更改内容。成功后原确认始终关联同一订单，包括已取消订单。新标识即为独立请求，即使内容相同。租赁车的增删仍由租赁车接口完成，建单不重新解释或覆盖当前租赁车内容。

## 订单响应与状态结果

订单摘要包含：

- `id/status/rentalDays`；
- `rentAmount/depositAmount/totalAmount`；
- `createdAt/paymentDueAt`；
- `paymentResult/paidAt`；
- `cancelReason/cancelledAt`；
- `refundResult/refundAmount/refundedAt`。

订单详情在摘要字段外增加 `customerId/recipientName/phone/addressText/items`。每个明细包含 `gameId/gameName/dailyRent/deposit`，全部取建单快照。尚未发生的支付、取消和退款字段为 `null`。

建单成功进入 `PENDING_PAYMENT`，预占全单库存，并保存建单时间加 5 分钟的原支付截止。期限内模拟支付进入 `PENDING_SHIPMENT`，保存首次支付结果和时间，不再次占库存。

未支付取消释放库存，支付与退款字段为空。已支付未发货取消释放库存，并保存原租金加押金的模拟退款成功结果、金额和首次时间。重复取消返回首次结果；原支付已成功的重试返回首次支付结果及订单当前状态，包括后来取消和退款的结果。

支付入口在取得订单锁后读取数据库时间；严格早于截止才可支付。到期时完成取消、库存释放和状态日志并提交，随后返回 HTTP 409 / `PAYMENT_DEADLINE_PASSED`。客户端随后查询订单即可取得已保存的取消结果。主动取消后的未支付订单返回 `ORDER_STATE_CONFLICT`。

## 事务、扫描与错误

确认登记使用独立短事务；唯一键冲突后结束该事务，再读取并比较原绑定。建单锁确认记录，再通过账户与地址服务取得共享锁，按目录服务的固定锁顺序预占全部游戏；任一条目失败，全部预占、订单、明细和成功日志一起回滚。

支付、取消与扫描锁同一订单后做状态判断，条件更新成功才释放库存并追加状态事件。取消与支付并发时按实际取得锁并提交的顺序产生结果。成功状态日志包含实际库存增减、适用的支付或退款金额；失败事务结束后单独记录拒绝或失败原因，不保存完整请求或收件信息。

默认每 10 秒扫描最多 100 条到期待支付订单，每单使用独立事务、重新检查状态和期限。扫描不依赖顾客在线；单笔失败保留待处理状态并记录错误，后续扫描继续处理。扫描可能延后取消的执行，支付入口仍严格按原截止拒付。

| 属性 | 默认值 | 用途 |
| --- | --- | --- |
| `joylink.order.expiry-cron` | `*/10 * * * * *` | 到期扫描周期；`-` 关闭扫描，供隔离测试使用 |
| `joylink.order.transaction-attempts` | `3` | 分类归属竞争、死锁及锁等待失败的事务尝试上限 |
| `joylink.order.transaction-timeout-seconds` | `10` | 单次订单事务超时 |

重试前整笔事务已回滚，只重试明确的锁竞争。连接故障等导致提交结果未知时向上传递错误，不自动重放写入；客户端先查询原确认关联或原订单，再按同一标识重试。

常见错误沿用公共枚举：输入校验使用 `VALIDATION_FAILED`；小数租期或无法解析的 JSON 使用 `INVALID_REQUEST`；确认内容变化、库存不足、不可租、非法状态及支付到期分别使用已有业务错误码。他人和不存在的确认、地址或订单统一为 `RESOURCE_NOT_FOUND`。未登录、角色不符、CSRF 不符按统一认证契约处理。

## 验证范围

`OrderIntegrationTests` 使用正式 SQL 初始化的真实 MySQL，覆盖 AC-29～38、AC-42～47、AC-49/50/58 及 AC-71/72/73 的本次范围：确认绑定和并发、全单回滚、最后库存竞争、目录变化整笔重试、实际锁等待超时重试、支付与取消两种锁顺序、锁后期限判断、快照、权限、输入和 JSON 契约、日志故障回滚。`OrderDeadlineSchedulingTests` 验证实际定时触发在没有顾客请求时完成取消。

这些测试不代表发货、收货、归还、邮件或前端联调已完成。
