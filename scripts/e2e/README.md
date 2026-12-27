# 本地 E2E 脚本

这些脚本用于隔离的本地联调环境，**不要**把任何真实数据库口令、管理员口令、JWT 或业务数据提交到仓库。

## 前置条件

- 已在 `D:\web\dsh-risk\DSH-risk3.0` 准备好 JDK 22 与 Maven 3.9.9（仓库路径为 `dshr`）。
- 本机 MySQL 可访问，已准备独立测试数据库 `dsh_risk3_e2e`（执行 `Create-E2EDatabase.sql`）。
- 需要一个只对 `dsh_risk3_e2e` 拥有权限的 MySQL 测试账号；其口令在运行时输入，不写入脚本。
- 仓库中的 `docs/sample-data/plugins-sample.json` 可用于冒烟。
- PowerShell 7 推荐；脚本也可在 Windows PowerShell 5.1 运行（需保留现有 UTF-8 BOM，使用系统的 curl.exe）。

## 步骤

1. 在 MySQL 中执行 `Create-E2EDatabase.sql`，创建隔离库 `dsh_risk3_e2e`。
2. 为测试准备一个只授权 `dsh_risk3_e2e.*` 的 MySQL 账号（不要使用生产账号）。
3. 在仓库根目录启动后端：

   ```powershell
   .\scripts\e2e\Start-LocalE2E.ps1
   ```

   脚本会安全提示输入 MySQL 测试账号/口令和本地初始管理员口令，并在 `dsh_risk3_e2e` 上启动 Spring Boot（端口 8080）。启动后首次运行会初始化管理员。
4. 对全新的空库，先在仓库根目录运行认证边界专项（需要已初始化的 E2E 管理员）：

   ```powershell
   .\scripts\e2e\Invoke-AuthBoundary.ps1
   ```

   该脚本会自动创建临时发布者，并在不存在 ACTIVE 宿主版本时自动创建一个测试用 ACTIVE 版本；可独立重复执行，覆盖公开接口匿名访问、缺失/错误/篡改 JWT、管理员/发布者双向隔离、密码重置后旧 JWT 失效、禁用后旧 JWT 失效及禁用账号重新登录被拒绝。
5. 然后另开终端运行完整业务冒烟：

   ```powershell
   .\scripts\e2e\Invoke-ApiSmoke.ps1
   ```

   按提示输入已初始化的管理员账号/口令（两个脚本都支持 `-AdminUsername`/`-AdminPassword` 参数，未提供时交互提示）。冒烟覆盖公开接口、401/403、登录、导入、发布者插件流程、声明审批、分析任务、冲突候选审批、审计筛选与密码重置后的 JWT 失效。
6. 运行 20.1-C 业务闭环联调：

   ```powershell
   .\scripts\e2e\Invoke-BusinessClosure.ps1
   ```

   脚本覆盖重复上传幂等、包含已存在/有效/无效插件组的混合导入（PARTIAL 成功/跳过/失败计数）、指定导入批次分析、任务列表/详情与候选成员证据、插件/声明/冲突候选审核状态同步、两个发布者之间的资源归属 404 隔离以及按动作/对象类型/对象 ID/操作者/时间范围的审计查询。脚本不虚构尚未实现的导入批次明细接口或单条审计详情路由。

## 安全与清理

- 测试发布者账号与测试数据只保留在 `dsh_risk3_e2e`；可按需删除整个测试数据库。
- 不要把临时口令保存到仓库；脚本会在结束时清除进程内敏感变量。
- 运行日志只保留在本机，不提交。
