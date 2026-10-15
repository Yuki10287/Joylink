# 操作记录服务

`shared.audit.OperationLogService.append(OperationLogEntry)` 是模块内部协作接口，对应 FR-LOG-01/02、NFR-AUD-01，以及[数据库设计](database-transactions.md)中的 `operation_log`。业务模块调用该接口追加记录，不直接使用日志 Mapper；当前没有日志查询、修改、删除 HTTP 接口。

## 事务与字段

调用必须已有事务。服务通过 Spring 的 `MANDATORY` 传播加入调用方事务，无事务调用直接失败。成功日志和业务写入一起提交或回滚；订单事务失败后的拒绝或失败记录，由订单服务另开短事务调用本接口。共用日志服务本身不异步写入、不另起事务、不吞掉异常或重试。

调用方传入以下内容：

| 字段 | 含义与来源 |
| --- | --- |
| `actorKind` / `actorId` | 操作者类型及账户编号。顾客、管理员必须有编号；系统、匿名操作不传编号。 |
| `source` | 请求或调度任务。 |
| `action` | 业务操作枚举。 |
| `entityType` / `entityId` | 操作对象类型及编号；记录不随对象删除而删除。 |
| `result` | 实际操作结果枚举。 |
| `detail` | 该操作需要的 JSON 对象，可为空；由调用业务服务选择字段。 |
| `occurredAt` | 业务生效时间，按 UTC 保存；订单期限事件由订单模块按其时间规则提供。 |

记录编号和 `recordedAt` 由数据库生成。服务使用 Jakarta Validation 校验必填项和编号，检查操作者与编号匹配、详情为对象；已约定的 `ORDER_STATE_CHANGED` 要求订单编号、成功结果和 `from_status`、`to_status`、`reason`，实际状态迁移是否合法仍由订单服务负责。数据库继续执行已有 FK 和 CHECK 约束。

## 已接入操作与隐私

- 地址新增、修改、删除：`ADDRESS_CREATED`、`ADDRESS_UPDATED`、`ADDRESS_DELETED`。只记录操作者、地址编号、动作、结果和时间，不复制收件人、电话及完整地址。
- 分类新增、修改、删除：`CATEGORY_CREATED`、`CATEGORY_UPDATED`、`CATEGORY_DELETED`。
- 游戏新增、修改、总库存调整：`GAME_CREATED`、`GAME_UPDATED`、`GAME_STOCK_CHANGED`。总库存调整记录目标总量和当时占用量。
- 订单创建、支付和取消的实际迁移：`ORDER_STATE_CHANGED`，包含原状态、新状态、原因及适用的库存、支付和退款信息。回滚后的尝试使用 `ORDER_CREATE/ORDER_PAY/ORDER_CANCEL` 配合 `REJECTED/FAILED`，只记录受控错误码。

新动作随实际业务加入所属枚举，不预建全部未来操作。业务成功才追加成功记录；订单状态不变的幂等重放不追加成功迁移记录。库存预占和释放由订单事务协调，库存变化合入对应订单事件。

调用方不得传入密码、密钥、Cookie、令牌或完整请求体。服务不猜测任意 JSON 字段的敏感程度，也不自动采集 HTTP 数据。数据库操作记录与应用的异常诊断日志相互独立。
