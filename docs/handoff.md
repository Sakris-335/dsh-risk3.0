# DSH 插件安装组合风险检测系统 — 开发交接

更新时间：2026-12-27 20:45（Asia/Shanghai）

## 仓库与协作方式

- 仓库：https://github.com/Sakris-335/dsh-risk3.0 ，分支 `main`
- 规格书：`docs/system-spec-v2.0.md`
- GPT 提供逐文件完整代码；本机负责写入、Maven 编译与测试、提交推送、回传真实结果。
- 每批完成后必须提交并推送；不得提交真实数据库口令、`application.properties`、`target/`、`.idea/`、日志等。
- GPT 读取代码请直接用仓库 URL + 分支/commit + 文件路径，不再反复粘贴源码。
- 本机 git push 需走系统代理：`$env:HTTP_PROXY='http://127.0.0.1:7890'; $env:HTTPS_PROXY='http://127.0.0.1:7890'`，否则会报 `Recv failure: Connection was reset`。

## 当前状态

- **最新全量回归：595 项全部通过（Failures 0 / Errors 0 / Skipped 0, BUILD SUCCESS）**（20.1-F7 后；测试数量与 F6 相同，F7 未新增测试方法）。
- 20.0-I 定向：AuditLogServiceTest 4 + AuditLogControllerIntegrationTest 4 + MySqlAuditLogIntegrationTest 3 = 11 项通过。
- 测试策略（用户最新要求）：开发优先；每批必须 test-compile；GPT 每批最多 0～1 个精简测试类（≤5 方法），不做 DTO/CRUD/字段映射测试；每批只跑精简测试，全量回归每 3～5 批或重要里程碑执行。
- 20.1-A 联调冒烟（2026-12-27）：隔离库 `dsh_risk3_e2e`，真实 HTTP 冒烟 **32 项全部 PASS**（公开接口 200、匿名 401、管理员/发布者登录、403 隔离、导入批次 1、插件/版本/依赖/声明流程、分析任务 1 COMPLETED、冲突候选 1 VERIFIED、审计筛选、密码重置后旧 JWT 401、篡改 JWT 401、新密码登录 200）。
- 20.1-B 认证/权限边界（2026-12-27）：新增 `scripts/e2e/Invoke-AuthBoundary.ps1`，真实 HTTP **23 项 PASS（无 ACTIVE 宿主时自动创建）**；也验证了宿主已存在时 22 项 PASS 的复用分支。覆盖公开接口匿名访问、管理员/发布者双向 403、缺失/错误/篡改 JWT 401、密码重置后旧 JWT 401、禁用后旧 JWT 401、禁用账号无法重新登录 401。无产品代码改动、无新增测试。
- 20.1-C 业务闭环（2026-12-27）：新增 `Invoke-BusinessClosure.ps1`，真实 HTTP **91 项全部 PASS**。完整样例批次 1 重复上传返回原批次；混合导入批次 2 为 PARTIAL（成功 1/跳过 1/失败 1/总数 3）；按指定批次启动部分批次任务 2 与完整样例任务 3，均 COMPLETED；冲突候选 2 审核后 VERIFIED，审核任务 APPROVED/审核人/时间同步；生产者与插件/版本/依赖/声明审查链一致；发布者二读取发布者一资源均 404；按动作/对象类型/对象 ID/操作者/时间筛选审计通过。无产品代码改动、无新增 Java 测试。
- 20.1-D 浏览器 E2E（核心流程完成，2026-12-27）：真实 Chromium 访问 Vite 5173 + E2E 后端 8080。已验证未登录访问 /history、/admin、/publisher 跳转登录；管理员登录后访问 /login 回首页；退出登录；篡改 localStorage JWT 后 API 401、Token 清除并跳转 `/login?redirect=/publisher`；插件检索/搜索/空结果/详情/版本/依赖；发布者账号创建、插件 11 提交审核、版本 1.0.0、依赖登记、兼容声明；审核中心任务 27 插件审核通过；宿主版本 98.0.0-ui-e2e 创建/归档/恢复；宿主 97.0.0-ui-e2e 创建后在确认页出现请求并提交 SUPPORTED（声明待审核）；分析列表/详情、冲突候选 2 查询及 MUS 证据、审计列表与动作筛选。Console 未见应用 JS 异常。**发现并修复：未登录首页原先使用管理员统计回退文案；commit `113cbe2` 改为调用公开 `/api/v1/stats/overview`。修复后真实浏览器复验：未登录显示公开统计（已发布插件 3/有效版本 3/已审核声明 2/有效关系 0），管理员登录后仍显示管理员统计（插件总数 11/已发布 3/待审核任务 22 等），旧提示消失。** 浏览器文件上传仍被扩展文件 URL 权限阻止；宿主编辑、账号重置/禁用、UI 启动分析、UI 声明/冲突审核、审计详情抽屉未全部手工复验（API 已覆盖）；20.1-D 结论为核心浏览器 E2E 通过、部分 UI 场景待补测。
- 20.1-E 验收方向（ChatGPT 2026-12-27 建议）：20.1-D 可收尾为“核心通过、部分管理 UI 待补测”。20.1-E 优先实现 **20.1-E1 访客组合检查**：服务端限流、匿名不保存检查历史/不产生用户审计/不伪造用户、保持全部准入规则与登录用户路径不变；前端允许访客检查并展示临时报告，不暴露历史查询。后续 P1：审核历史分页、INSUFFICIENT 完整闭环、导入批次历史/错误明细；真实 3935 条数据作为独立数据验收条件。现 E1-A/E1-B 均已完成并验证。
- 20.1-E1-A 后端已完成并推送：`SecurityConfig` 仅对 `POST /api/v1/compatibility/check` 放行匿名；Controller 按服务端认证主体分流；`CombinationCompatibilityCheckService` 拆分 `checkAndSave`/`checkWithoutSave`；匿名响应的 `recordId` 为 null；新增单 JVM 内存 IP 固定窗口限流 `AnonymousCheckRateLimiter`（配置 `app.compatibility.anonymous-rate-limit.max-requests/window-seconds`，默认 10 次/60 秒）；未修改数据库结构。测试：test-compile BUILD SUCCESS；定向 7 项通过；全量 564 项通过；真实 HTTP 验证（MAX=2）：无效 Token→401；匿名→200/recordId null；匿名第二次→200；第三次→429；匿名不新增检查历史（0→0）；登录 Token→200/recordId 非空；历史 0→1。编译机械修复已披露：Controller 方法返回类型由 `ResponseEntity<ApiResponse<CombinationCheckResponse>>` 改为 `ResponseEntity<ApiResponse<?>>` 以容纳 401/429/503 错误体。
- 20.1-E1-B 前端已完成并推送：`types/api.ts` 将 `CombinationCheckResult.recordId` 改为 `number | null`；新增 `utils/guest-check-report.ts`（sessionStorage 临时报告）、`GuestCheckReportView.vue`；`api/compatibility.ts` 与 `api/http.ts` 处理匿名/401/429 边界；`router/index.ts` 允许 `/compatibility/check` 匿名访问并新增 `/compatibility/report/guest`；`CompatibilityCheckView.vue` 区分访客/登录模式。验证：`npm run type-check` 成功、`npm run build` 成功；浏览器访客路径打开检查页显示“访客模式 · 无需登录”，提交后进入 `/compatibility/report/guest`，显示 SAT/UNKNOWN 和无持久化记录，刷新报告仍在，新标签页报告为空，检查历史保持 1→1；管理员登录后进入“登录模式 · 保存检查历史”，提交进入 `/compatibility/report/2` 并显示记录 ID，历史 1→2；Console 无应用 JS 异常。429/无效 Token 的浏览器路径未重复，已由后端 HTTP 冒烟验证。开发服务器已停止。
- 20.1-E2-A 后端已完成并推送：新增 `GET /api/v1/admin/reviews/history`（status/targetType/submitter/targetId + page/size 分页，保留旧待审核列表）；`POST /api/v1/admin/reviews/{id}/insufficient`（必填 comment）；四类目标 INSUFFICIENT 领域状态与重新提交链（插件 `PUT /publisher/plugins/{id}` 后重新提交；声明/关系修正恢复 PENDING；冲突新分析批次重新审核）；V21 审核历史分页索引；**V22 修正库中旧 ENUM 未含 INSUFFICIENT 的问题**。验证：test-compile BUILD SUCCESS；定向 58 项通过；全量 569 项通过；E2E 数据库已执行 V21/V22。HTTP：历史全量 29；PENDING/PLUGIN 8；APPROVED 7；targetId=11 任务 27；page=-1/size=0/size=51→400；发布者访问历史→403；插件 12 提交→任务 30；标记不足→任务/插件 INSUFFICIENT；修正插件→仍 INSUFFICIENT；重新提交→新任务 31 PENDING；历史任务 31:PENDING、30:INSUFFICIENT，插件最终 PENDING。机械测试修复：ReviewTaskServiceTest mock 补 `relation.getSource()=MANUAL` 以满足“仅 MANUAL 关系可提交”规则；已披露。
- 20.1-E2-B 前端与补充后端已完成并提交：`types/api.ts` 增加审核历史/意见类型；`AdminReviewView.vue` 改为状态分页历史视图（全部/待审核/已通过/已驳回/需要补充）及详情通过/驳回/标记不足；`api/admin-review-audit.ts`、`api/publisher.ts` 接入新接口；`PublisherWorkspaceView.vue` 增加审核意见/修正/重新提交入口；后端补 `GET /api/v1/publisher/reviews`（仅当前发布者本人任务）及对应 Service 方法。验证：后端 test-compile BUILD SUCCESS；`ReviewControllerIntegrationTest` 新增 1 项测试；全量 570 项通过；前端 type-check/build 成功。浏览器：管理员审核历史默认 31 条记录；任务 31 详情显示“标记材料不足”，UI 填写原因并标记成功（行变为需要补充 + 意见）；发布者工作台能看到任务 30/31 的不符原因并可打开插件修正对话框，保存修正并重新提交后插件 12 变为 PENDING、生成新任务 32；`/publisher/reviews` 返回 6 条本人任务。**发现并修复 UI 缺陷（提交 `1889cce`）：原来重新提交后旧 INSUFFICIENT 任务 30/31 仍显示为“待修正”且可点击；修复加入 `latestReviewTasks` + 目标当前状态判断 + 全部兼容性声明集合 `allClaims` + 跨版本声明定位。修复后浏览器复验：刷新 `/publisher/plugins` 不再出现“需要补充的材料”待办或旧任务按钮，插件 12 保持 PENDING；管理员历史仍保留 32:PENDING、31:INSUFFICIENT、30:INSUFFICIENT。**
- 20.1-E3-A 导入批次查询与错误导出后端已完成：新增 `GET /api/v1/admin/metadata-imports`（分页、status 筛选）、批次详情、批次明细分页（status 筛选）、`/errors/export?format=csv|json`；`MetadataImportQueryService` 只读管理员权限；V23 手工索引；原有上传/幂等/组级事务未改。机械修复：将错误明细 JSON 使用的 Jackson 2 导入改为项目 Jackson 3（`tools.jackson.core.JacksonException`、`tools.jackson.databind.ObjectMapper`）。验证：test-compile BUILD SUCCESS；定向 `MetadataImportQueryControllerIntegrationTest` 4 + `MySqlMetadataImportIntegrationTest` 4 通过；全量 574 通过；E2E 库已执行 V23。HTTP：批次 2 条（1 COMPLETED、1 PARTIAL）；批次 2 details total=3 状态 FAILED/SKIPPED/IMPORTED；FAILED 1；CSV/JSON 均 200（text/csv/application/json）；匿名 401、发布者 403；page=-1/size=0/size=51→400；不存在批次→404。
- 20.1-E3-B 前端已完成：`types/api.ts` 扩展 `MetadataImportBatch`（batchId/fileSha256/操作者）并新增 `MetadataImportDetail`；`api/admin-pipeline.ts` 接入批次历史、详情、明细分页/筛选、带 Token 的错误 CSV/JSON Blob 下载；`AdminImportView.vue` 保留原上传/汇总，新增批次历史表格、批次详情抽屉、插件组明细分页/状态筛选与下载按钮。机械 TS 修复：下载文件名 `match` 可选链处理（TS2532），在 `admin-pipeline.ts`。验证：`npm run type-check`、`npm run build` 成功；无新增后端/数据库改动。浏览器：管理员导入页显示 2 条批次历史；批次 2 详情抽屉显示文件/SHA/统计；批次状态筛选“部分成功”后 1 条；明细状态筛选“失败”后 1 条并显示错误码/字段路径/错误原因；下载 CSV 按钮触发生成且 Console 无应用错误；上传 UI 仍受浏览器扩展文件 URL 权限限制未复验。全量基线保持 574。
- 20.1-F 最终缺口审查（ChatGPT，2026-12-27）：当前 P1 业务闭环已完成，但严格按规格书 v2.0 仍有产品差距，不能直接判为全部完成。必须收尾：F1/P02 检索增强（名称、作者、包名、仓库地址）、F2/P03 插件详情（兼容性声明、人工关系、自动冲突候选）、F3/P07 生态与算法统计页面与约束/MUS 统计接口（当前仅有 `/api/v1/stats/overview`）、F4/M1 管理员插件管理（下架、归属转移、审计）、F5/M2/M5 批量兼容声明与人工关系撤销、F6 数学回归（析取约束两两 SAT / 整体 UNSAT 用例）、F7 文档/最终回归。另有环境/验收条件：真实 3935 条数据、浏览器扩展文件上传权限、全新空库初始化与旧库升级迁移验证（V21/V22/V23）、账号注册方案确认。下一步从 20.1-F1 开始。
- 20.1-F1-A 检索后端已完成：公开插件接口新增 `name`、`authorPrefix`、`packageName`、`repoUrl` 检索参数（其中作者前缀前缀匹配/其余包含匹配，组合条件 AND，`keyword` 跨名称/作者/包名/仓库 OR 匹配），保留 `keyword/page/size`；公开范围仍固定 PUBLISHED；未改 DTO/前端。验证：test-compile BUILD SUCCESS；`PublicPluginCatalogServiceTest` 5 项通过；全量 576 项通过；真实 HTTP：默认公开 3 条（ID 11/10/8）；name/author/package/repo 各自 1 条（ID 11）；keyword=e2e-ui 1 条；keyword=e2e-test 2 条；组合匹配 1 条、不匹配 0 条；`page=-1`、`size=51` 返回 400。
- 20.1-F1-B 前端已完成：`frontend/src/api/plugins.ts` 支持 `name/authorPrefix/packageName/repoUrl/keyword/page/size`；`PluginListView.vue` 增加关键词、名称、作者前缀、包名、仓库地址输入及组合查询、重置、分页、空结果提示，保留统计与查看详情。验证：`npm run type-check`、`npm run build` 成功；浏览器：默认 3 个公开插件；keyword=e2e-ui 1 个；authorPrefix=e2e-test 2 个；name=UI+authorPrefix=e2e-test 组合 0 个并显示空结果；重置恢复；Console 无应用 JS 异常；后端无改动，全量保持 576。
- 20.1-F2-A 详情后端已完成：公开插件详情新增 `compatibilityClaims`、`relations`、`conflictCandidates`；只返回 VERIFIED 声明/关系/冲突，相关插件/版本/宿主均须公开有效；隐藏成员或不满足范围不返回；各 Repository 新增公开范围查询，DTO 扩展并保留原版本/依赖字段。机械/实现上未改 DB。验证：test-compile BUILD SUCCESS；定向 8 项（PublicPluginDetailVisibilityTest 3 + PublicPluginCatalogServiceTest 5）通过；全量 579 通过；HTTP 插件 10 详情含 1 个兼容声明（claim 14，SUPPORTED，宿主 99.0.0-e2e...），插件 11/8 返回数组；非公开插件 12 返回 404。
- 20.1-F2-B 前端已完成：`types/api.ts` 增加 PublicCompatibilityClaim/PublicCompatibilityRelation/PublicConflictMember/PublicConflictCandidate 并扩展 PublicPluginDetail；`PluginDetailView.vue` 新增宿主兼容声明、人工插件关系、自动发现冲突候选三个分区及空状态，保留版本/依赖/仓库链接。验证：`npm run type-check`、`npm run build` 成功；浏览器插件 10 详情显示 1 条兼容声明（claim 14，SUPPORTED）、人工关系 0 条空状态、自动冲突候选 0 条空状态；Console 无应用 JS 异常（有 Element Plus underline 弃用 warning）；未改后端，全量保持 579。
- 20.1-F3-A 统计后端已完成：新增公开 `GET /api/v1/stats/constraints`（及现有 overview 保留）；返回公开插件/版本数、宿主兼容覆盖率、依赖覆盖率/解析状态分布、依赖模块分布、已验证冲突候选/类型/MUS 规模、检查结论分布、最新正式算法性能、同名插件分组；Repository 增加统计聚合查询；SecurityConfig 放行公开 GET；未改前端。验证：test-compile BUILD SUCCESS；PublicStatisticsServiceTest 2 项通过；全量 581 通过；真实 HTTP overview/constraints 均 200，constraints 字段包含 generatedAt、publishedPlugins=3、activePluginVersions=3、versionsWithHostCompatibilityClaims=1、hostCompatibilityCoverageRate=0.3333、versionsWithParsedDependencies=3、dependencyCoverageRate=1.0、totalDependencyDeclarations=3、parseStatusDistribution（PARSED 3）、dependencyModuleDistribution 3 条、verifiedConflictCandidates=0、checkVerdictDistribution 等。
- 20.1-F3-B 统计前端已完成：`types/api.ts` 增加 PublicConstraintStatistics 等类型；新增 `api/statistics.ts`；路由 `/statistics`、侧边栏“生态与算法统计”入口；`StatisticsView.vue` 用 ECharts 展示生态规模、覆盖率、解析状态、依赖模块、冲突/MUS、检查结论、算法性能、同名分组及空状态。机械 TS 修复：进度条 format 回调使用可选链，消除 TS18047。验证：type-check/build 成功；浏览器 `/statistics` 显示公开数据（3 插件/3 版本、覆盖 33.33%/100%、3 条依赖、UNKNOWN 检查 3、无正式分析性能数据）和 3 个图表画布；Console 无应用 JS 异常；后端无改动，全量保持 581。
- 20.1-F4-A 管理员插件管理后端已完成：新增 `GET /api/v1/admin/plugins`（分页/状态筛选/keyword）、`PATCH /api/v1/admin/plugins/{id}/status`（PUBLISHED↔DELISTED）、`PUT /api/v1/admin/plugins/{id}/ownership`（发布者归属转移）、审计动作 `ADMIN_PLUGIN.DELIST/REPUBLISH/OWNER_TRANSFER`；插件行锁 + 目标发布者行锁 + 期望状态冲突 409；GlobalExceptionHandler/Repository 完整替换。机械修复：按最新响应完整文件表将 DTO 文件名对齐为 `AdminPluginStatusRequest.java`、`AdminPluginTransferRequest.java`（原首次截断回复记录名不同）；未改业务语义。验证：test-compile BUILD SUCCESS；AdminPluginManagementServiceTest 4 项通过；全量 585 通过；HTTP 验证：管理员列表 12 条全部状态；匿名 401、发布者 403；插件 8 下架后公开 404、重复下架幂等、恢复后公开 200；归属 3→8→3；PENDING 插件 12 下架 409；审计：DELIST=1、REPUBLISH=1、OWNER_TRANSFER=2。**已知注意**：GPT 提示 AdminUserService 并发禁用账号与新归属转移建议同用 `findByIdForUpdate`，本批未改，待 ChatGPT 确认是否补充。
- 20.1-F4-B 管理员插件管理前端已完成：新增 `api/admin-plugins.ts`、`AdminPluginsView.vue`；`types/api.ts` 增加 AdminPluginStatus/AdminPlugin；路由 `/admin/plugins` 与侧边栏“插件管理”入口；支持分页/状态筛选/关键词、下架/恢复（二次确认与 409 刷新）、归属转移弹窗（发布者选择/手动 ID）、审计跳转。验证：type-check/build 成功；浏览器管理员页显示 12 条；状态筛选“已发布”3 条；插件 8 UI 下架后列表减少且公开不可见、恢复上架成功；转移归属弹窗打开且可取消；Console 无应用 JS 异常；后端无改动，全量保持 585。AdminUserService 并发用户锁建议经 ChatGPT 确认不混入本批，作为独立后端加固项后续处理（不阻塞前端）。
- 20.1-F5 管理补充已完成：新增批量宿主兼容声明接口/服务（`POST /api/v1/publisher/plugin-versions/{id}/claims/batch`，逐条生成 PENDING 声明与 CLAIM 审核任务，事务回滚）、人工关系撤销加锁与幂等（VERIFIED→REVOKED，重复请求不重复写 `RELATION.REVOKE` 审计）；前端发布者声明批量选择、管理员审核页撤销人工关系按钮。机械修复：PublisherBatchClaimService 角色检查按补丁要求 UserRole.PUBLISHER；Controller 增加 PublisherBatchClaimService import；旧测试 PublisherControllerIntegrationTest 增加 PublisherBatchClaimService mock、ReviewTaskConcurrencyAndRelationSourceTest 改为 stub findByIdForUpdate；前端 dshVersionIds[0]! 消除 TS2322。验证：test-compile BUILD SUCCESS；F5 定向 5 项通过；全量 590 通过（首次全量发现 8 个测试上下文错误 + 1 个旧测试 mock 失败，按新依赖机械修复后全量通过）；HTTP 批量无效 host 400 且整批回滚 0 条、有效批量 3 条 PENDING（claims 18/19/20）、人工关系创建→提交→管理员通过→撤销→REVOKED，重复撤销 200，RELATION.REVOKE 审计仅 1 条；前端 type-check/build 成功；浏览器管理员审核页撤销按钮/确认/会话状态通过，发布者页选择 3 个宿主批量提交生成 3 条新 claim（21/22/23）并刷新。E2E 新增数据：plugin 12 版本 13/14，claims 18-23，人工关系 1（REVOKED），review task 37（APPROVED）。
- 20.1-F6 数学回归测试已完成：新增 `DisjunctiveConstraintRegressionTest` 5 项，覆盖析取约束两两 SAT、整体 UNSAT、三个必要插件与依赖模块、三元素 MUS（删除任一恢复 SAT）、中性/其他模块约束排除、开区间端点边界；按 GPT 可读性建议补充 SemanticVersion import 并使用 `new SemanticVersion(1,5,0)` 断言。未修改业务代码；未发现求解器缺陷。验证：test-compile BUILD SUCCESS；F6 定向 5 tests，Failures 0，Errors 0；全量 595 tests，Failures 0，Errors 0，Skipped 0，BUILD SUCCESS。无前端/数据库/迁移改动。
- 20.1-F7 并发锁与文档收尾已完成：`AdminUserService.resetPassword` 使用 `findByIdForUpdate`；`updateStatus` 禁用时先锁 ACTIVE 管理员集合再锁目标用户；移除未使用 `findUser`；`AdminUserServiceTest`/`JwtSessionVersionTest` 目标用户 stub 改为 `findByIdForUpdate` 并补充锁验证。文档：README 最终入口、新增 `docs/final-acceptance.md`。验证：test-compile BUILD SUCCESS；AdminUserServiceTest 11 + MySqlAdminUserManagementIntegrationTest 1 通过（JWT 测试 5 项随后全量通过）；最终全量 **595 tests，Failures 0，Errors 0，Skipped 0，BUILD SUCCESS**；前端 type-check/build 成功。**最终验收结论：核心功能代码验收通过；真实 3935 条数据、完整数据库全新初始化/旧库升级、剩余浏览器 UI/上传场景为有条件验收项。** 代码 commit `dffa92c`。
- 最近提交（均已推送）：
  - `dffa92c`：20.1-F7 管理员账号密码/状态并发行锁加固（全量 595 通过）
  - `b6664cd`：20.1-F6 析取约束与 MUS 数学回归测试（5 项；全量 595）
  - `3f2d8ff`：20.1-F5 批量兼容声明与人工关系撤销（后端接口/锁/测试维护、前端发布者/管理员页面；全量 590；HTTP/浏览器验证通过）
  - `e7dd6b5`：20.1-F4-B 管理员插件管理前端（列表/筛选/下架恢复/归属转移/审计入口；type-check/build 与浏览器验证通过）
  - `40da535`：20.1-F4-A 管理员插件管理后端（下架/恢复/归属转移/审计、4 项测试；全量 585；HTTP 验证通过）
  - `185311b`：20.1-F3-B P07 统计前端（类型/API/路由/导航/ECharts 页面；type-check/build 与浏览器验证通过）
  - `89b243e`：20.1-F3-A P07 统计后端（`/api/v1/stats/constraints`、聚合查询、SecurityConfig、2 项测试；全量 581）
  - `1ce7e01`：20.1-F2-B 前端公开插件详情展示（兼容声明/人工关系/自动冲突候选分区）
  - `5e964a5`：20.1-F2-A 公开插件详情增强（兼容声明/人工关系/自动冲突候选、安全过滤查询、3 项可见性测试；全量 579）
  - `c4e64e1`：20.1-F1-B 公开插件检索前端（name/author/package/repo/keyword 输入、组合查询、重置、空结果；type-check/build 与浏览器验证通过）
  - `4885f9c`：20.1-F1-A 公开插件检索增强后端（检索参数、公开范围保持、5 项定向测试；全量 576 通过）
  - `fcb8f03`：20.1-E3-B 前端导入批次历史/详情/明细/错误下载（type-check/build 通过；浏览器页面与筛选验证通过）
  - `2e3d302`：20.1-E3-A 导入批次历史查询与错误导出（MetadataImportQueryService/Controller、DTO、Repository 分页、V23 索引、4 项集成测试；全量 574 通过）
  - `1889cce`：20.1-E2-B 修复旧 INSUFFICIENT 任务仍可操作（PublisherWorkspaceView 最新任务/目标状态判断、allClaims 跨版本定位；新增 ReviewControllerIntegrationTest 的 /publisher/reviews 测试；全量 570 通过）
  - `479222d`：20.1-E2-B 前端审核历史/辅助接口与发布者审核任务查询（type-check/build 通过；后端定向 27 通过；已发现并随后修复旧 INSUFFICIENT 任务可操作问题）
  - `bffb9c1`：20.1-E2-A 审核历史与 INSUFFICIENT 后端（含 V22 ENUM 迁移；全量 569 通过）
  - `1b1dea22`：20.1-E1-B 前端访客组合检查与临时报告（type-check/build 通过；匿名/登录浏览器双路径验证通过）
  - `1de21ef`：20.1-E1-A 访客组合检查后端（匿名端点、服务端限流、计算/保存解耦、匿名 recordId null、安全检查测试更新、限流测试新增；全量 564 通过）
  - `113cbe2`：20.1-D 修复未登录首页公开统计（`dashboard.ts` 增加 `getPublicStatistics()`；`HomeView.vue` 未登录调用公开统计、已登录仍用管理员统计；guest/admin 两种身份浏览器复验通过；npm type-check/build 通过）
  - `872c09b`：20.1-C 业务闭环 E2E 脚本（`Invoke-BusinessClosure.ps1`、README 更新；审计时间窗按修正改为前 1 天至后 1 天；UTF-8 BOM/PS5.1 兼容）
  - `7026c2e`：20.1-B 认证与权限边界 E2E 脚本（`Invoke-AuthBoundary.ps1`、README 更新；Windows PowerShell 5.1/curl 兼容；自动种子 ACTIVE 宿主版本）
  - `3324dd7`：20.1-A 本地 E2E 脚本（`scripts/e2e/Create-E2EDatabase.sql`、`Start-LocalE2E.ps1`、`Invoke-ApiSmoke.ps1`、README 与本地日志/凭据忽略项；Windows PowerShell 5.1 + curl.exe 兼容；无需/不得提交真实口令）
  - `d36bfd6`：20.0-I docs 提交
  - `8793876`：20.0-I 审核中心与操作审计（后端审计查询新增 targetType 筛选并同步既有测试；前端 AdminReviewView/AdminAuditView、admin-review-audit API、AuditLog 类型、router 接入；全量 561 项通过；npm type-check/build 通过）
  - `460dbda`：20.0-H 元数据导入/全量分析/冲突候选（frontend admin-pipeline API、AdminImportView 上传、AdminAnalysisView 任务/批次范围/抽屉、AdminConflictsView 候选+MUS+审核入口、types 追加、router 三个管理员路由、分析抽屉状态修正；后端无改动；npm type-check/build 通过）
  - `f615a62`：20.0-G 管理员工作台（frontend admin API、AdminWorkspaceView、admin 类型、router 中 /admin、/admin/hosts、/admin/users；统计概览、宿主版本管理、账号管理；后端无改动；npm type-check/build 通过）
  - `c77b5a6`：20.0-F 宿主新版本重新确认（HostVersionConfirmationResponse 暴露 evidenceUrl；发布者 API 增加查询/响应方法；类型补 evidenceUrl；确认页替换占位页，实现列表/支持/不支持/暂不确认/证据链接/审核状态；HostVersionConfirmationServiceTest 5 项通过；npm type-check/build 通过）
  - `f036c71`：20.0-E 发布者工作台（后端 PublisherService/Controller 增加本人依赖/声明/关系只读接口、CompatibilityRelationRepository 查询；前端 PublisherWorkspaceView、发布者 API、类型、路由、宿主确认占位页；PublisherServiceTest 补 mock；定向 28 项通过；npm type-check/build 通过）
  - `0bd03b5`：20.0-D 检查历史（CheckHistoryView、compatibility API 分页、CheckRecordSummary/types、持久化 algorithmStatus 到 constraintSnapshot、CheckReportView 优先读取持久化状态、router 历史路由；后端定向 21 项通过；npm type-check/build 通过）
  - `b2062dc`：20.0-C 组合检查与报告（CombinationCheckResponse.Finding 增加 evidence；CombinationCompatibilityCheckService 填充 evidence；前端 compatibility API、ApiHttpError、CompatibilityCheckView、CheckReportView、types/router；node type-check/build 通过；后端定向 20 项通过）
  - `0865508`：20.0-B 公开插件目录与生态统计后端 API + 前端插件检索/详情页（PublicPluginCatalogService/Controller、PublicStatisticsService/Controller、PluginRepository/CompatibilityClaimRepository/CompatibilityRelationRepository 查询、SecurityConfig 公开端点、frontend plugins API/types/list/detail/router；PublicPluginCatalogServiceTest 3；npm type-check/build 通过）
  - `126b1a1`：20.0-A Vue 3 前端脚手架（frontend/：Vite+TS、Pinia、Router、Axios、Element Plus、ECharts；登录页、布局、首页统计、占位页和全局样式；npm install/type-check/build 通过）
  - `2dc7021`：记录前端阶段新 ChatGPT 对话 URL 的 docs 更新
  - `3dee396`：19.4 JWT 会话版本机制（SysUser.tokenVersion、JwtService ver claim、JwtAuthenticationFilter 校验、AdminUserService 重置密码/禁用递增版本、V20 迁移；JwtSessionVersionTest 5）
  - `2ec3890`：19.3 宿主新版本重新确认（HostVersionConfirmationRequest 实体/枚举/Repository、HostVersionConfirmationService、DshVersionService 创建事务内生成请求、发布者/管理员/公开兼容性 Controller、SecurityConfig、V19 迁移；HostVersionConfirmationServiceTest 5）
  - `27ec2e7`：19.2 宿主版本管理（管理员/公开 DshVersion API、DshVersionService、SecurityConfig 公开 GET、CompatibilityClaimService 拒绝为 ARCHIVED 版本提交声明；DshVersionServiceTest 5、CompatibilityClaimServiceTest +1）
  - `06f9699`：M4 19.1-C（管理员分析任务/冲突候选 API、异步执行、候选自动创建 ReviewTask、ReviewTaskService 支持 CONSTRAINT_CONFLICT 审核；ConstraintConflictReviewTest 4 项；全量 542 通过）
  - `b2fd4c8`：补 19.1-B 指定导入批次范围测试（AnalysisRunExecutionServiceTest 第 5 项）
  - `6405450`：M4 19.1-B（AnalysisRunExecutionService 全量分析执行、AnalysisRun.unknownDependencyCount/V18、PluginVersionRepository.findActiveVersionsForImportBatch、PluginDependencyRepository 分析查询、ExecutionServiceTest 4 项）
  - `46d5579`：M4 19.1-A（AnalysisRun/ConstraintConflict/ConstraintConflictMember 实体及 Repository、枚举、DTO、V17 迁移脚本；ImportBatchDetail 增加 plugin_id 关联；元数据导入写入时关联成功插件；test-compile 与既有 MySqlMetadataImportIntegrationTest 4 项通过）
  - `fc2a444`：元数据导入 18.2-B4（MySqlMetadataImportIntegrationTest 4 项；ImportBatch 索引修复；ImportBatchDetail plugin_key 规范化；V16 来源枚举迁移脚本；全量 533 通过）
  - `3a54cf1`：记录新 ChatGPT 对话 URL 的 docs 更新
  - `27a2f6c`：元数据导入 18.2-B3（MetadataImportMultipartConfig、MetadataImportController 上传入口/格式识别/大小限制/权限；无新增测试，编译及全量 529 项通过）
  - `e680412`：元数据导入 18.2-B2（ImportBatch 唯一约束、导入 DTO、MetadataImportPersistenceService、MetadataImportGroupWriter、MetadataImportService、V15 SHA 唯一索引迁移脚本；本批无测试，编译通过）
  - `ee93e81`：元数据导入 18.2-B1（ImportBatch/Detail Repository、ClaimSourceType.IMPORT、system-metadata-import 系统账号初始化与保留名校验）
  - `d1e35cb`：元数据导入 18.2-A（插件组错误模型、MetadataGroupParsingService、CSV/JSON 分组解析与校验、10 项新测试）
  - `7fb10c6`：元数据导入 18.1（ImportBatch/Detail 实体、枚举、DTO、MetadataSnapshot、CSV/JSON 解析器、MetadataValidator、20 项解析/校验测试）
  - `7fccbfc`：示例导入数据 docs/sample-data（CSV/JSON）
  - `d64217f`：管理员账号管理（列表/创建/重置密码/启停、密码策略、首次管理员初始化、审计）；18 项新测试
  - `42a6723`：管理员统计概览 API（插件/版本/审核任务/声明/人工关系/历史统计）；7 项新测试
  - `38191ee`：正式检测准入过滤（插件须 PUBLISHED、版本须 ACTIVE；声明仅 VERIFIED；人工关系仅 VERIFIED 生效）；8 项新测试
  - `5718f94`：审核并发唯一索引（V14 迁移）与人工关系 MANUAL 来源校验；6 项新测试
  - `f281417`：交接/进度文档更新至 audit 批次 454 项
  - `39f5a4e`：操作审计 audit_log 与管理员查询 API
  - `1bcddc7`：交接记录中的新对话 URL
  - `30f0f9bf`：交接与进度记录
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
- 操作审计：AuditLog、AuditLogRepository、AuditLogService（MANDATORY 事务传播）、AuditLogController、AuditLog 查询 DTO；审核提交/审批/驳回/撤销关系时写入审计；管理员分页查询（AuditLogServiceTest 4、AuditLogControllerIntegrationTest 4、MySqlAuditLogIntegrationTest 3）。
- 并发保护与来源校验：ReviewTask 新增 MySQL 生成列 pending_target_id + 唯一索引（同目标最多一个 PENDING），Service saveAndFlush 捕获唯一键冲突；CompatibilityRelation.revoke/Service.revokeRelation 双层校验 RelationSource.MANUAL。V14 迁移脚本：`src/main/resources/db/manual/V14__review_task_pending_unique.sql`（本机已执行）；测试 6 项（ReviewTaskConcurrencyAndRelationSourceTest 4、MySqlReviewTaskConcurrencyIntegrationTest 2）。
- 检测准入过滤：CombinationCompatibilityCheckService 现在要求所选插件版本 ACTIVE 且所属插件 PUBLISHED，否则拒绝并提示“不能参与正式组合检测”；未审核宿主声明仍按缺失处理（UNKNOWN），人工关系仅 VERIFIED 生效；buildIndex 未改。测试 8 项（CombinationCompatibilityCheckServiceTest 新增 1、MySqlDetectionAdmissionIntegrationTest 7）；既有 MySQL 组合检查测试数据已改为 PUBLISHED 插件。
- 管理员统计概览：GET /api/v1/admin/statistics/overview，JSON 汇总插件总数/已发布插件/有效版本/待审核任务/已审核声明/有效人工关系/检测历史数；仅 ADMIN。AdminStatisticsService 使用聚合查询；补 PluginRepository.countByStatus，并扩展 PluginVersion/ReviewTask/CompatibilityClaim/CompatibilityRelation Repository 统计查询。测试 7 项（AdminStatisticsServiceTest 3、AdminStatisticsControllerIntegrationTest 3、MySqlAdminStatisticsIntegrationTest 1）。
- 管理员账号管理：AdminUserController（GET /api/v1/admin/users、POST /api/v1/admin/users、POST /{userId}/reset-password、PATCH /{userId}/status）、AdminUserService（BCrypt strength 12、密码策略、禁止禁用自身/最后一个有效管理员、账号操作写 audit_log；使用 SysUserRepository.findByRoleAndStatusForUpdate 悲观锁）；AdminBootstrapRunner 通过环境变量首次创建管理员；测试 18 项（AdminUserServiceTest 8、AdminUserControllerIntegrationTest 6、AdminBootstrapRunnerTest 3、MySqlAdminUserManagementIntegrationTest 1）。
- 元数据导入 18.1（仅解析/校验层）：ImportBatch、ImportBatchDetail 实体；ImportBatchStatus/ImportDetailStatus/ImportFileFormat 枚举；MetadataImportBatchResponse/DetailResponse/ErrorResponse DTO；MetadataSnapshot 统一模型；CsvMetadataParser、JsonMetadataParser、MetadataValidator；测试 20 项（CsvMetadataParserTest 7、JsonMetadataParserTest 6、MetadataValidatorTest 7）。
- 元数据导入 18.2-A（分组解析隔离）：MetadataGroupError、MetadataFileError、MetadataGroupParseResult 模型；MetadataGroupParsingService；MetadataParser.parseGroups 入口；CsvMetadataParser/JsonMetadataParser 支持文件级/插件组级错误隔离；MetadataValidator 提供 validatePluginGroup/validateDshVersions；测试 10 项（MetadataGroupParsingServiceTest 8、MetadataGroupErrorTest 2）。
- 元数据导入 18.2-B1：ImportBatchRepository、ImportBatchDetailRepository；ClaimSourceType 增加 IMPORT；AdminBootstrapRunner 同时按需创建禁用 PUBLISHER 系统账号 `system-metadata-import`（随机高熵密码 BCrypt，不覆盖既有同名账号）；AdminUserService 对系统账号增加保留名保护（不能重置/启用等）；AdminBootstrapRunnerTest 6、AdminUserServiceTest 11 通过（B1 新增 6 项）。
- 元数据导入 18.2-B2：ImportBatch 增加文件 SHA 唯一约束（迁移脚本 V15）；MetadataImportRequest；MetadataImportPersistenceService（主批次事务、完成/失败状态、审计）；MetadataImportGroupWriter（插件组独立 REQUIRES_NEW 事务、插件/版本/依赖/声明/审核任务写入）；MetadataImportService（分组解析到批次汇总、错误明细、跳过/失败处理）。本批无新增测试，test-compile 通过。
- 元数据导入 18.2-B3：MetadataImportMultipartConfig（单文件 10MB，可由 dsh.metadata-import.max-file-size 配置）；MetadataImportController，POST /api/v1/admin/metadata-imports（multipart file），空文件/文件名/大小/UTF-8/扩展名与内容识别校验，返回 MetadataImportBatchResponse；本批无新增测试。
- 元数据导入 18.2-B4：MySqlMetadataImportIntegrationTest 4 项（批次/明细/任务、SHA 重复拒绝、组级回滚、部分成功）；修正 ImportBatch 的 created_at 索引为 started_at；ImportBatchDetail 统一 plugin_key 前缀+SHA-256 规范化；V16 手工迁移脚本将 compatibility_claim.source_type 与 plugin_dependency.source_type 的 ENUM 加入 IMPORT；已在本机 MySQL 应用 V16。全量 533 通过。
- M4 19.1-A：新增 AnalysisRunStatus、ConstraintConflictStatus、ConstraintConflictType、ConstraintConflictExtractionType 枚举；AnalysisRun、ConstraintConflict、ConstraintConflictMember 实体及 Repository；AnalysisRunCreateRequest/Response、ConstraintConflictResponse/MemberResponse DTO；V17__analysis_run_and_conflict.sql；ImportBatchDetail 增加可空 plugin_id 并关联成功导入的 Plugin；MetadataImportGroupWriter 写入该关联；本地库相关表已由测试 ddl-auto=update 创建，V17 脚本已落盘供手工迁移。本批无新增测试，test-compile 和既有 4 项导入测试通过。
- M4 19.1-B：AnalysisRunExecutionService（正式准入/指定批次数据范围、PluginConstraintIndex 倒排索引、仅共同依赖模块求解、空交集提取代表性 MUS、冲突候选/成员/证据持久化、解析失败和重新解析失败作为未知计数、PENDING→RUNNING→COMPLETED/PARTIAL/FAILED 与耗时）；AnalysisRun 新增 unknownDependencyCount 及 V18 脚本；PluginVersionRepository 新增 findActiveVersionsForImportBatch；PluginDependencyRepository 新增分析查询；AnalysisRunExecutionServiceTest 5 项通过，既有 MySqlMetadataImportIntegrationTest 4 项通过。本地库 unknown_dependency_count 已由测试 ddl-auto=update 创建，V18 未重复执行。
- M4 19.1-C：AnalysisRunAdminController（POST /api/v1/admin/analysis-runs、GET /{id}、GET /{id}/conflicts、GET /{id}/conflicts/{conflictId}）、AnalysisRunAdminService、AnalysisRunAsyncExecutor/AnalysisTaskAsyncConfig；ConstraintConflictRepository/MemberRepository 查询；候选持久化同事务创建 CONSTRAINT_CONFLICT PENDING ReviewTask；ReviewTaskService 审批/驳回候选并同步候选 VERIFIED/REJECTED 与审计；ConstraintConflictReviewTest 4 项通过；全量 542 通过。M4 19.1 完成。
- 19.2 宿主版本管理：DshVersionRepository 增加 ACTIVE 公开列表和全部列表查询；DshVersionCreateRequest/UpdateRequest/StatusRequest/Response DTO；DshVersionService（ADMIN 权限、创建/编辑/归档恢复、唯一版本号、审计）；DshVersionController（GET /api/v1/dsh-versions 公开，/api/v1/admin/dsh-versions 管理）；SecurityConfig 允许公开 GET 宿主版本；CompatibilityClaimService 拒绝为 ARCHIVED 宿主版本提交新的兼容性声明；新增 DshVersionServiceTest 5 项、CompatibilityClaimServiceTest 增加归档拒绝 1 项。定向 19 项及上下文/安全 5 项通过。
- 19.3 宿主新版本重新确认：HostVersionConfirmationRequest 实体及 PENDING/DEFERRED/RESPONDED 状态、HostVersionConfirmationDecision 枚举、HostVersionConfirmationRequestRepository；HostVersionConfirmationService 生成幂等确认请求，发布者支持/不支持/暂不确认响应（明确响应复用 CompatibilityClaim RECONFIRM + 审核任务），管理员补齐缺失请求；DshVersionService.create 在事务内调用 generateForNewVersion；发布者/管理员/公开兼容性 Controller 与 SecurityConfig 公开 GET；CompatibilityClaimRepository 增加公开已审核声明查询；V19 迁移已落盘并在本机 MySQL 执行；HostVersionConfirmationServiceTest 5 项通过，DshVersionServiceTest 5、CompatibilityClaimServiceTest 14 通过。
- 19.4 JWT 会话版本：SysUser 增加 tokenVersion（0 初始化）和 invalidateSessions()；JwtService 签发/解析 ver claim，缺失 ver 的历史 JWT 被拒绝；JwtAuthenticationFilter 加载数据库用户并比较 tokenVersion/账号状态；AdminUserService 重置密码与 ACTIVE→DISABLED 时递增版本；V20 迁移已落盘并在本机 MySQL 执行；JwtSessionVersionTest 5 项通过；全量 558 通过。
- 20.0-A Vue 3 前端脚手架：frontend/ 使用 Vue 3 + Vite + TypeScript + Pinia + Vue Router + Axios + Element Plus + ECharts；已完成 package/vite/tsconfig、API client 与 401/403 处理、token 工具、auth/dashboard API、auth store、路由守卫、AppLayout、登录页、首页统计、PlaceholderView、全局样式；`npm install`、`npm run type-check`、`npm run build` 均成功；前端不做自动化测试；已启动真实后端并完成公开 API 冒烟（见下）。
- 20.0-B 公开插件目录与生态统计：后端新增公开 GET /api/v1/plugins、/api/v1/plugins/{id}、/api/v1/plugins/{id}/dependencies、/api/v1/stats/overview，仅暴露已发布插件与 ACTIVE 版本/已审核数据；前端新增 PluginListView/PluginDetailView、plugins API/types、路由；`PublicPluginCatalogServiceTest` 3 项通过；npm type-check/build 通过。真实后端冒烟：GET /api/v1/stats/overview 200（当前 publishedPlugins=0）、GET /api/v1/plugins?page=0&size=10 200（空数据，totalElements=0）、匿名 GET /api/v1/admin/statistics/overview 401。
- 20.0-C 组合检查与报告：后端 CombinationCheckResponse.Finding 增加 evidence 并在 CombinationCompatibilityCheckService 填充（保持原算法与路由）；前端新增 compatibility API、ApiHttpError 状态区分、CompatibilityCheckView（宿主/插件版本选择、最多20个、登录权限错误处理）、CheckReportView（SAT/UNSAT/UNKNOWN、宿主兼容性、MUS、人工互斥、未知项、记录ID）、相关类型与路由（组合检查/报告 requiresAuth）；type-check 与 build 通过；后端定向 20 项通过；未跑全量。实现中移除了未使用的 lastResult 变量并修正 TS 类型错误；npm build 初因本机内存不足失败，关闭 Agent 浏览器后构建成功。
- 20.0-D 检查历史：后端在 constraintSnapshot 中独立持久化 algorithmStatus；前端新增 CheckHistoryView（分页、空状态、记录跳转）、compatibility API 分页查询、CheckRecordSummary 类型，CheckReportView 优先读持久化状态、兼容旧 query，router 历史路由接入；后端定向 21 项通过；npm type-check/build 通过（构建时关闭浏览器释放内存后成功）；无新增后端测试。
- 20.0-E 发布者工作台：后端新增发布者本人依赖/声明/关系查询接口（GET /api/v1/publisher/plugin-versions/{versionId}/dependencies、/claims、/relations），所有查询先校验发布者权限与版本归属；前端新增 PublisherWorkspaceView（我的插件、版本、依赖登记、声明提交、人工关系、审核状态）、发布者 API/types、路由与宿主重新确认占位页；定向 PublisherServiceTest 8 + PublisherControllerIntegrationTest 8 + ReviewControllerIntegrationTest 12 = 28 项通过；npm type-check/build 通过；无新增测试。
- 20.0-F 宿主新版本重新确认：HostVersionConfirmationResponse 增加 evidenceUrl 并返回关联声明证据；前端发布者 API 增加确认请求查询与响应，确认页面（沿用 PublisherConfirmationsPlaceholderView.vue 路径）支持列表、SUPPORTED/UNSUPPORTED/DEFER 响应、响应说明、证据链接、草稿审核状态展示；HostVersionConfirmationServiceTest 5 项通过；npm type-check/build 通过；无新增测试。
- 20.0-G 管理员工作台：前端新增 admin API（宿主版本 CRUD/归档恢复、账号创建/重置/启停、管理员统计），AdminWorkspaceView 统一承载 /admin、/admin/hosts、/admin/users；管理员角色由后端 401/403 控制；无后端/数据库改动；npm type-check/build 通过；无新增测试。
- 20.0-H 元数据导入/全量分析/冲突候选：前端新增 admin-pipeline API（导入、分析任务、候选分页/详情、审核任务查询）、AdminImportView（CSV/JSON 上传与结果）、AdminAnalysisView（正式数据/指定批次分析、分页/详情/刷新）、AdminConflictsView（候选筛选、MUS 成员与约束证据、审核通过/驳回入口）、相关类型与 router 三个管理员路由；按修正将分析抽屉与任务对象解耦；后端无改动；npm type-check/build 通过；无新增测试。
- 20.0-I 审核中心与操作审计：后端 AuditLogController/Service/Repository 增加 targetType 筛选（仅查询条件，不改分页排序），既有审计测试同步参数；前端新增 AdminReviewView（待审核任务、详情、通过/驳回、INSUFFICIENT 不开放操作）、AdminAuditView（分页、时间/操作者/动作/对象类型/对象 ID 筛选、详情抽屉）、admin-review-audit API、AuditLog 类型、router；审计对象类型筛选按修正改为普通输入框；后台无新表/迁移；最新全量 561 项通过；npm type-check/build 通过；无新增测试。
- 20.1-A E2E 基线：新增本地隔离 E2E 数据库与脚本（`scripts/e2e/`）；本机仅 Windows PowerShell 5.1，因此 `Invoke-ApiSmoke.ps1` 已做 PS5.1/curl.exe 兼容并以 UTF-8 BOM 保存；`Start-LocalE2E.ps1` 增加 `RandomNumberGenerator.Create().GetBytes` 兼容，仍为交互式输入口令。首次冒烟因全新库无 ACTIVE 宿主版本失败，随后通过管理员 API 创建宿主版本 1.0.0（ACTIVE）并重跑，32 项 [PASS] 全部通过。临时环境凭据仅保存在仓库外本地配置，不提交。
- 20.1-B 认证/权限边界：新增 `Invoke-AuthBoundary.ps1`（与完整业务冒烟分离）；自动创建临时发布者；若库中无 ACTIVE 宿主则创建一个唯一测试版本（`99.0.0-e2e-*`），否则复用。已验证两条分支：先复用现有 `1.1.0` 得 22 项 PASS；归档全部 ACTIVE 宿主后重跑，自动创建 `99.0.0-e2e-20261227194917` 得 23 项 PASS。覆盖匿名公开访问、双向角色 403、错误/篡改 JWT 401、重置/禁用后旧 JWT 401、禁用账号重新登录 401。
- 20.1-C 业务闭环：新增 `Invoke-BusinessClosure.ps1`，真实 HTTP 91 项 PASS；验证 SHA-256 重复上传幂等、混合导入部分成功计数、指定批次分析任务、任务列表/详情、候选/MUS 成员证据、插件/声明/候选审核与领域状态同步、发布者资源归属 404、审计组合筛选；脚本审计时间窗按修正使用 AddDays(-1)/AddDays(1)。
- 20.1-D 浏览器 E2E：执行登录/路由、公开插件、发布者工作台（创建插件/版本/依赖/声明）、管理员宿主版本与账号创建、审核中心通过、宿主重新确认响应、冲突证据、审计筛选等核心页面流程；未登录首页公开统计问题已修复并复验（`113cbe2`：guest 与 admin 两种身份）；Console 无应用 JS 异常。部分 UI 场景因浏览器扩展文件访问权限或未测项待补测，结论为核心通过、非全部 UI 场景通过。

