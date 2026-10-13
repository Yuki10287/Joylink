# JoyLink 游戏目录接口约定

> 历史资料，仅供讨论与追溯；开发与验收以 [SRS 1.0](../../requirements/srs.md) 为准。原位置：docs/catalog-api.md。

版本：v0.1（2026-09-29）

状态：本次业务切片的项目约定，需求文档没有规定 URL、分页参数名或 JSON 字段名；后续如与老师要求冲突，以老师要求为准。

## 1. 公开接口

访客可以调用以下只读接口，不需要登录：

```text
GET /api/catalog/games
GET /api/catalog/games/{id}
```

两类接口只展示同时满足以下条件的游戏：

- `game.shelf_status = 'ON_SHELF'`；
- `game.deleted_at IS NULL`；
- 所属分类 `category.is_enabled = TRUE`。

没有演示数据时，列表仍返回 HTTP 200 和空数组；详情找不到、下架或软删除时返回 HTTP 404。

## 2. 列表参数

| 参数 | 类型 | 默认/限制 | 说明 |
| --- | --- | --- | --- |
| `page` | 整数 | `1`；小于 1 按 1 处理 | 页码从 1 开始 |
| `size` | 整数 | `12`；限制在 1–50 | 单页大小 |
| `keyword` | 字符串 | 可选；首尾空格忽略 | 只匹配游戏名称，不扩展到描述 |
| `categoryId` | 长整数 | 可选 | 精确匹配主分类 |
| `languageCode` | 字符串 | 可选 | 匹配已启用语言代码；多语言关系不会造成重复游戏 |
| `players` | 整数 | 可选 | 满足 `min_players <= players <= max_players` |
| `availableOnly` | 布尔 | `false` | 为 `true` 时只保留可租库存大于 0 的游戏 |

排序固定为 `created_at DESC, id DESC`，避免同一页在数据不变时顺序漂移。

## 3. 列表响应

```json
{
  "page": 1,
  "size": 12,
  "total": 0,
  "items": []
}
```

`items` 中的字段：

| 字段 | 来源/含义 |
| --- | --- |
| `id`、`name`、`description`、`coverUrl` | `game` |
| `categoryId`、`categoryName` | 已启用的主分类 |
| `minPlayers`、`maxPlayers`、`dailyRent`、`deposit` | `game` 的公开租赁信息 |
| `totalQuantity`、`availableQuantity` | `game_inventory`；缺少库存行时按 0 展示 |
| `languages` | 已启用语言的代码数组；没有语言时为空数组 |

列表和详情暂时使用同一组字段，后续可在不改变列表契约的情况下为详情增加扩展字段。

## 4. 实现与验证边界

- MyBatis 使用 XML 动态 SQL，所有外部参数使用 `#{}` 绑定，不使用 `${}` 拼接。
- `count` 与列表查询共用同一组可见性和筛选条件。
- 当前切片只读取数据库，不插入种子数据；Mapper 的真实数据库 smoke test 需要另行设计隔离数据，不能把当前空库当成业务数据验证。
- 控制器测试使用 MockMvc，服务测试使用 Mockito；没有数据库密码时，项目的普通测试不会连接 MySQL。
