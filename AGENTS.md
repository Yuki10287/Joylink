# JoyLink — Agent 工作约定

本文件仅规定 AI Agent 在本仓库的**稳定执行规则**。需求与架构细节以对应文档为准；采用 `Intent → Spec → Impl → Verify` 的增量开发方式，不为开始编码而预先制作完整 API/类设计文档。

## 1. 项目与依据

- JoyLink 是单店 Switch 游戏卡带租赁平台；本阶段交付 Web 顾客端和管理端，未来 Android 复用后端业务 API，不提前开发 Android。
- 需求基线：`docs/requirements.md`；正式行为规格：`docs/requirements/srs.md`；验收依据：`docs/requirements/acceptance.md`。
- 已确认架构：`docs/design/system-architecture.md`；数据库及事务方案：`docs/design/database-transactions.md`。执行相关任务前按需阅读对应章节，不必每次通读所有文档。
- 配套事项以 `docs/requirements/open-questions.md` 为准；`docs/archive/` 为历史参考，不得覆盖当前已确认需求。
- 优先级：用户本轮明确指令及已确认变更 → 当前 SRS/验收 → 已确认架构/数据库设计 → 现有实现 → 旧项目参考。遇到相互矛盾的高影响规定，报告具体冲突，不擅自重新定义业务。

## 2. 已确认技术边界

- Web：单个 Vue 3 + TypeScript + Vite 工程；Vue Router、Element Plus、Axios、Pinia；顾客与管理端分 Layout、分路由。Pinia 只放必要共享状态。
- 后端：Java 17、Spring Boot 3.x、Maven、Spring MVC、Spring Security、MyBatis-Plus；复杂 SQL 可手写，API 使用 REST/JSON，Springdoc OpenAPI 以实现生成接口文档。
- 身份验证：Spring Security + Servlet 原生内存 `HttpSession` + Cookie；BCrypt；启用合适的 CSRF 防护。**不照搬手写 Session/JWT 鉴权逻辑**。必须由服务端执行权限、对象归属及业务状态验证。
- 数据与后台任务：MySQL 8.x；首次部署用 SQL 初始化，不引入迁移框架；Spring `@Scheduled` + 数据库持久化期限/任务状态；Spring Mail + SMTP 发送及重试。
- 部署：Nginx + Docker Compose，后端单实例；外部配置管理数据库/SMTP/证书等敏感参数。
- 不主动引入 Redis、JWT/OAuth2、Spring Session、Flyway、消息队列、Quartz、微服务、Kubernetes 或真实支付。若认为确需改变，先说明需求证据与代价并取得确认。

## 3. 业务与模块边界

- 沿用架构文档中的五个业务模块及共用操作记录能力；按已确认的数据归属写入，不跨模块直接修改其他模块管理的表。
- 不擅自增加数据表、订单状态、业务流程或页面。当前数据库方案见 `database-transactions.md`（12 张表，库存使用 `total_stock`/`occupied_stock` 计数；不使用 `stock_hold`、`order_history`）。
- 订单状态、角色、支付/邮件结果、记录类型、错误码等固定业务取值必须使用枚举统一定义。后端实体、DTO、Service 和 Mapper 接口使用对应枚举类型；前端集中定义并引用对应枚举与展示映射，不在各模块散写裸字符串或用零散的 `String` 常量代替枚举。JSON 和数据库使用明确、稳定的编码，SQL 参数绑定、DDL 约束与接口契约保持一致；不得使用枚举 ordinal 作为持久化编码。新增或调整编码时同步校验 DDL 与接口契约。
- 按单向依赖组织后端：Controller 依赖业务 Service 接口，Service 实现封装用例与事务，通过 Mapper 访问持久化；跨模块调用所属模块公开的业务接口，不依赖其实现类或 Mapper。业务层不得反向引用 Controller、Servlet 或 HTTP 异常；接口按实际业务边界设计，不为每个内部辅助类机械增设接口。
- 常规 CRUD 和分页优先使用 MyBatis-Plus，锁定、条件更新和复杂关联查询可保留显式 SQL。跨模块的库存、通知登记与操作记录必须参与同一本地事务；SMTP 等外部 I/O 不得占用数据库锁等待网络响应。
- 订单创建、库存预扣、取消、退款、归还完成等操作遵守同一本地事务、状态前置条件、幂等与并发约束；不要仅依赖前端校验或未受保护的“先查后改”。
- 用户订单只需展示历史订单、当前状态及规定的关键时间；不得凭空增加前端订单状态时间线。发货邮件只承诺文档规定的正常启停恢复范围。

## 4. GenSE 开发流程与验证

- 按可独立验收的**纵向业务切片**推进：先理解对应的 FR/AC → 明确本切片最小 API 与数据行为 → 实现前后端/持久化 → 测试并报告证据。不预生成全部 API/DTO/类设计，也不为文档完整性而增加抽象。
- 小型、可逆的实现细节可自行决定；影响权限、状态、库存、金额、幂等、接口兼容或数据结构时，先核对已确认设计。确需改变需求或架构时，提出差异并取得确认，之后同步相关文档与测试。
- 优先利用 Spring Security、Spring 事务、MyBatis-Plus 等成熟能力；不要自行重写已有框架机制。
- 测试覆盖成功、失败、重复、越权和相关并发情况。涉及真实事务与库存竞争时，单元测试不能代替 MySQL 集成/并发验证。执行可行的测试和构建；无法执行时明确说明，不编造结果。
- 完成任务时报告：修改范围、关键决策、实际运行的验证命令及结果、尚未验证的风险。

## 5. 旧代码参考与多 Agent 协作

- 已有旧版租赁平台代码**仅作可选参考实现**：先逐项核对其功能、依赖和当前 SRS；可复用经过审查的纯业务计算、页面结构、测试思路等，不把旧数据库模型、API、手工鉴权或安全 TODO 当作 JoyLink 规范。
- 若用户提供旧仓库路径，可只读检查；**不在未授权时修改旧仓库、整仓复制、直接覆盖当前实现或混入旧数据/凭据**。复制具体代码前确认许可与依赖兼容，改写或迁入后必须补测试。
- 多 Agent 可用于边界清晰的并行任务；由主 Agent 负责拆分、接口协调、冲突审查及最终验证。并行编辑尽量使用独立 Git worktree/分支，避免多个 Agent 同时改共享配置、数据库结构和契约文件。简单任务不强制多 Agent。
- 未经用户明确授权，不提交、推送、改写 Git 历史或清空持久化数据。任何课程过程与 AI 使用记录都必须真实，不伪造测试或阶段交付证据。
