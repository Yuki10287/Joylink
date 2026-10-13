# JoyLink 收货地址接口约定

> 历史资料，仅供讨论与追溯；开发与验收以 [SRS 1.0](../../requirements/srs.md) 为准。原位置：docs/address-api.md。

版本：v0.1（2026-09-30）

接口只服务当前登录顾客，使用认证阶段创建的服务端 Session。所有查询和写入都按 Session 中的用户 ID 隔离，前端不能提交或替换 `user_id`。

## 1. 接口

| 方法 | 路径 | 成功响应 | 说明 |
| --- | --- | --- | --- |
| `GET` | `/api/addresses` | `200` | 默认地址优先，其余按创建时间倒序返回 |
| `POST` | `/api/addresses` | `201` | 新增地址；`isDefault=true` 时切换默认地址 |
| `PUT` | `/api/addresses/{id}` | `200` | 全量修改本人地址 |
| `PUT` | `/api/addresses/{id}/default` | `200` | 将本人地址设为默认 |
| `DELETE` | `/api/addresses/{id}` | `204` | 删除本人地址 |

请求体字段：`receiverName`、`phone`、`province`、`city`、`district`、`detail` 必填；`postalCode` 可选；`isDefault` 默认为 `false`。

字段长度上限与 `user_address` 表一致：50、30、50、50、50、255、20。空邮编会归一为 `null`。

## 2. 默认地址和权限

切换默认地址的写操作在事务中先锁定当前用户账户行，再清除旧默认并设置新默认，避免并发写入产生多个默认地址。地址删除后不自动提升其他地址；下单时由顾客明确选择地址。

没有登录 Session 返回 `401 AUTHENTICATION_REQUIRED`；请求校验失败返回 `400 INVALID_ADDRESS_REQUEST`；地址不存在或不属于当前用户返回 `404 ADDRESS_NOT_FOUND`。

## 3. 验证边界

地址控制器 7 项、服务 5 项、Mapper XML 1 项测试通过；整套后端测试为 58 项运行、0 失败、0 错误，数据库集成测试因测试进程未提供密码跳过 1 项。真实数据库写入和浏览器地址联调留到前端切片。
