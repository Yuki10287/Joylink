# JoyLink 前端

JoyLink｜Switch 卡带租赁平台的 Vue 3 前端项目。当前包含一个只读游戏目录切片和最小顾客认证切片：页面通过 `GET /api/catalog/games` 查询公开目录，并通过 `/api/auth/register`、`/api/auth/login`、`/api/auth/me`、`/api/auth/logout` 管理顾客会话；不写入假账户，也不填充演示数据。

## Docker 联调

完整页面、API 和 MySQL 使用 [Docker Compose](../deploy/README.md)，浏览器访问 `http://localhost`。前端 Dockerfile 在 Node 24 中执行 `npm ci` 和构建，再由前端容器内的 Nginx 在 `8081` 提供静态产物；`dist-nginx.conf` 只负责静态文件与页面路由回退。独立入口 Nginx 的配置位于 `deploy/test/nginx/default.conf`，负责页面和 `/api/` 分流，浏览器使用同源 Cookie。

## 本地运行

本项目已在 Node.js `24.19.0` 与 npm `11.17.0` 下验证。进入 `frontend` 目录后执行：

```bash
npm ci
npm run dev
```

开发服务器默认端口为 `5173`，启动后按终端给出的本地地址访问页面。

开发服务器默认把 `/api` 转发到 `http://localhost:8080`。如后端运行在其他地址，可在启动前设置 `VITE_BACKEND_URL`；部署时可用 `VITE_API_BASE_URL` 指定完整 API 前缀。

## 构建检查

```bash
npm run build
```

构建产物会生成到 `dist`，该目录不会提交到 Git。

## 当前依赖

- Vue 3
- Vite

当前只使用浏览器原生 `fetch`，暂不引入 Vue Router、Element Plus 或 Axios。

## 当前认证约定

- 注册和登录表单只提交用户实际输入；注册成功后不自动登录，页面会切换到登录状态。
- 认证请求位于 `src/api/auth.js`，统一使用 `credentials: 'include'`，让浏览器携带服务端的 HttpOnly `JSESSIONID` Cookie。
- 页面只在内存中保存当前用户公开字段（id、email、nickname、role），不把密码或会话标识写入 `localStorage`。
- 表单在提交前检查邮箱、昵称、密码长度和两次密码一致性；服务端错误码以实际响应为准，业务行为按 [SRS 1.0](../docs/requirements/srs.md) 对齐。