## 当前审核模型约定

- 规格书审核对象 `target_type`：PLUGIN / CLAIM / MANUAL_RELATION / CONSTRAINT_CONFLICT。
- 审核任务状态：PENDING / APPROVED / REJECTED / INSUFFICIENT。
- 本批未新增 PluginVersion/PluginDependency 审核字段；方案 B 保持现有版本/依赖状态模型。
- 正式检测准入：插件版本 ACTIVE + 插件主体 PUBLISHED；宿主兼容声明仅 VERIFIED 参与；人工关系仅 MANUAL + VERIFIED + CONFLICT 生效；依赖仍按 PARSED 参与、解析失败进入 UNKNOWN。
- 发布者提交仅允许本人插件/声明/关系；资源缺失或非本人→404，非 PUBLISHER→403，非法状态→400。
- 审批与领域状态同步在同一事务：Plugin DRAFT→PENDING→PUBLISHED/REJECTED；Claim/Relation 通过既有 Service 审核/撤销。
- CONSTRAINT_CONFLICT 候选审核已实现（19.1-C）；audit_log 已覆盖审核相关操作审计，20.0-I 新增审计 targetType 筛选。

## 已知问题 / 后续批次

1. 首次管理员尚未在本机数据库创建（需要通过环境变量显式初始化，方式见下）；历史测试用户密码不是 BCrypt，不能直接登录新接口。
2. JWT 会话版本机制已完成（V20）：管理员重置密码/禁用账号后旧 JWT 失效；历史无 ver 的 JWT 被拒绝。
3. 元数据导入：18.2-B1～B4 已完成 Repository、系统导入账号、ClaimSourceType.IMPORT、DTO、写入 Service、组级事务、错误明细持久化、管理员上传 Controller、关键 MySQL 验证与 V16 迁移；后续可按需要补导入批次查询/明细分页/错误下载接口。真实 3935 条原始快照未在本机找到（已复制旧项目示例数据 docs/sample-data 供开发）；实际导入演示需要用户提供真实数据文件或确认使用示例数据。
4. 20.0 页面阶段已完成；20.1-A（32 项）、20.1-B（23 项）、20.1-C（91 项）真实 HTTP 验证均已完成；20.1-D 浏览器核心流程已完成，未登录首页公开统计已修复并复验，部分 UI 场景待补测。20.1-E1 访客组合检查 A/B、20.1-E2 审核历史/INSUFFICIENT、20.1-E3 导入历史/错误导出前后端均已完成并验证。20.1-F1～F5 前后端、F6 数学回归测试、F7 并发锁/最终验收文档均已完成并验证。
5. 最终路线状态（2026-12-28）：19.1–19.4、20.0-A～I、20.1-A～E、20.1-F1～F7 完成；核心功能代码验收通过；真实 3935 条数据、全新库初始化/旧库升级迁移验证、浏览器上传/剩余 UI 场景为独立外部验收项。
6. 2026-12-28 ChatGPT 最终确认（已检查 GitHub main HEAD `9003a11`、代码/文档提交链及关键文件）：20.1-F7 完成，无剩余必须继续修复的产品代码缺口，建议结束目标；MySQL 集成测试验证真实数据库账号闭环，但不冒充多线程并发压力测试。真实 3935 条数据、V1–V13 基线/全新库初始化、旧库完整升级、目标浏览器上传与剩余 UI 场景保留为外部有条件验收项。
6. 20.0-B 已补公开插件检索/详情/依赖与公开生态统计 API，前端插件检索/详情页已接入；20.1-A 已用真实登录态管理员/发布者临时账号验证核心接口。
7. 数据库迁移：已建立 audit_log、review_task、导入/分析/宿主确认/JWT 版本等手工迁移脚本（V14-V20）；本次 `dsh_risk3_e2e` 使用 Hibernate `ddl-auto=update` 自动建表未执行 V14-V20，后续需整理完整正式迁移方案并验证全新库。
8. 脚本/环境缺口：本机没有 PowerShell 7（pwsh），已改用 Windows PowerShell 5.1 兼容版本；20.1-B 脚本会自动种子 ACTIVE 宿主版本，全新库可先运行它再运行完整冒烟；`Start-LocalE2E.ps1` 仍为交互式，本次后端是用等价环境变量手工启动验证的。浏览器扩展未开启“Allow access to file URLs”，UI 文件上传测试被阻止（需用户在浏览器扩展设置中开启后再复验）。
9. 20.1-D 修复已完成（`113cbe2`）：未登录首页使用公开统计；已登录管理员仍使用管理员统计；两种身份均浏览器复验通过。浏览器扩展文件 URL 权限、宿主编辑、账号重置/禁用、UI 启动分析、UI 声明/冲突审核、审计详情抽屉仍为未复验/环境受限项。

