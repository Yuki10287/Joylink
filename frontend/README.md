# JoyLink 前端

JoyLink｜Switch 卡带租赁平台的 Vue 3 前端项目。当前包含游戏目录、认证、租赁车、收货地址、订单、模拟支付、管理员发货和顾客确认收货。页面使用统一导航和页脚，按用途显示对应内容，不再把全部业务面板堆在首页。

## 页面入口

- `#/catalog`：首页与游戏目录，搜索、筛选和卡带详情。
- `#/cart`：租赁车、租期和确认下单。
- `#/orders`：顾客订单、支付、物流与确认收货。
- `#/account`：登录、注册、账户和收货地址。
- `#/admin`：管理员发货管理；角色验证后才显示入口和面板。

使用 Vue Router 的 hash history，兼容原有入口、收藏、刷新及前进后退；顾客页面通过 KeepAlive 保留筛选与表单状态，重新进入时读取最新业务数据。前端入口限制不替代后端权限校验。新增样式包含桌面与窄屏断点，实际浏览器视觉与交互仍需验收。

## Docker 联调

完整页面、API 和 MySQL 使用 [Docker Compose](../deploy/README.md)，浏览器访问 `http://localhost`。前端 Dockerfile 在 Node 24 中执行 `npm ci` 和构建，再由前端容器内的 Nginx 在 `8081` 提供静态产物；`dist-nginx.conf` 只负责静态文件与页面路由回退。独立入口 Nginx 的配置位于 `deploy/test/nginx/default.conf`，负责页面和 `/api/` 分流，浏览器使用同源 Cookie。

## 本地运行

本次重构在 Node.js 24.21.0 中验证。进入 `frontend` 目录后执行：

```bash
npm ci
npm run dev
```

开发服务器默认端口为 `5173`，启动后按终端给出的本地地址访问页面。

开发服务器默认把 `/api` 转发到 `http://localhost:8080`。如后端运行在其他地址，可在启动前设置 `VITE_BACKEND_URL`；部署时可用 `VITE_API_BASE_URL` 指定完整 API 前缀。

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
- `src/api`：各业务 API 及唯一 Axios 实例；统一保留 HTTP 状态、稳定错误码、服务端提示和支付请求号，不自动重试修改请求。
- `src/domain`：与后端一致的 DTO 类型、业务枚举及集中显示映射；JSON 编码保持原值。
- `src/shared`：格式化、错误提示和会话请求生命周期。
- `src/test` 与 API 测试：Vitest 执行请求契约、页面导航、会话失效及交错响应回归测试。

依赖 Vue 3、TypeScript、Vite、Vue Router、Axios、Pinia。`npm run build` 先执行严格 `vue-tsc`，再产出 Vite 静态文件；锁定 TypeScript 5.9 兼容当前 vue-tsc。现有原生表单与按钮样式保留，本轮没有为接入 Element Plus 替换控件。

## 当前认证约定

- 注册和登录表单只提交用户实际输入；注册成功后不自动登录，页面会切换到登录状态。
- 认证请求位于 `src/api/auth.ts`，统一使用 `withCredentials: true`，让浏览器携带服务端的 HttpOnly `JSESSIONID` Cookie。
- 页面只在内存中保存当前用户公开字段（id、email、nickname、role），不把密码或会话标识写入 `localStorage`。
- 表单在提交前检查邮箱、昵称、密码长度和两次密码一致性；服务端错误码以实际响应为准，业务行为按 [SRS 1.0](../docs/requirements/srs.md) 对齐。

## 迁移边界

此次重构保留现有 API、业务取值与演示行为，包括 3/7/14 天租期、模拟支付先读取服务端请求号、手动发送/重试邮件。未把尚未实现的 SRS 流程写成前端假功能；当前后端协议与目标 SRS 的剩余差异仍需后续业务切片处理。Axios 默认支持同源 XSRF Cookie/Header 协作，真实 CSRF 接入随服务端安全入口落实，不虚构现有后端提供的 Token 接口。
