# JoyLink 模拟支付接口约定

> 历史资料，仅供讨论与追溯；开发与验收以 [SRS 1.0](../../requirements/srs.md) 为准。原位置：docs/payment-api.md。

版本：v0.2（2026-10-12）

本接口只模拟支付状态变化，不连接真实支付渠道，也不接收真实资金。支付成功时在同一数据库事务中扣减卡带可用库存，并把订单推进到 `PENDING_SHIPMENT`。

## 1. 接口

| 方法 | 路径 | 成功响应 | 说明 |
| --- | --- | --- | --- |
| `POST` | `/api/orders/{orderId}/payment` | `200` | 为当前顾客的待支付订单执行一次模拟支付 |
| `GET` | `/api/orders/{orderId}/payment/request` | `200` | 为本人订单读取固定请求号，响应为 `{"requestNo":"..."}` |

前端每次支付前先读取请求号，再将该值提交。已有支付记录返回原请求号（包括旧版本的失败记录）；没有记录时返回 `joylink-order-{orderId}`。刷新、重新登录和更换设备不依赖页面内存恢复。读取接口同样检查会话、账户有效性和订单归属。

支付请求体：

```json
{
  "requestNo": "joylink-demo-request-001"
}
```

金额始终读取订单的 `payable_amount`，不接受前端传入金额。

成功响应示例：

```json
{
  "orderId": 1,
  "orderNo": "JL...",
  "requestNo": "joylink-demo-request-001",
  "paymentStatus": "SUCCESS",
  "orderStatus": "PENDING_SHIPMENT",
  "amount": 164.00
}
```

## 2. 事务与幂等规则

- 先按订单 ID 和当前用户锁定订单，再按 `game_id` 升序锁定所有库存行，减少并发支付的死锁和超卖风险。
- 同一订单的支付记录读取受订单锁保护，不对不存在的支付记录加间隙锁；跨订单请求号重复由唯一键拒绝。2026-10-12 的真实并发测试曾复现旧锁策略死锁，调整后通过回归。
- 库存全部可用时，扣减每个条目的 `available_quantity`、增加库存版本、更新订单状态、写入支付成功记录和状态历史；这些写入在同一事务中完成。
- 任一库存行不存在或可用量为 0 时，订单保持 `PENDING_PAYMENT`，支付记录记为 `FAILED`，返回 `409 INSUFFICIENT_STOCK`；同一请求号可在库存补充后重试。
- 同一订单使用原请求号重复提交会返回原成功结果，不会再次扣库存；同一订单换用其他请求号或请求号已属于其他订单时返回 `409 PAYMENT_REQUEST_CONFLICT`。

## 3. 错误响应

- `401 AUTHENTICATION_REQUIRED`：没有有效登录 Session；
- `400 INVALID_PAYMENT_REQUEST`：请求号为空或超过 64 个字符；
- `404 ORDER_NOT_FOUND`：订单不存在或不属于当前顾客；
- `409 INSUFFICIENT_STOCK`：库存不足，订单仍待支付；
- `409 PAYMENT_REQUEST_CONFLICT`：请求号与已有支付记录冲突；
- `409 PAYMENT_ORDER_STATE_CONFLICT`：订单当前状态不能支付。

## 4. 验证边界

2026-10-12：真实 MySQL 测试覆盖旧请求号恢复、失败后补库存重试、重复成功请求、越权、多个条目中库存不足、事务中途异常回滚，以及同订单并发和跨订单争抢最后库存（各重复 10 次）。前端自动测试覆盖新页面模块重新获取请求号和失效会话阻止支付 POST。

随后在独立测试库上完成浏览器建单、库存不足失败、刷新后补库存重试成功，以及停用账户后的旧会话拒绝与页面清理。核对失败和成功使用同一支付记录、尝试次数 2、只扣减一次库存。截图和详细结果见开发记录；发货归还等完整租赁闭环尚未验收。
