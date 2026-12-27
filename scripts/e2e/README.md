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
4. **新的空库没有 ACTIVE 宿主版本**。在运行接口冒烟前，先用管理员登录并通过管理接口或管理页面创建一个 ACTIVE 的 DSH 宿主版本；否则兼容性声明步骤会因没有宿主版本而失败。后续脚本应补充自动种子数据。
5. 另开终端在仓库根目录运行：

   ```powershell
   .\scripts\e2e\Invoke-ApiSmoke.ps1
   ```

   按提示输入已初始化的管理员账号/口令。冒烟覆盖公开接口、401/403、登录、导入、发布者插件流程、声明审批、分析任务、冲突候选审批、审计筛选与密码重置后的 JWT 失效。

## 安全与清理

- 测试发布者账号与测试数据只保留在 `dsh_risk3_e2e`；可按需删除整个测试数据库。
- 不要把临时口令保存到仓库；脚本会在结束时清除进程内敏感变量。
- 运行日志只保留在本机，不提交。
