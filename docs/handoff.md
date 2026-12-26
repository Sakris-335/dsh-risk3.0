# DSH 插件安装组合风险检测系统 — 开发交接

更新时间：2026-12-26 20:10（Asia/Shanghai）

## 仓库与协作方式

- 仓库：https://github.com/Sakris-335/dsh-risk3.0 ，分支 `main`
- 规格书：`docs/system-spec-v2.0.md`
- GPT 提供逐文件完整代码；本机负责写入、Maven 编译与测试、提交推送、回传真实结果。
- 每批完成后必须提交并推送；不得提交真实数据库口令、`application.properties`、`target/`、`.idea/`、日志等。
- GPT 读取代码请直接用仓库 URL + 分支/commit + 文件路径，不再反复粘贴源码。

## 当前状态

- 最新测试基线：**443 项全部通过（Failures 0 / Errors 0 / Skipped 0, BUILD SUCCESS）**
- 最近已推送提交：
  - `30f0f9bf`：交接与进度记录（docs/handoff.md、docs/dev-progress.md）
  - `93648b2`：审核 Controller 与 MySQL 集成测试（ReviewControllerIntegrationTest、MySqlReviewTaskIntegrationTest）
  - `e619c64`：统一审核任务闭环（ReviewTask 等，ReviewTaskServiceTest）
  - `b14bcd0`：加入规格书 `docs/system-spec-v2.0.md`
  - `b67f1ae`：第十一批 Publisher API 与测试（413 项基线）
- 运行环境：JDK 22.0.2、Spring Boot 4.2.1（Jackson 3，包名 `tools.jackson`）、Spring Security + jjwt 0.13.0、MySQL 9.1、JUnit 5、Lombok。
- 测试命令：
  - `$env:MAVEN_OPTS='-Xmx256m'`
  - `mvn -o -B -DargLine="-Xmx320m -XX:+UseSerialGC" test`

## 已完成模块

- SemVer 解析/规范化/版本区间模型、CSP 求解、MUS 提取。
- 全部 JPA 实体/枚举/Repository、MySQL 集成测试（持久化、检查记录、组合检查、真实场景、历史查询、发布者、审核任务）。
- 认证与权限：JWT 登录、BCrypt、SecurityConfig、401/403。
- 组合检查 API、统一 ApiResponse、GlobalExceptionHandler。
- 检测历史分页/详情/数据库层用户隔离（PUBLISHER 仅自己，ADMIN 全部）。
- 发布者提交 API：PublisherService/PublisherController（插件、版本、声明、依赖、关系，归属校验）。
- 统一审核任务闭环：ReviewTask（target_type/source）、ReviewTaskService、ReviewController、发布者提交审核与管理员列表/详情/审批/驳回/关系撤销。

## 当前审核模型约定

- 规格书审核对象 `target_type`：PLUGIN / CLAIM / MANUAL_RELATION / CONSTRAINT_CONFLICT。
- 审核任务状态：PENDING / APPROVED / REJECTED / INSUFFICIENT。
- 本批未新增 PluginVersion/PluginDependency 审核字段；方案 B 保持现有版本/依赖状态模型。
- 发布者提交仅允许本人插件/声明/关系；资源缺失或非本人→404，非 PUBLISHER→403，非法状态→400。
- 审批与领域状态同步在同一事务：Plugin DRAFT→PENDING→PUBLISHED/REJECTED；Claim/Relation 通过既有 Service 审核/撤销。
- CONSTRAINT_CONFLICT、audit_log 尚未实现。

## 已知问题 / 后续批次

1. 并发提交可能产生重复 PENDING 审核任务（当前 existsBy + save 非原子）；需要锁/唯一约束/并发测试。
2. ReviewTaskService.revokeRelation 只校验 VERIFIED 状态，尚未明确校验 RelationSource.MANUAL。
3. 未发布插件/未审核声明/关系的检测准入过滤尚未实现；现有检测服务与 buildIndex 未修改，留待专门批次并配套回归测试。
4. 管理员密码初始化/重置未实现；历史测试用户密码不是 BCrypt，不能直接登录新接口。
5. 待开发：audit_log、管理员审核扩大范围（插件/声明/关系的既有审核接口收口）、统计 API、元数据导入、可选 AI 抽取、Vue 3 前端、E2E 演示。
6. 数据库正式迁移脚本未建立（测试依赖 ddl-auto=update）。

## 最近测试数量（443）

- 真实 MySQL：MySqlPersistence 3、MySqlCheckRecord 3、MySqlCombination 2、MySqlRealDataScenario 4、MySqlCheckRecordQuery 6、MySqlPublisher 8、MySqlReviewTask 8 = 34
- Controller/Security MockMvc：AuthController 3、CombinationCheck 9、CombinationCheckSecurity 4、CheckRecord 7、Publisher 8、Review 12
- 其他算法/服务单元测试详见源码 `src/test/java`.

## ChatGPT 对话记录

- **当前对话「继续开发 DSH 风险检测」**：https://chatgpt.com/c/6b2fadbe-ab5c-83ea-a25e-7b60d1172514 （已通过 GitHub 连接读取 handoff/spec，进入第十三批 audit_log 等后续开发）
- 上一对话（上下文已满）：「继续开发安排 (1)」https://chatgpt.com/c/6b2fa4c1-2588-83e8-b5bb-5e09cf9ccaf8
- 更早对话（已满）：「继续开发安排」https://chatgpt.com/c/6b2f8db0-8874-83e8-a25d-2444d5ee8786
