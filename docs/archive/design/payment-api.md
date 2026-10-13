# JoyLink 模拟支付接口约定

> 历史资料，仅供讨论与追溯；开发与验收以 [SRS 1.0](../../requirements/srs.md) 为准。原位置：docs/payment-api.md。

版本：v0.1（2026-10-02）

本接口只模拟支付状态变化，不连接真实支付渠道，也不接收真实资金。支付成功时在同一数据库事务中扣减卡带可用库存，并把订单推进到 `PENDING_SHIPMENT`。

## 1. 接口

| 方法 | 路径 | 成功响应 | 说明 |
| --- | --- | --- | --- |
| `POST` | `/api/orders/{orderId}/payment` | `200` | 为当前顾客的待支付订单执行一次模拟支付 |

请求体只提交客户端生成的幂等请求号：

```json
{
  "requestNo": "joylink-demo-request-001"
}
```

金额始终读取订单的 `payable_amount`，不接受前端传入金额。页面在同一订单重试时复用请求号。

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

模拟支付控制器 4 项、服务 5 项、Mapper XML 1 项测试通过；加入支付切片后全量后端测试为 79 项运行、0 失败、0 错误，数据库集成测试跳过 1 项。前端生产构建通过，Vite 转换 17 个模块；浏览器真实支付联调需在项目使用者重启新 JAR 后继续。
