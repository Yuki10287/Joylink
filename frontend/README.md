# JoyLink 前端

JoyLink｜Switch 卡带租赁平台的 Vue 3 前端项目。当前包含游戏目录、认证、租赁车、收货地址、订单、模拟支付、管理员发货和顾客确认收货。页面使用统一导航和页脚，按用途显示对应内容，不再把全部业务面板堆在首页。

## 页面入口

- `#/catalog`：首页与游戏目录，搜索、筛选和卡带详情。
- `#/cart`：租赁车、租期和确认下单。
- `#/orders`：顾客订单、支付、物流与确认收货。
- `#/account`：登录、注册、账户和收货地址。
- `#/admin`：管理员发货管理；角色验证后才显示入口和面板。

使用 Vue Router 的 hash history，兼容原有入口、收藏、刷新及前进后退；顾客页面通过 KeepAlive 保留筛选与表单状态，重新进入时读取最新业务数据。前端入口限制不替代后端权限校验。本次 API 适配沿用既有样式、页面布局及桌面与窄屏断点。

## Docker 联调

完整页面、API 和 MySQL 使用 [Docker Compose](../deploy/README.md)，浏览器访问 `http://localhost`。前端 Dockerfile 在 Node 24 中执行 `npm ci` 和构建，再由前端容器内的 Nginx 在 `8081` 提供静态产物；`dist-nginx.conf` 只负责静态文件与页面路由回退。独立入口 Nginx 的配置位于 `deploy/test/nginx/default.conf`，负责页面和 `/api/` 分流，浏览器使用同源 Cookie。

## 本地运行

本次重构在 Node.js 24.21.0 中验证。进入 `frontend` 目录后执行：

```bash
npm ci
npm run dev
```

开发服务器默认端口为 `5173`，启动后按终端给出的本地地址访问页面。

开发服务器默认把 `/api` 转发到 `http://localhost:8080`。如后端运行在其他地址，可在启动前设置 `VITE_BACKEND_URL`。开发与部署均优先通过同源代理访问后端，保持 `VITE_API_BASE_URL` 为空，使浏览器能够读取 CSRF Cookie 并携带 Session。

## 构建检查

```bash
npm test
npm run typecheck
npm run build
```

构建产物会生成到 `dist`，该目录不会提交到 Git。

## 工程组织

- `src/views/{catalog,account,cart,orders,admin}`：页面与本模块 composable；目录、账户地址、租赁车结算、顾客订单和管理发货分别维护局部状态。
- `src/layouts`：共用视觉外壳及顾客、管理 Layout。两份既有全局 CSS 保持不变，不重新设计页面。
- `src/router`：页面路由与管理员入口校验；服务端仍负责真实权限校验。
- `src/stores`：Pinia 仅维护当前会话与跨页共享的租赁车。私有页面状态按会话变更清空，未完成请求同步取消。
- `src/api`：各业务 API 及唯一 Axios 实例；校验成功外壳并解包 `data`，统一保留 HTTP 状态、错误码、服务端提示、字段校验详情和 `requestId`，不自动重试修改请求。
- `src/domain`：与后端一致的 DTO 类型、业务枚举及集中显示映射；JSON 编码保持原值。
- `src/shared`：格式化、错误提示和会话请求生命周期。
- `src/test` 与 API 测试：Vitest 执行请求契约、页面导航、会话失效及交错响应回归测试。

依赖 Vue 3、TypeScript、Vite、Vue Router、Axios、Pinia。`npm run build` 先执行严格 `vue-tsc`，再产出 Vite 静态文件；锁定 TypeScript 5.9 兼容当前 vue-tsc。现有原生表单与按钮样式保留，本轮没有为接入 Element Plus 替换控件。

## 当前认证约定

- 注册和登录使用用户名；注册邮箱必填，昵称可选，注册成功后不自动登录。
- 认证请求位于 `src/api/auth.ts`，统一使用 `withCredentials: true`，让浏览器携带服务端的 HttpOnly `JSESSIONID` Cookie。
- 写请求缺少有效 CSRF Cookie 时先获取凭据，再由 Axios 发送对应请求头；登录或退出清除 Cookie 后，下一次写请求重新获取。CSRF 拒绝不退出登录、不自动重放请求。
- 页面只在内存中保存当前用户公开资料，不把密码或会话标识写入 `localStorage`。仅会话不可用时清理身份；错误密码与权限不足分别展示服务端错误。
- 表单按当前 DTO 校验用户名、邮箱、昵称及密码；地址使用收件人、11 位联系电话和单个完整地址文本。服务端承担最终校验（AC-76～79、AC-81）。

## 迁移边界

现有页面按后端 Controller/DTO 与生成的 OpenAPI 对接；编号和金额均按字符串消费，分页使用 `list/page/pageSize/total`，时间按北京时间显示。未增加管理目录、运营统计、修改资料或归还等新页面与流程。

- 租期支持 3～30 天整数，保留 3/7/14 天快捷按钮；未选择租期时不伪造金额。下单先保存确认内容，再按相同标识建单；确认标识保留在当前页面 URL，刷新或响应丢失后先读取已有结果（FR-ORD-10/11、AC-58）。
- 支付直接使用订单编号；订单展示使用当前状态、快照和已保存时间，不依赖旧支付请求号或状态历史数组。
- 发货仅提交物流单号。首次邮件由后端提交，前端读取通知；发货请求出现网络或服务端故障时先查询已保存订单，不自动重发。管理员可核实原邮件请求，仅明确失败或取消时显示重试入口（AC-62～65）。
- 公开目录不返回封面、简介或总库存，页面保留原封面占位区和简介占位文字，库存展示实际可租数量。当前地址接口没有默认地址能力，地址选择与维护按现有字段实现。

测试覆盖响应外壳、CSRF 获取、字符串编号、请求字段、会话切换、下单响应丢失后的恢复和发货结果核对。前端测试不替代后端库存、事务和并发验收。
