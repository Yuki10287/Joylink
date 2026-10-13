# JoyLink 支付宝电脑网站支付沙箱原型

> 历史资料，仅供讨论与追溯；开发与验收以 [SRS 1.0](../../requirements/srs.md) 为准。原位置：prototype/alipay-sandbox/README.md。

这是一个**独立原型**，不接入 JoyLink 的 Spring Boot、MySQL、Session 或现有模拟支付接口。它只用一个小型 Python HTTP 服务和 `runtime/` 下的本地 JSON/JSONL 文件，验证未来支付接入的边界：

`创建订单 → 支付宝 PC 收银台 → 同步返回（只展示） → 服务端异步通知验签/金额校验/幂等 → 主动查询 → 部分退款 → 退款查询`

## 1. 网关与环境

| 用途 | 地址 | 说明 |
| --- | --- | --- |
| 当前沙箱默认值 | `https://openapi-sandbox.dl.alipaydev.com/gateway.do` | 新沙箱网关；先以控制台显示值为准 |
| 旧沙箱地址 | `https://openapi.alipaydev.com/gateway.do` | 老文档仍会出现；不要与新沙箱 APPID/密钥混用 |
| 正式环境 | `https://openapi.alipay.com/gateway.do` | 本原型不用于真实资金 |

电脑网站支付的 v2 页面接口是 `alipay.trade.page.pay`；查询使用 `alipay.trade.query`，退款使用 `alipay.trade.refund`，退款查询使用 `alipay.trade.fastpay.refund.query`。支付宝官方 SDK 仓库同时区分 v2 和 v3：v2 使用网关表单协议，v3 是 REST/OpenAPI 协议；这个原型选择 v2，是因为电脑网站收银台页面跳转和上述旧式接口属于同一条演示链路。

## 2. 运行

```bash
cd prototype/alipay-sandbox
python3 -m venv .venv
. .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
# 按下面的配置清单填写环境变量；不要把 .env 或私钥提交到 Git
set -a; . ./.env; set +a
python3 app.py
```

浏览器打开 `http://127.0.0.1:8765/`。如果没有真实沙箱配置，首页仍可打开，但下单会明确显示缺失项；不会伪造支付成功。

离线验签、金额校验、错误通知和重复通知测试：

```bash
python3 -m unittest -v
```

## 3. 沙箱配置清单

从支付宝开放平台的开发者中心/沙箱环境取得：

1. 沙箱 `APP_ID`。
2. 应用 RSA2(SHA256) 私钥（服务器保存；不能发到聊天、不能进 Git）。
3. 上传应用公钥后，平台显示的**支付宝公钥**（用于验签；不要误填应用公钥）。
4. 沙箱卖家/商家测试账号与沙箱买家测试账号。电脑网站收银台可以按平台提供的方式登录或使用沙箱钱包完成付款；买家和卖家账号不是项目登录账号。
5. `notify_url`：支付宝服务器能访问的稳定 HTTPS URL，例如 `https://demo.example.com/alipay/notify`。该路径不能要求 JoyLink Session、登录或 CSRF；收到并通过校验后必须只返回 `success`。
6. `return_url`：浏览器同步跳转地址。本原型默认本机地址；同步返回只用于展示，不能作为支付成功依据。

建议用文件路径提供 PEM 密钥（`ALIPAY_APP_PRIVATE_KEY_PATH`、`ALIPAY_PUBLIC_KEY_PATH`），或由服务器密钥管理注入环境变量。日志只记录订单号、状态和错误分类，不记录私钥、完整签名或买家密码。

## 4. 服务端要求

真正完成第 1～4 步至少需要一台能被支付宝访问的服务器或反向代理：

