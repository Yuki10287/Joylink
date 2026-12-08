# 操作记录服务

**版本：** 1.3 · **更新日期：** 2026-12-08

`shared.audit.OperationLogService.append(OperationLogEntry)` 是模块内部协作接口，对应 FR-LOG-01/02、NFR-AUD-01，以及[数据库设计](database-transactions.md)中的 `operation_log`。业务模块通过该接口追加记录，不直接使用日志 Mapper。

## 事务与字段

追加记录必须已有事务。服务通过 Spring 的 `MANDATORY` 传播加入调用方事务，无事务调用直接失败。成功日志和业务写入一起提交或回滚；订单事务失败后的拒绝或失败记录，由订单服务另开短事务调用本接口。追加接口不异步写入、不另起事务、不吞掉异常或重试。

调用方传入以下内容：

| 字段 | 含义与来源 |
| --- | --- |
| `actorKind` / `actorId` | 操作者类型及账户编号。顾客、管理员必须有编号；系统、匿名操作不传编号。 |
| `source` | 请求或调度任务。 |
| `action` | 业务操作枚举。 |
| `entityType` / `entityId` | 操作对象类型及编号；记录不随对象删除而删除。 |
| `result` | 实际操作结果枚举。 |
| `detail` | 该操作需要的 JSON 对象，可为空；由调用业务服务选择字段。 |
| `occurredAt` | 业务生效时间；订单期限事件由订单模块按其时间规则提供。 |

记录编号和 `recordedAt` 由数据库生成。服务使用 Jakarta Validation 校验必填项和编号，检查操作者与编号匹配、详情为对象；已约定的 `ORDER_STATE_CHANGED` 要求订单编号、成功结果和 `from_status`、`to_status`、`reason`，实际状态迁移是否合法仍由订单服务负责。数据库继续执行已有 FK 和 CHECK 约束。

## 操作范围与隐私

邮件记录规则依据 DEC-040 与数据库设计 §2.5/6.3。

- 地址新增、修改、删除：`ADDRESS_CREATED`、`ADDRESS_UPDATED`、`ADDRESS_DELETED`。只记录操作者、地址编号、动作、结果和时间，不复制收件人、电话及完整地址。
- 分类新增、修改、删除：`CATEGORY_CREATED`、`CATEGORY_UPDATED`、`CATEGORY_DELETED`。
- 游戏新增、修改、总库存调整：`GAME_CREATED`、`GAME_UPDATED`、`GAME_STOCK_CHANGED`。总库存调整记录目标总量和当时占用量。
- 订单创建、支付、取消、发货、收货、提交归还及完成的实际迁移：`ORDER_STATE_CHANGED`，包含原状态、新状态、原因及适用的库存、支付和退款信息。回滚后的尝试使用 `ORDER_CREATE/ORDER_PAY/ORDER_CANCEL/ORDER_SHIP/ORDER_RECEIVE/ORDER_RETURN/ORDER_COMPLETE` 配合 `REJECTED/FAILED`，只记录受控错误码。
- 邮件 API 提交与查询：分别用 `SHIPMENT_MAIL_ATTEMPT`、`SHIPMENT_MAIL_QUERY` 记录实际调用，关联通知和 `mail_attempt` 编号，包含开始/结束时间、实际返回状态及受控失败原因。成功取得平台邮件状态记操作 `SUCCESS`，邮件状态另行记录，不能把 `queued` 或查询成功写成邮件已送达。提交被明确拒绝记 `REJECTED`，通信或查询失败记 `FAILED`；查询及原请求核实失败不能据此把邮件改成失败。结果更新与日志同事务保存。实际重复调用照实记录，但不新增发送请求，不记录平台内部重试。
- 管理员手动重试：仅在新发送请求登记成功时追加 `SHIPMENT_MAIL_RETRY`，关联原失败请求和新请求编号；`SUCCESS` 表示登记成功，不表示邮件发送完成。重复旧请求只返回原记录，不重复追加。邮件历史仅追加，不复制邮箱、正文、API 密钥或原始错误响应。

自动收货事件的 `occurredAt` 使用首次发货加 72 小时的原生效时间，`recordedAt` 仍为实际入库时间；用户请求触发已到期收货时，操作者记为系统，来源保留为请求。

新动作随实际业务加入所属枚举，不预建全部未来操作。业务成功才追加成功记录；订单状态不变的幂等重放不追加成功迁移记录。库存预占和释放由订单事务协调，库存变化合入对应订单事件。

调用方不得传入密码、密钥、Cookie、令牌或完整请求体。服务不猜测任意 JSON 字段的敏感程度，也不自动采集 HTTP 数据。数据库操作记录与应用的异常诊断日志相互独立。

## 管理员查询

运营入口通过 `OperationLogService.list(OperationLogQuery)` 分页读取记录，Service 校验管理员角色。查询可按动作、对象类型、对象编号和结果筛选，按记录编号倒序返回；详情沿用业务方保存的受控内容。该能力使用只读事务，不提供修改或删除记录的入口。

客户浏览使用 GAME_VIEWED、CUSTOMER 操作者和 GAME 对象，保存服务端的游戏名称和封面快照；客户资料修改使用 CUSTOMER_PROFILE_UPDATED、ADMIN 操作者和 ACCOUNT 对象，仅记录修改字段名。管理端运营入口决定默认排除浏览，显式选择 GAME_VIEWED 时可查询；共用 list 默认查询全部事件，不写死浏览特例。运营模块 CustomerVisitService 用 OperationLogScope 的通用操作者、时间区间、排除事件与排序条件读取浏览，先通过账户公开 Service 验证目标为顾客。GameVisitDetail 在运营模块集中序列化和解析事件字段，缺失必填字段显式报错。两类记录均只追加，资料修改与其日志在同一事务提交。
