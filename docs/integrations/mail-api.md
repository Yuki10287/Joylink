# 邮件 HTTP API 接入指南

本文整理用户提供的 `邮件API接入.zip` 中的协议与 JoyLink 配置方式。业务行为依据 [SRS 的发货通知要求](../requirements/srs.md#36-发货与邮件)和[数据库设计 §6.3](../design/database-transactions.md#63-邮件提交查询与结果保存)，JoyLink 自身的管理接口由 Springdoc 生成，不在此维护接口清单。

## 1. 接入资料与配置

接入包中的 `config.json` 含独立 API 密钥，只作为部署凭据来源，不复制进仓库、前端、测试数据或构建产物。包内 Python、Node.js 示例用于理解平台协议，JoyLink 通过 Spring `RestClient` 调用，不引入这些脚本作为另一套发送实现。

| 配置 | 环境变量 | 默认值与含义 |
| --- | --- | --- |
| `joylink.mail.api-base` | `JOYLINK_MAIL_API_BASE` | 空；平台 API 根地址，包含 `/api`。接入包给出的地址为 `https://64.83.38.3:18443/api`。 |
| `joylink.mail.api-key` | `JOYLINK_MAIL_API_KEY` | 空；仅在后端使用的 Bearer 凭据。 |
| `joylink.mail.connect-timeout` | Spring Boot 外部配置 | `3s`；连接超时。 |
| `joylink.mail.read-timeout` | Spring Boot 外部配置 | `10s`；等待响应的超时。 |

本地私有配置可放在 `backend/src/main/resources/application-local.yml`，其中邮件部分为：

```yaml
joylink:
  mail:
    api-base: ""
    api-key: ""
    connect-timeout: 3s
    read-timeout: 10s
```

需要真实接入时再通过受保护的外部配置填入平台地址和密钥。该本地文件受 Git 忽略，并从 JAR 和 Docker 构建上下文排除；部署环境使用 `JOYLINK_MAIL_API_BASE`、`JOYLINK_MAIL_API_KEY`，环境模板保留空值。不要把原始接入包或 `config.json` 放进应用资源目录。

地址和密钥均可留空，应用仍可启动。发货事务先保存订单、固定邮件内容和 `PENDING` 请求；未配置邮件服务时，对外提示 `SERVICE_UNAVAILABLE`，已提交的发货结果保留。管理员配置完成后读取原通知并核实原请求，不另建通知或修改首次发货时间。

真实平台通过 HTTPS 访问，保留默认 TLS 证书与主机名校验。证书或连接问题应修正地址、证书或受信任配置，不使用关闭验证的客户端或跳过校验参数。平台固定发件地址与显示名称，JoyLink 不配置 SMTP 主机、邮箱密码或自定义发件人。

## 2. 平台调用契约

下面路径均相对于 `api-base`，只描述第三方协议。

### 提交邮件

平台接收 `POST /mail/send`，请求头为：

```text
Authorization: Bearer <后端私有密钥>
Idempotency-Key: <已持久化的 request_key>
Content-Type: application/json
```

JoyLink 发送单个收件人的纯文本邮件，使用固定的 `to`、`subject`、`text`。平台虽支持 `html`、`reply_to`，本项目不需要这些字段，也不使用附件、抄送或密送。

`Idempotency-Key` 长度为 8～100 个字符，允许字母、数字及 `. _ : / -`。JoyLink 使用保存到 `mail_attempt.request_key` 的标准 UUID 文本。首次发货保存邮箱、主题、正文及请求标识；核实原请求时沿用全部原值，不读取顾客后来修改的邮箱。

平台正常受理返回 HTTP 202，响应含 `id` 和 `status`。`id` 保存为 `platform_message_id`，按不透明字符串处理；它不是 JoyLink 的尝试编号，也不是平台响应可能包含的 `provider_id`。接入包没有定义平台结果时间的字段名或格式，不猜测字段或用创建时间代替结果时间；JoyLink 按实际过程记录调用开始和结束时间。

相同请求标识和内容复用平台原邮件结果；同标识搭配不同内容返回 `409 idempotency_conflict`。提交超时或结果不明时不能换新标识重发。接入包未说明幂等标识保留期限，也未保证最终投递严格只发生一次，不自行推定过期后可另发。

### 核实邮件

有平台 `id` 时使用 `GET /mail/messages/{id}`，携带相同的 Bearer 凭据；`id` 按单个路径段编码。没有平台标识且本地为 `PENDING/UNKNOWN` 时，管理员可用原 `request_key` 和原内容再次提交以核实，不新增本地发送请求。

| 平台状态 | JoyLink 状态 | 含义与操作边界 |
| --- | --- | --- |
| `queued` | `QUEUED` | 平台处理中；不能创建新的发送请求。 |
| `submitted` | `SUBMITTED` | 发送服务已接收，结束重发；不表示邮件已到达收件箱。 |
| `failed` | `FAILED` | 明确失败；管理员可针对这条失败请求手动重试。 |
| `cancelled` | `CANCELLED` | 平台已取消；管理员可针对这条请求手动重试。 |
| `unknown` | `UNKNOWN` | 结果待核实；保留原标识，必要时由平台核查，不能换标识另发。 |

`PENDING` 是 JoyLink 登记后尚未取得结果的本地状态，不是平台返回值。查询失败或核实原请求时再次提交被拒绝，只记录本次核实失败，保留原邮件状态，不能据此判定原发送失败。

## 3. 管理员操作、限额与错误

首次合法发货提交一次邮件，后续只有管理员可核实或手动重试。手动重试仅允许针对最新的 `FAILED/CANCELLED` 请求，登记新请求标识后提交一次。重复针对旧失败请求的操作返回其已登记的下一条请求，不重复新增或发送。`PENDING/QUEUED/SUBMITTED/UNKNOWN` 均不能以“重试”创建新请求。

JoyLink 不设邮件自动重发、后台状态轮询、重试间隔或邮件调度线程。平台受理后的内部发送及临时故障处理由平台负责。外部提交、查询都在数据库事务之外，结果与操作记录通过短事务保存；邮件失败不改变已提交的订单、库存或期限。

接入包列出的额度为每日 20 封、每月 200 封、每分钟 5 封，按香港时间统计。这是接入资料中的限额，**不是实时余额或可用性验证**。按资料说明，受理即占用额度，之后失败或取消也计入；同请求标识重试不重复扣额度。平台还提供 `GET /mail/account` 查询额度，但 JoyLink 不增加额度轮询或统计功能，本地测试也不调用该接口。

| 平台结果 | JoyLink 处理 |
| --- | --- |
| 首次提交明确未受理：401、参数错误、429 限流或额度耗尽等 | 保存 `FAILED` 和受控原因，等待管理员解决问题后手动重试，不自动等待后补发。 |
| 超时、连接中断、无有效结果、409 幂等冲突 | 保存或保留 `UNKNOWN`，沿用原标识核实，不生成新请求绕过冲突。 |
| 503 `mail_unavailable` | 接入资料未明确是否已受理，按结果待核实处理。 |
| 查询失败，或核实原请求时遭到认证、限流等拒绝 | 返回 `MAIL_VERIFICATION_FAILED`，保留原邮件状态。 |
| 当前状态不允许新请求重试 | 返回 `MAIL_STATE_CONFLICT`。 |

日志和公开错误只保留受控原因，不复制密钥、完整邮件内容、原始第三方错误响应或认证头。平台 HTTP 错误与 JoyLink 对外错误码是不同层次，统一响应规则见[公共响应与异常规范](../design/response-and-error-contract.md)。

## 4. 本地测试与人工验收

本地和自动化测试只使用回环地址上的可控 HTTP 测试服务及虚假凭据，模拟请求内容、认证头、幂等键、状态、拒绝、超时和断连。测试中的 MySQL 为一次性隔离容器；测试配置不导入私有 `application-local.yml`。

不调用真实平台的发送、状态或额度接口，也不运行接入包脚本进行探测。验证重点是：同次请求不新增邮件、冻结内容保持不变、失败不自动重发、未知结果不能换标识发送、外部等待不占用数据库事务，以及结果更新和日志一起提交。具体运行命令及实际测试记录见[后端说明](../../backend/README.md)。

真实投递验收另行明确授权后执行，并单独记录调用次数、实际平台结果与收件情况；本地模拟通过不等于真实投递成功。
