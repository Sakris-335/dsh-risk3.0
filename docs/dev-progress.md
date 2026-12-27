# 开发进度日志

## 2026-12-26

- 00:35 前后完成第六批组合检查编排；全量 341 项通过。
- 随后新增真实数据场景 MySQL 集成测试：依赖冲突 UNSAT、人工互斥 MANUAL_MUTEX、宿主 UNSUPPORTED、PARSED 但重解析失败 UNKNOWN；全量 345 项通过。
- 第八批：ApiResponse、GlobalExceptionHandler、CombinationCheckController + MockMvc 9 项；全量 354 项通过。
- 第九批：JWT/BCrypt/SecurityConfig/AuthController + 15 项安全测试；全量 369 项通过。
- 第十批：检测历史分页/详情/用户隔离 + 20 项测试；全量 389 项通过。
- 第十一批：PublisherService/PublisherController + 10 个 DTO + 24 项测试；全量 413 项通过；提交并推送 `b67f1ae`。
- 第十二批（生产代码 + Service 测试）：ReviewTask 统一审核闭环 + 10 项 ReviewTaskServiceTest；全量 423 项通过；提交并推送 `e619c64`。
- 第十二批（测试补全）：ReviewControllerIntegrationTest 12 项、MySqlReviewTaskIntegrationTest 8 项；修正测试事务隔离与安全过滤器测试方式后，全量 **443 项全部通过**；提交并推送 `93648b2`。
- 规格书 v2.0 已加入仓库 `docs/system-spec-v2.0.md`（提交 `b14bcd0`），并已通过 GitHub 连接供 GPT 读取。
- 第十三批：AuditLog 实体/Repository/Service/Controller 与审核操作审计，更新 ReviewTaskService；新增 AuditLogServiceTest 4、AuditLogControllerIntegrationTest 4、MySqlAuditLogIntegrationTest 3，更新 ReviewTaskServiceTest 10；全量 **454 项全部通过**；提交 `39f5a4e`（本地；因 GitHub 连接被重置，待网络恢复后推送）。
- 新对话：https://chatgpt.com/c/6b2fadbe-ab5c-83ea-a25e-7b60d1172514 「开发操作审计功能」。
- 推送状态：`1bcddc7`（docs 新对话 URL）与 `39f5a4e` 尚未推送；远程 main 仍为 `30f0f9bf`（最后确认）。网络恢复后执行 `git push origin main`。
- 第十四批：ReviewTask 并发唯一索引（MySQL 生成列 + 唯一索引，迁移脚本 `src/main/resources/db/manual/V14__review_task_pending_unique.sql`）、CompatibilityRelation/Service 的 MANUAL 来源撤销校验；新增 ReviewTaskConcurrencyAndRelationSourceTest 4、MySqlReviewTaskConcurrencyIntegrationTest 2；全量 **460 项全部通过**；提交 `5718f94` 并推送。
- 数据库变更：本机 MySQL 已执行 V14 迁移；迁移前发现并清理了并发测试失败时留下的两条重复 PENDING 任务（id 44/45，目标 PLUGIN/5674890711293840522）。
- 第十五批：正式检测准入过滤（插件主体须 PUBLISHED、插件版本须 ACTIVE；未审核声明按缺失→UNKNOWN；人工关系仅 VERIFIED 生效）；新增 MySqlDetectionAdmissionIntegrationTest 7 项、CombinationCompatibilityCheckServiceTest 新增 1 项；既有 MySQL 组合测试 fixture 改为 PUBLISHED；全量 **468 项全部通过**；提交 `38191ee` 并推送。
- 第十六批：管理员统计概览 API `GET /api/v1/admin/statistics/overview`（插件总数/已发布插件/有效版本/待审核任务/已审核声明/有效人工关系/检测历史）；扩展 4 个 Repository 统计方法并补 PluginRepository.countByStatus；新增 AdminStatisticsServiceTest 3、AdminStatisticsControllerIntegrationTest 3、MySqlAdminStatisticsIntegrationTest 1；全量 **475 项全部通过**；提交 `42a6723` 并推送。
- 第十七批：管理员账号管理（列表/创建/重置密码/启停）与首次管理员环境变量初始化；PasswordPolicy；账号操作审计；SysUserRepository 悲观锁查询；新增 AdminUserServiceTest 8、AdminBootstrapRunnerTest 3、AdminUserControllerIntegrationTest 6、MySqlAdminUserManagementIntegrationTest 1；全量 **493 项全部通过**；提交 `d64217f` 并推送。
- 机械修复：AdminUserService 改为使用 findByRoleAndStatusForUpdate 的并发保护；AdminUserServiceTest 对应 mock 更新；AdminBootstrapRunnerTest 的 MockEnvironment 包名修正（spring-test）并把 BCryptPasswordEncoder 改为 spy 以支持 verifyNoInteractions。
- 示例导入数据：旧项目 DSH-risk2.0 的 plugins-sample.csv/json 已复制到 docs/sample-data 并推送（commit `7fccbfc`）；本机未找到真实 3935 条快照。
- 第十八批 18.1：元数据导入解析/校验层（ImportBatch/ImportBatchDetail 实体、3 个导入枚举、3 个 DTO、MetadataSnapshot、CsvMetadataParser、JsonMetadataParser、MetadataValidator）；新增 CsvMetadataParserTest 7、JsonMetadataParserTest 6、MetadataValidatorTest 7，共 20 项；全量 **513 项全部通过**；提交 `7fb10c6` 并推送。
- 18.1 修复：MetadataValidator 的 SEMVER_REGEX 双重转义导致 1.0.0 被判非法，已修正为正则转义；三个 CSV 测试行修正为 17 列（原多/少逗号导致列错位）。写入 WIP 分支后再以 squash merge 合并 main，保持主分支测试通过。
- GitHub 推送需经本机系统代理（127.0.0.1:7890）；未设置 HTTP_PROXY/HTTPS_PROXY 时 git 报 Recv failure/无法连接。已用代理成功推送 513 基线（main 630ceb4）。
- 第十八批 18.2-A：插件组错误模型（MetadataGroupError、MetadataFileError、MetadataGroupParseResult）、MetadataGroupParsingService、MetadataParser.parseGroups、CSV/JSON 分组解析隔离、MetadataValidator.validatePluginGroup/validateDshVersions；新增 MetadataGroupParsingServiceTest 8、MetadataGroupErrorTest 2；全量 **523 项全部通过**；提交 `d1e35cb`。
- 18.2-A 修复：CsvMetadataParser 分组 lambda 本地变量改为 final；测试调用 parse→parseGroups；MetadataGroupParsingServiceTest 的 CSV fixture 列位置修正为 17 列。
- 测试策略更新（用户要求）：开发优先；每批必须 test-compile；GPT 每批最多 0～1 个精简测试类（≤5 方法），不做 DTO/CRUD/字段映射测试；全量回归每 3～5 批或里程碑进行一次。
- 第十八批 18.2-B1：ImportBatchRepository/ImportBatchDetailRepository；ClaimSourceType.IMPORT；AdminBootstrapRunner 创建禁用 PUBLISHER 系统账号 `system-metadata-import`（随机 BCrypt 密码，不覆盖既有账号）；AdminUserService 保留名保护；定向测试 AdminBootstrapRunnerTest 6 + AdminUserServiceTest 11 = 17 项通过（新增 6 项；未跑本轮全量，预计 529）；提交 `ee93e81` 并推送。
- 第十八批 18.2-B2：ImportBatch 增加 file_sha256 唯一约束；MetadataImportRequest；MetadataImportPersistenceService、MetadataImportGroupWriter、MetadataImportService（解析结果→批次/明细/错误、插件组独立事务、插件/版本/依赖/声明/审核任务写入）；V15 手工迁移脚本；本批无新增测试，test-compile 通过；提交 `e680412`。
- 第十八批 18.2-B3：MetadataImportMultipartConfig、MetadataImportController（POST /api/v1/admin/metadata-imports，空文件/文件名/大小/UTF-8/扩展名与内容识别、ADMIN 权限由安全配置保证）；本批无新增测试。机械修复：Boot 4.2.1 中 MultipartConfigFactory 移到 org.springframework.boot.servlet；Controller 错误响应改用 new ApiResponse<>(code,message,null) 以匹配泛型（ApiResponse.error 返回 Void）。全量回归 **529 项通过**；提交 `27a2f6c` 并推送。
- 第十八批 18.2-B4：MySqlMetadataImportIntegrationTest 4 项（批次/明细/审核任务、SHA 重复拒绝、组级回滚、部分成功）；修复 ImportBatch 索引列 created_at→started_at；ImportBatchDetail 统一 plugin_key 前缀+SHA-256 规范化；新增 V16 来源枚举迁移脚本（compatibility_claim.source_type、plugin_dependency.source_type 加 IMPORT），已在本机 MySQL 执行；修复测试中的 LazyInitialization（改用系统用户 ID 验证）和回滚场景测试数据唯一性。全量回归 **533 项通过**；提交 `fc2a444`。
- 最近一次全量：561 tests，Failures 0，Errors 0，Skipped 0，BUILD SUCCESS（20.0-I 后里程碑回归，2026-12-27）。
- M4 19.1-A：AnalysisRun/ConstraintConflict/ConstraintConflictMember 实体及 Repository、4 个枚举、4 个 DTO、V17 迁移脚本；ImportBatchDetail.plugin_id 关联及 MetadataImportGroupWriter 写入；test-compile 通过，既有 MySqlMetadataImportIntegrationTest 4 项通过；无新增测试；提交 `46d5579`。本地库表已由测试 ddl-auto=update 创建，V17 未重复执行。
- M4 19.1-B：AnalysisRunExecutionService（正式准入/指定批次、倒排索引、共同依赖模块求解、代表性 MUS、候选与证据持久化、未知声明统计、任务状态与耗时）；AnalysisRun.unknownDependencyCount/V18；PluginVersionRepository.findActiveVersionsForImportBatch；PluginDependencyRepository 分析查询；AnalysisRunExecutionServiceTest 5 项通过（`6405450` 4 项，`b2fd4c8` 补指定导入批次第 5 项），既有 MySqlMetadataImportIntegrationTest 4 项通过；机械修复：删除 ImportBatchDetailRepository 依赖、RunScope.datasetVersion，测试改为 lenient 以适配按场景使用的共享 stub；本地库 unknown_dependency_count 已由测试 ddl-auto=update 创建，V18 未重复执行。
- M4 19.1-C：AnalysisRunAdminController（启动/查询分析任务、候选分页/详情）、AnalysisRunAdminService、异步执行配置/执行器、ConstraintConflictRepository/MemberRepository 查询；候选持久化同事务创建 CONSTRAINT_CONFLICT PENDING ReviewTask；ReviewTaskService 审核候选并更新 VERIFIED/REJECTED + 审计；ConstraintConflictReviewTest 4 项；机械修复：ReviewTaskService 两个既有测试补充 ConflictRepository mock（构造器签名）、新测试使用 lenient setup stub 并补 submitter stub。全量回归 **542 项通过**；提交 `06f9699`。M4 19.1 完成。
- 19.4 JWT 会话版本：SysUser 增加 tokenVersion/invalidateSessions；JwtService 签发/解析 ver，缺失 ver 历史 JWT 被拒绝；JwtAuthenticationFilter 数据库校验 tokenVersion/账号状态；AdminUserService 重置密码及 ACTIVE→DISABLED 时递增版本；V20 迁移已在本机 MySQL 执行；JwtSessionVersionTest 5 项通过；机械修复：CombinationCheckSecurityTest 的 TokenClaims 构造参数补 tokenVersion。全量回归 **558 项通过**；提交 `3dee396`。
- 19.2 宿主版本管理：DshVersionRepository 查询、4 个 DTO、DshVersionService（新增/编辑/状态、唯一版本、审计）、DshVersionController（公开 GET /api/v1/dsh-versions、管理 /api/v1/admin/dsh-versions）、SecurityConfig 公开 GET、CompatibilityClaimService 拒绝 ARCHIVED 宿主版本新声明；DshVersionServiceTest 5、CompatibilityClaimServiceTest +1；定向 19 项与上下文/安全 5 项通过；未跑全量，预计 548；提交 `27ec2e7`。
- 19.3 宿主新版本重新确认：HostVersionConfirmationRequest 实体/状态枚举/决定枚举/Repository；HostVersionConfirmationService 幂等生成请求、发布者支持/不支持/暂不确认（明确响应复用 CompatibilityClaim RECONFIRM + 审核任务，暂不确认 DEFERRED 保留待响应）、管理员补齐；DshVersionService 创建事务内生成请求；发布者/管理员/公开兼容性 Controller；SecurityConfig 公开 GET；CompatibilityClaimRepository 公开已审核声明查询；V19 迁移已在本机 MySQL 执行；HostVersionConfirmationServiceTest 5 项、DshVersionServiceTest 5 项、CompatibilityClaimServiceTest 14 项、上下文/安全 5 项通过；未跑全量，预计 553；提交 `2ec3890`。
- 20.0-A Vue 3 前端脚手架：新建 frontend/，Vue 3 + Vite + TypeScript + Pinia + Vue Router + Axios + Element Plus + ECharts；脚手架、API client、token 工具、auth/dashboard API、auth store、路由守卫、AppLayout、登录页、首页统计、占位页与全局样式均完成；`npm install`、`npm run type-check`、`npm run build` 成功；提交 `126b1a1`。
- 20.0-B 公开插件目录与生态统计：后端新增 PublicPluginCatalogService/Controller、PublicStatisticsService/Controller、Repository 公开查询、SecurityConfig 公开路由；前端新增 plugins API、类型、PluginListView、PluginDetailView、路由；PublicPluginCatalogServiceTest 3 项、上下文/安全 5 项通过；npm type-check/build 通过；真实后端公开接口冒烟：stats/overview 200，plugins?page=0&size=10 200（空数据），匿名 admin/statistics/overview 401；未跑并发全量，预计 561；提交 `0865508`。
- 20.0-C 组合检查与报告：后端 CombinationCheckResponse.Finding 增加 evidence、服务填充；前端 compatibility API、ApiHttpError 状态码区分、CompatibilityCheckView、CheckReportView、类型与路由（requiresAuth）；type-check/build 通过；后端 CombinationCheckControllerIntegrationTest 9、CombinationCheckSecurityTest 4、CombinationCompatibilityCheckServiceTest 7 共 20 项通过；未跑全量，预计 561；提交 `b2062dc`。构建环境卫生：npm build 初次因本机内存不足失败，关闭 Agent 浏览器后成功；已清理检查页未使用变量并修正 TS 类型错误。
- 20.0-D 检查历史：后端 CombinationCompatibilityCheckService 在 constraintSnapshot 中独立持久化 algorithmStatus；前端 CheckHistoryView、compatibility API 分页、CheckRecordSummary、CheckReportView 优先读持久化状态并兼容旧 query、router 接入历史页；后端 CheckRecordQueryServiceTest 7 + CheckRecordControllerIntegrationTest 7 + CombinationCompatibilityCheckServiceTest 7 = 21 项通过；npm type-check/build 通过；无新增测试；未跑全量，预计 561；提交 `0bd03b5`。
- 20.0-E 发布者工作台：后端 PublisherService/Controller 增加本人依赖/声明/关系只读查询接口（查询前校验发布者权限与版本归属），CompatibilityRelationRepository 增加按创建者查询；前端 PublisherWorkspaceView（我的插件、版本、依赖登记、兼容声明、人工关系、审核状态）、publisher API/types、router、PublisherConfirmationsPlaceholderView（20.0-F 入口占位）；PublisherServiceTest 补 mock；后端 PublisherServiceTest 8 + PublisherControllerIntegrationTest 8 + ReviewControllerIntegrationTest 12 = 28 项通过；npm type-check/build 通过；无新增测试；未跑全量，预计 561；提交 `f036c71`。
- 20.0-F 宿主新版本重新确认：后端 HostVersionConfirmationResponse 增加 evidenceUrl；前端 publisher API 增加确认请求查询/响应方法，types 增加 evidenceUrl，PublisherConfirmationsPlaceholderView.vue 替换为完整确认页（列表、支持/不支持/暂不确认、响应说明、证据链接、审核状态、空/错误态）；HostVersionConfirmationServiceTest 5 项通过；npm type-check/build 通过；无新增测试；未跑全量，预计 561；提交 `c77b5a6`。
- 20.0-G 管理员工作台：前端 admin API、AdminWorkspaceView、admin 类型，router 接入 /admin、/admin/hosts、/admin/users；统计概览、宿主版本管理（创建/编辑/归档/恢复）、账号管理（列表/创建/启停/重置密码）；后端无改动、无新增测试；`mvn test-compile` 与 npm type-check/build 通过；未跑全量，预计 561；提交 `f615a62`。
- 20.0-H 元数据导入/全量分析/冲突候选：前端 admin-pipeline API、AdminImportView、AdminAnalysisView、AdminConflictsView、相关类型，router 接入 /admin/import、/admin/analysis、/admin/conflicts；分析抽屉状态改为独立 detailVisible；后端无改动、无新增测试；`mvn test-compile` 与 npm type-check/build 通过；未跑全量，预计 561；提交 `460dbda`。
- 20.0-I 审核中心与操作审计：后端 AuditLogController/Service/Repository 增加 targetType 筛选，既有审计测试同步参数；前端 AdminReviewView、AdminAuditView、admin-review-audit API、AuditLog 类型、router 接入；审计对象类型筛选改为普通输入框；定向 11 项通过；npm type-check/build 通过；全量 561 项通过；无新增测试；提交 `8793876`。
- 20.1-A E2E 基线：新增 `scripts/e2e/`（Create-E2EDatabase.sql、Start-LocalE2E.ps1、Invoke-ApiSmoke.ps1、README），隔离库 `dsh_risk3_e2e`；本机仅有 Windows PowerShell 5.1，冒烟脚本已改为 curl.exe+PS5.1 兼容并保存 UTF-8 BOM；首次因全新库无 ACTIVE 宿主版本失败，管理员 API 创建 1.0.0 后重跑；真实 HTTP 冒烟 32 项全部 PASS（导入批次 1、分析任务 1 COMPLETED、冲突候选 1 VERIFIED、旧 JWT 401、篡改 JWT 401、新密码登录 200）；无新增后端测试；本地临时凭据保存在仓库外，不提交；提交 `3324dd7`。
- 20.1-B 认证/权限边界：新增 `scripts/e2e/Invoke-AuthBoundary.ps1` 并更新 README；真实 HTTP 脚本覆盖公开匿名 200、发布者访问管理员接口 403、管理员访问发布者接口 403、错误/篡改 JWT 401、重置/禁用后旧 JWT 401、禁用账号重新登录 401；首次复用已有 ACTIVE 宿主版本 22 项 PASS，归档全部 ACTIVE 宿主后重跑自动创建 `99.0.0-e2e-20261227194917` 得 23 项 PASS；无产品代码修改、无新增测试；提交 `7026c2e`。
- 20.0-B 前置缺口：规格书要求公开插件检索/详情/依赖 API 与公开生态统计，当前后端缺少这些公开接口；已请求 GPT 在 20.0-B 最小补齐并遵循准入/审核状态，不泄露未审核内容；docs 更新并推送 `99bcc18`。

### 待办/风险
- 下一阶段（2026-12-27）：19.1、19.2、19.3、19.4、20.0-A～I 全部页面、20.1-A 真实 HTTP 冒烟、20.1-B 认证/权限边界已完成，全量 561 项通过；下一步 20.1-C 业务闭环联调。当前 ChatGPT 对话「认证权限边界测试」：https://chatgpt.com/c/6b30fa6c-f980-83e8-8b83-0265c5b10fd3 （上一对话「Vue 3 前端」上下文已满归档，旧「MySQL集成测试」已归档）。
- 可按需要继续开发导入批次查询、明细分页、错误明细下载接口（排在 M4 之后）。
- 真实 3935 数据文件仍待用户提供；目前用 docs/sample-data 示例。
- 首次管理员尚未实际初始化（需用户用环境变量安全设置）；JWT 尚无密码/会话版本号，重置密码不使旧 token 立即失效。
- 可选 AI 抽取、Vue 前端、E2E 演示待开发；其他正式数据库迁移仍不完整。
- 新 ChatGPT 对话「MySQL集成测试」https://chatgpt.com/c/6b30c980-5034-83e8-99c8-c23a13ca3b85 已接手；旧对话在 B4 请求后响应停滞并归档。