- Linux x86_64/arm64 均可，Python 3.11+，出站 HTTPS，系统时间同步；本机当前已有 Python 3.14、`cryptography` 和 `requests`。
- 一个公网 DNS 名称和有效 HTTPS 证书；或者在演示期间使用受控的 HTTPS 隧道，把 `/alipay/notify` 转发到本机 8765 端口。隧道 URL 变化时必须同步修改沙箱下单的 `notify_url`。
- 允许支付宝 POST 到回调路径，不做登录拦截，不丢弃 `application/x-www-form-urlencoded` 字段，并把原始回调留在受限日志/事件文件中用于排障。
- 服务器不需要访问 JoyLink 数据库，因为这个原型只存本地演示订单；未来接入时才需要明确订单表、支付记录、退款记录、幂等键和事务边界。

不需要把支付宝账号密码交给我。请在服务器上登录开放平台完成密钥/测试账号获取，并通过受限环境变量或私钥文件配置；若需要我代为操作浏览器，应在你自己的已登录浏览器会话中完成，不要在聊天中粘贴密码或私钥。

## 5. 闭环证据与故障记录

每次演示应保存以下非敏感信息：

| 阶段 | 记录 |
| --- | --- |
| 环境 | 网关 URL、APPID 后 4 位、原型提交 SHA、服务器公网 URL、时区/时间 |
| 登录 | 使用“开放平台开发者账号 + 沙箱卖家/买家账号/沙箱钱包”；不记录密码 |
| 支付 | `out_trade_no`、金额、创建时间、支付宝 `trade_no`（可脱敏）、同步返回时间 |
| 通知 | `notify_id`（可脱敏）、验签结果、`app_id/out_trade_no/total_amount/seller_id` 校验结果、第一次/重复通知结果 |
| 查询 | `alipay.trade.query` 的响应 code、trade_status、total_amount、是否与本地订单一致 |
| 退款 | `out_request_no`、退款金额、`alipay.trade.refund` 的 `fund_change`/code、退款查询结果 |
| 故障 | UTC/本地时间、网关、HTTP 状态、支付宝 code/sub_code、是否重试、处理结果 |

推荐故障用例：错误支付宝公钥、篡改签名、金额不一致、错误 APPID、未知订单、重复同一 `notify_id`、回调返回非 `success` 后观察重试、查询网络超时、部分退款金额超过已支付金额。任何校验失败都不应推进本地订单状态。

本机检查记录（2026-10-12，WSL）：新沙箱网关的 HTTPS HEAD 请求返回 HTTP 200；旧沙箱地址在 TLS 校验阶段返回证书过期（curl code 60），因此本原型默认新地址。这是当前网络观察，不替代沙箱控制台显示值。

## 6. 文档依据

- [支付宝沙箱环境使用说明](https://developer.alibaba.com/docs/doc.htm?articleId=105311&docType=1&treeId=292)：沙箱 APPID、RSA2 密钥、测试买家/卖家账号和沙箱与生产隔离边界。
- [电脑网站支付快速接入](https://developer.alibaba.com/docs/doc.htm?articleId=105899&docType=1&treeId=193)：`alipay.trade.page.pay`、同步返回、异步通知、主动查询和退款链路。
- [电脑网站支付结果异步通知](https://developer.alibaba.com/docs/doc.htm?articleId=105902&docType=1&treeId=193)：`notify_url`、`TRADE_SUCCESS`、验签前后的 `app_id/out_trade_no/total_amount/seller_id` 校验和重复通知处理。
- [电脑网站支付 API 列表](https://developer.alibaba.com/docs/doc.htm?articleId=105900&docType=1&treeId=270)：查询、退款、退款查询接口名称。
- [支付宝当前沙箱接入页面示例](https://aipay.alipay.com/wallet-guide)：当前页面示例使用新沙箱网关；若你的沙箱控制台显示不同地址，以控制台为准。
- [支付宝官方 Java SDK](https://github.com/alipay/alipay-sdk-java-all)：v2（表单网关）与 v3（REST/OpenAPI）协议的区分；未来正式接入应优先使用官方 SDK，而不是长期维护本原型的手工签名代码。
