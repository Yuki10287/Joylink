# JoyLink 前端

**版本：** 1.22 · **更新日期：** 2026-12-07

Vue 3 + TypeScript + Vite 工程，使用 Vue Router、Element Plus、Axios 和 Pinia。顾客端与管理端采用独立布局和路由，共享认证、请求、业务类型和主题。

业务行为见 [SRS](../docs/requirements/srs.md)，界面风格与交互原则见[界面设计约定](../DESIGN.md)。

## 页面入口

页面使用 hash 路由，公开目录无需登录。受限页面由路由守卫检查会话和角色，实际权限与数据归属由后端校验。

| 路径 | 用途 |
| --- | --- |
| `#/` | 首页、租赁说明和卡带预览。 |
| `#/catalog`、`#/catalog/:gameId` | 目录搜索筛选和卡带详情。 |
| `#/login`、`#/register` | 登录与注册。 |
| `#/account` | 顾客资料、密码及收货地址。 |
| `#/cart` | 租赁车、租期和确认下单。 |
| `#/orders` | 顾客订单及对应操作。 |
| `#/admin/password` | 管理员修改本人密码。 |
| `#/admin/customers`、`#/admin/customers/:customerId` | 客户搜索、昵称邮箱编辑、租赁和浏览记录；返回保留页签及筛选。 |
| `#/admin/orders` | 管理员订单履约、发货与邮件结果核实。 |
| `#/admin/catalog`、`#/admin/categories` | 游戏、封面、库存及分类管理。 |
| `#/admin/statistics`、`#/admin/logs` | 运营统计与操作记录。 |

`#/admin` 进入管理员订单页。访客访问受限页面时进入登录页，登录后返回可访问的站内目的地。顾客与管理员各自进入对应布局。

## 本地运行

使用 Node.js 24，在 `frontend` 目录执行：

```bash
npm ci
npm run dev
```

开发服务器默认端口为 `5173`，将 `/api` 请求转发到 `http://localhost:8080`。后端地址不同时，通过 `VITE_BACKEND_URL` 覆盖。

开发和部署使用同源代理，保持 `VITE_API_BASE_URL` 为空；浏览器通过 Cookie 携带 Session，并配合 CSRF 请求头。封面直接使用后端返回的 `/api/media/covers/...` 地址。

## 构建检查

```bash
npm test
npm run typecheck
npm run build
```

`npm run build` 执行 TypeScript 检查并生成 `dist`，构建产物不提交 Git。Vitest 使用模拟接口覆盖请求契约、路由、表单、会话失效和交错响应；库存、事务及并发行为由后端集成测试核对。

## 工程组织

| 位置 | 职责 |
| --- | --- |
| `src/views` | 首页、认证、目录、账户、租赁车、订单与管理页面。 |
| `src/layouts` | 顾客、管理和认证布局。 |
| `src/router` | 两端路由装配、会话与角色入口控制。 |
| `src/stores` | 当前会话及跨页共享的租赁车状态。 |
| `src/api` | 业务 API、统一 Axios 实例、CSRF 与错误处理。 |
| `src/domain` | DTO 类型、业务枚举和显示映射。 |
| `src/components` | 订单详情、页内操作区等共享组件。 |
| `src/shared` | 格式化、提示及请求生命周期。 |
| `src/test` | 页面与请求测试。 |

页面私有状态就近维护；会话变化时清理私有缓存并取消未完成请求。业务 API 使用统一请求层，不自动重试修改请求。响应格式见[公共响应规范](../docs/design/response-and-error-contract.md)。

## Docker 联调

完整环境的构建、代理和启动步骤见[部署说明](../deploy/README.md#完整联调环境)。

客户浏览只在已登录顾客成功进入独立游戏详情后记录；首页预览、目录加载及组件重绘不计入。浏览失败不会阻止详情和租赁，也不自动重试。后台订单支持 orderId 查询参数直接打开详情，客户记录与订单可相互导航。
