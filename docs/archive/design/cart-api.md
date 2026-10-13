# JoyLink 租赁车接口约定

> 历史资料，仅供讨论与追溯；开发与验收以 [SRS 1.0](../../requirements/srs.md) 为准。原位置：docs/cart-api.md。

版本：v0.1（2026-09-30）

状态：本次租赁车后端切片的项目约定。接口只服务当前登录顾客，使用认证阶段创建的服务端 Session。

## 1. 接口

| 方法 | 路径 | 成功响应 | 说明 |
| --- | --- | --- | --- |
| `GET` | `/api/cart` | `200` | 返回当前顾客的租赁车；尚未创建租赁车时返回默认 3 天的空车 |
| `PUT` | `/api/cart` | `200` | 创建或修改统一租期，只接受 3、7、14 天 |
| `POST` | `/api/cart/items` | `201` | 将一款在架游戏加入租赁车 |
| `DELETE` | `/api/cart/items/{gameId}` | `200` | 移除当前顾客租赁车中的一款游戏 |

所有接口都需要有效的 `JSESSIONID`。没有登录 Session 时返回 `401`，不会创建匿名租赁车。

## 2. 请求示例

修改租期：

```json
{
  "rentalDays": 7
}
```

加入游戏：

```json
{
  "gameId": 1
}
```

游戏加入前由后端重新检查：游戏在架、没有软删除、所属分类启用。库存为 0 的在架游戏仍可以暂存；加入租赁车不会扣库存，支付阶段再重新核对并锁定库存。

## 3. 响应与金额

```json
{
  "rentalDays": 7,
  "items": [
    {
      "id": 1,
      "gameId": 1,
      "name": "JoyLink Demo · 星海远征",
      "coverUrl": null,
      "dailyRent": 12.00,
      "deposit": 80.00,
      "totalQuantity": 2,
      "availableQuantity": 2
    }
  ],
  "rentAmount": 84.00,
  "depositAmount": 80.00,
  "payableAmount": 164.00
}
```

- `rentAmount` = 所有条目的日租金之和 × `rentalDays`；
- `depositAmount` = 所有条目的押金之和；
- `payableAmount` = `rentAmount` + `depositAmount`。

金额始终由后端读取数据库中的当前价格计算，不接受前端提交的金额。

## 4. 错误响应

错误使用扁平对象：

```json
{
  "code": "GAME_NOT_RENTABLE",
  "message": "该游戏当前不可加入租赁车"
}
```

- `401 AUTHENTICATION_REQUIRED`：没有有效登录 Session；
- `400 INVALID_CART_REQUEST`：租期不在 3、7、14 天内、请求体缺字段或 JSON 格式错误；
- `409 GAME_NOT_RENTABLE`：游戏不存在、下架、软删除或分类停用；
- `409 CART_ITEM_ALREADY_EXISTS`：同一款游戏已在当前租赁车中；
- `404 CART_ITEM_NOT_FOUND`：要移除的游戏不在当前租赁车中。

## 5. 验证边界

- 控制器使用 MockMvc，服务使用 Mockito，Mapper XML 单独解析；
- 当前切片已通过 15 项租赁车定向测试和整套 45 项后端测试；
- 已在本地演示数据和已登录顾客 Session 下完成浏览器联调：加入有库存卡带并切换 7 天后显示租金 ¥84、押金 ¥80、应付 ¥164；再加入一款 0 库存但在架的卡带后汇总为 ¥140、¥140、¥280，随后通过页面移除测试条目并恢复空车；
- 联调同时确认目录详情正常返回、下架样例返回 404、未登录租赁车返回 401。订单创建、支付和库存锁定留到后续切片。