## 最近测试数量（最新全量 595）

- 真实 MySQL：MySqlPersistence 3、MySqlCheckRecord 3、MySqlCombination 2、MySqlRealDataScenario 4、MySqlCheckRecordQuery 6、MySqlPublisher 8、MySqlReviewTask 8、MySqlAuditLog 3、MySqlReviewTaskConcurrency 2、MySqlDetectionAdmission 7、MySqlAdminStatistics 1、MySqlAdminUserManagement 1、MySqlMetadataImportIntegrationTest 4 = 52
- Controller/Security MockMvc：AuthController 3、CombinationCheck 9、CombinationCheckSecurity 4、CheckRecord 7、Publisher 8、Review 12、AuditLog 4、AdminStatistics 3、AdminUser 6 = 56
- 导入解析/校验/分组：CsvMetadataParserTest 7、JsonMetadataParserTest 6、MetadataValidatorTest 7、MetadataGroupParsingServiceTest 8、MetadataGroupErrorTest 2 = 30
- 18.2-B1 新增：AdminBootstrapRunnerTest +3、AdminUserServiceTest +3 = 6。
- 19.1-B 新增：AnalysisRunExecutionServiceTest 5。
- 19.1-C 新增：ConstraintConflictReviewTest 4。
- 19.2 新增：DshVersionServiceTest 5、CompatibilityClaimServiceTest +1。
- 19.3 新增：HostVersionConfirmationServiceTest 5。
- 19.4 新增：JwtSessionVersionTest 5（19.2+19.3+19.4 合计新增 16，全量总数 558）。
- 20.0-B 新增：PublicPluginCatalogServiceTest 3（已并入最新全量 561）。
- 20.0-I：更新既有审计筛选测试参数，无新增测试；最新全量 561 通过（2026-12-27）。
- 20.0-C 无新增测试；后端组合检查相关定向 20 项通过。
- 20.0-D 无新增测试；后端定向 21 项通过（CheckRecordQueryServiceTest 7、CheckRecordControllerIntegrationTest 7、CombinationCompatibilityCheckServiceTest 7）。
- 20.0-E 无新增测试；后端定向 28 项通过（PublisherServiceTest 8、PublisherControllerIntegrationTest 8、ReviewControllerIntegrationTest 12）。
- 20.0-F 无新增测试；后端定向 5 项通过（HostVersionConfirmationServiceTest 5）。
- 20.0-G 无新增测试、无后端变更；仅执行后端 test-compile 与前端 type-check/build。
- 20.0-H 无新增测试、无后端变更；仅执行后端 test-compile 与前端 type-check/build。
- 20.0-I 无新增测试；后端新增审计 targetType 筛选并同步既有测试；最新全量 561 通过。
- 20.1-E1-A 新增/更新：AnonymousCheckRateLimiterTest 2 项；CombinationCheckSecurityTest 更新为 5 项；最新全量 564 通过（2026-12-27）。
- 20.1-E1-B：前端无自动化测试；`npm run type-check` 与 `npm run build` 均成功；真实浏览器完成匿名检查/临时报告/刷新/新标签/登录保存双路径验证。
- 20.1-E2-A 新增：ReviewTaskHistoryAndInsufficientTest 5 项；全量 569 通过；真实 MySQL E2E 已执行 V21/V22 并完成 INSUFFICIENT HTTP 闭环验证。
- 20.1-E2-B：ReviewControllerIntegrationTest 新增 1 项 `/publisher/reviews` 测试；全量由 569 增至 570，全部通过；前端 type-check/build 成功；浏览器修复复验通过（旧 INSUFFICIENT 任务不再显示为待修正，插件 12 保持 PENDING，历史记录仍保留 32/31/30）。
- 20.1-E3-A：MetadataImportQueryControllerIntegrationTest 新增 4 项；定向 8 项（含 MySqlMetadataImportIntegrationTest 4）通过；全量 574 通过（2026-12-27）；E2E 库已执行 V23。
- 20.1-E3-B：无新增自动化测试；前端 type-check/build 成功；浏览器验证批次历史/详情抽屉/状态筛选/明细分页筛选/错误下载触发通过；上传 UI 因扩展文件 URL 权限未复验。
- 20.1-F1-A：PublicPluginCatalogServiceTest 由 3 项扩为 5 项；定向 5 项、全量 576 项通过（2026-12-27）。
- 20.1-F1-B：无新增自动化测试；前端 type-check/build 成功；浏览器验证关键词/作者/组合/空结果/重置；未修改后端。
- 20.1-F2-A：新增 PublicPluginDetailVisibilityTest 3 项；定向 8 项（含 PublicPluginCatalogServiceTest 5）通过；全量 579 通过（2026-12-27）。
- 20.1-F2-B：无新增自动化测试；前端 type-check/build 成功；浏览器验证插件 10 详情三分区（兼容声明 1 条、人工关系/冲突候选空状态）；Console 无应用 JS 异常。
- 20.1-F3-A：PublicStatisticsServiceTest 新增 2 项；定向 2 项、全量 581 项通过（2026-12-27）。
- 20.1-F3-B：无新增自动化测试；前端 type-check/build 成功；浏览器 `/statistics` 页面与 3 个图表画布验证通过（空状态正常）；后端无改动。
- 20.1-F4-A：AdminPluginManagementServiceTest 新增 4 项；定向 4 项、全量 585 项通过（2026-12-27）；HTTP 验证下架/恢复/归属/审计/权限通过。
- 20.1-F4-B：无新增自动化测试；前端 type-check/build 成功；浏览器验证管理员列表/状态筛选/下架/恢复/归属弹窗/审计入口；后端无改动。
- 20.1-F5：新增 F5BatchClaimAndRelationRevocationTest 5 项；定向 5 项、全量 590 项通过（2026-12-27）；前端 type-check/build 成功；HTTP 批量声明/回滚/关系撤销/重复撤销审计通过；浏览器发布者批量提交与管理员撤销通过。
- 20.1-F6：新增 DisjunctiveConstraintRegressionTest 5 项；定向 5 项、全量 595 项通过（2026-12-28）；无业务代码修改，未发现求解器缺陷。
- 20.1-F7：未新增测试方法；AdminUserServiceTest 11、MySqlAdminUserManagementIntegrationTest 1、JwtSessionVersionTest 5 项通过；最终全量 595 项通过（2026-12-28）；前端 type-check/build 成功；README、docs/final-acceptance.md 已更新。
- 20.1-A 不新增后端测试；真实 API 冒烟脚本 32 项全部 PASS（详见上方）。
- 20.1-B 不新增后端测试；`Invoke-AuthBoundary.ps1` 真实 HTTP 23 项 PASS（自动种子分支；复用分支 22 项 PASS）。
- 20.1-C 不新增后端测试；`Invoke-BusinessClosure.ps1` 真实 HTTP 91 项 PASS。
- 其余算法/服务单元测试详见源码 `src/test/java`。

