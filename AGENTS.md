# JoyLink — Agent 工作约定

本文件是仓库级 AI Agent 指令，只规定**稳定边界、信息来源和执行流程**。具体编码规范见 [`docs/reviews/coding-constraints.md`](docs/reviews/coding-constraints.md)。不要把需求规格、数据库字段清单或一次性的实施计划重复复制到这里。

## 1. 项目范围与权威来源

- JoyLink 是**单店 Switch 游戏卡带租赁平台**；本阶段交付 Web 顾客端和管理端。未来 Android 复用后端业务 API，当前不提前实现 Android。
- **业务依据**：`docs/requirements.md`（范围）→ `docs/requirements/srs.md`（正式行为、FR/NFR）→ `docs/requirements/acceptance.md`（AC 验收场景）。具体行为以当前 SRS 和对应验收场景为准。
- **设计依据**：`docs/design/system-architecture.md`（技术栈、模块和依赖）及 `docs/design/database-transactions.md`（12 表目标模型、事务、锁、幂等和后台任务）。配套决策查 `docs/requirements/open-questions.md`。
- **编码依据**：`docs/reviews/coding-constraints.md`。`docs/reviews/legacy-code-assessment.md` 和 `docs/verification/` 是特定时间点的现状/验证记录，不能证明后续代码已完成新设计；`docs/archive/` 仅供追溯。
- 当前代码可能仍保留**旧 16 表模型、邮箱登录、固定租期、支付时扣库存等旧行为**。这些是待核对的实现现状，**不是新需求的权威来源**。不能把旧代码通过的测试当成 12 表目标模型已经验收。
- 本轮用户明确授权及其已确认变更优先；其他情况下以 SRS/验收定义业务行为，以已确认设计约束实现。发现它们之间或与现有代码之间存在**影响权限、状态、金额、库存、接口或数据结构**的冲突，说明具体差异，不能自行更改既定业务规则。

**按任务选择性阅读**：认证读 SRS 账户条款与安全架构；订单/库存读数据库事务与相应 AC；邮件读发货通知及重试章节；前端读对应页面与接口约定。无需每次通读所有文档。

## 2. 不擅自改变的架构边界

- 前端：一个 Vue 3 + TypeScript + Vite 工程，Vue Router、Element Plus、Axios、Pinia；顾客端与管理端采用独立 Layout、路由和业务视图。
- 后端：Java 17、Spring Boot 3.x、Spring MVC、Maven、Spring Security、MyBatis-Plus；REST/JSON API 及 Springdoc OpenAPI。使用成熟框架能力，复杂 SQL 按实际需要保留。
- 认证：Spring Security + Servlet 原生内存 `HttpSession`/Cookie + BCrypt + CSRF 防护；权限、对象归属和状态条件在服务端校验。**不得照搬旧版手工 Session/JWT 逻辑作为目标安全方案。**
- 数据：MySQL 8.x，目标为设计文档中的**12 张表**；库存使用 `game.total_stock` / `game.occupied_stock`。不自行增加 `stock_hold`、独立 `order_history` 等表，也不未经确认改动模型。
- 后台任务：Spring `@Scheduled` 与 MySQL 持久化的期限/任务状态；发货确认由 Spring Mail/SMTP 发送并按规定重试。SMTP 调用在数据库事务之外。
- 部署：单实例 Spring Boot、Nginx、Docker Compose、MySQL 持久化卷；密钥走环境或受保护的外部配置。不要主动引入 Redis、JWT/OAuth2、Spring Session、Flyway、消息队列、Quartz、微服务、Kubernetes/K3s 或真实支付。
- 以上是本版范围约束，不否认未来技术升级；任何高影响替换先列明收益、代价与迁移影响，取得明确确认后再修改。

## 3. 模块和责任边界

- 按架构文档保持五个业务模块：**账户与资料、目录与库存、租赁订单、发货通知、运营查询**；另有共用操作记录能力。
- 订单模块协调跨模块事务与状态机；库存计数由目录模块维护；通知状态和发送记录由发货通知模块维护；共用操作记录负责追加日志。跨模块通过**公开业务 Service 接口**协作，不直接写其他模块的 Mapper/表。
- Controller 负责 HTTP 边界，Service 负责业务规则和事务，Mapper 负责持久化；定时任务只触发所属业务能力，不复制状态机规则。依赖应保持单向，业务层不反向依赖 Web 层。
- 状态、角色、结果、错误码等有限业务取值须全链路采用类型化枚举；普通 CRUD/分页优先真正使用 MyBatis-Plus；Lombok/record 用于消除等价样板。实施细则见编码约束。
- 不擅自增加订单状态、业务流程、页面或 API。订单历史通过当前状态、关键时间和快照展示；不凭空新增前端订单时间线。发货邮件恢复能力只承诺详细设计明确的边界。

## 4. 默认工作流：Intent → Spec → Impl → Verify

1. **Intent**：确认本次任务、允许修改的范围；查看相关文件、已有测试、Git 工作区状态。用户评价或讨论问题，不等于授权顺带重构、改视觉或增加功能。
2. **Spec**：定位相应 FR/AC 和设计条款，指出旧实现与目标行为的差异；明确本次**最小可验收纵向切片**，只设计必要的 API、类型和持久化变更。不为未来功能预造完整层级或大量文档。
3. **Impl**：实现业务、接口、数据及必要前端变更；遵守 [`coding-constraints.md`](docs/reviews/coding-constraints.md)。小型可逆细节自行处理；影响数据模型、权限、金额、库存、状态或对外契约的未约定变更先取得确认。
4. **Verify**：执行与改动对应的测试、构建及静态检查。涉及 MySQL 锁、事务回滚、并发库存和幂等时，必须以**真实 MySQL 集成/并发测试**核对，不能只依赖 Mock；不能把旧规则测试等同于新规则验收。
5. **Report**：说明改动文件与实际行为、对应 FR/AC、运行过的命令及结果、未验证的边界和 Git 操作。没有执行的检查不得写成通过。

变更正式业务或架构时，在取得确认后同步更新**直接受影响**的规格、设计和测试；不为微小内部重构泛化修改所有文档。

## 5. 旧代码、并行协作与 Git 安全

- 旧实现是**可选择性复用的参考**，不是当前规范。迁入代码前核对其规则、依赖、权限和数据契约；可以借用经验证的计算、测试与 UI 组织，但不得不经审查整仓覆盖、照搬旧 SQL/手工鉴权或混入凭据。
- 未获授权只读检查旧仓库，不修改旧仓库或联调/生产数据库；不得删除卷、清空持久化数据、强制推送或重写历史。代码整合与 Git 合并提交是两回事，依本轮授权分别处理。
- 简单任务无需多 Agent；并行任务按独立文件/模块拆分，必要时使用独立分支或 worktree。主 Agent 负责接口协调、整合、代码审查与最终验证，避免并行修改共享契约、SQL 初始化和部署配置。
- **未经明确授权不 `commit`/`push`。** 获得提交授权后按既有协作要求同步推送，除非用户指定只做本地提交；提交信息用“类型前缀 + 中文说明”（如 `refactor: 统一订单状态枚举`）。WSL 文件系统中的仓库使用 WSL Git，Windows 仓库使用 Windows Git。
- 课程阶段提交、AI 使用说明、测试与部署截图必须反映真实过程；不伪造提交历史、验证结果或交付证据。