## 首次管理员初始化（不要把真实密码写入仓库或文档）

- 默认关闭；需在启动应用的 PowerShell 会话中设置：
  - `DSH_ADMIN_BOOTSTRAP_ENABLED=true`
  - `DSH_ADMIN_BOOTSTRAP_USERNAME=<管理员用户名>`
  - `DSH_ADMIN_BOOTSTRAP_PASSWORD`：通过 `Read-Host -AsSecureString` 安全输入，不写入脚本历史。
- 密码策略：至少 12 位，包含大写、小写、数字、特殊字符，UTF-8 编码后不超过 72 字节。
- 若数据库已有同名 ADMIN：不改密码、不自动启用；若同名被非 ADMIN 占用：启动失败。初始化成功后务必清除当前会话环境变量。
- 管理员登录接口为 POST /api/v1/auth/login；管理员账号管理 API 见上。详情见 GPT 提供的启动说明或后续 docs。

## ChatGPT 对话记录

- **当前对话（F4 接续）**：https://chatgpt.com/c/6b3123b6-9a4c-83ea-8fd7-e86fb5013409 （旧对话 https://chatgpt.com/c/6b3113fe-b858-83ea-a947-a944d2c3c9aa 上下文已满归档；F4 A/B、F5、F6、F7 已完成；核心功能代码验收通过，外部分项待验收）
- 旧对话「认证权限边界测试」：https://chatgpt.com/c/6b30fa6c-f980-83e8-8b83-0265c5b10fd3 （上下文已满归档；完成 20.1-B、20.1-C、20.1-D 核心流程、20.1-E1 A/B、20.1-E2-A 与 E2-B 初版）
- 旧对话「Vue 3 前端」：https://chatgpt.com/c/6b30e493-42f0-83e8-8c58-ac32f1873122 （上下文已满归档；完成 20.0-A～I 全部页面与 20.1-A E2E 基线）
- 旧对话「MySQL集成测试」：https://chatgpt.com/c/6b30c980-5034-83e8-99c8-c23a13ca3b85 （历史归档；完成 B4、M4 19.1、19.2、19.3、19.4；全量 558）
- 旧对话「开发操作审计功能」：https://chatgpt.com/c/6b2fadbe-ab5c-83ea-a25e-7b60d1172514 （历史归档；18.1/18.2-A/B1/B2/B3 记录在此，因响应停滞已切换新对话）
- 上一对话（上下文已满）：「继续开发安排 (1)」https://chatgpt.com/c/6b2fa4c1-2588-83e8-b5bb-5e09cf9ccaf8
- 更早对话（已满）：「继续开发安排」https://chatgpt.com/c/6b2f8db0-8874-83e8-a25d-2444d5ee8786
